package interviews;

import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

@SpringBootApplication
public class App {
    public static void main(String[] args){ SpringApplication.run(App.class,args); }
}

class Base {
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired HttpServletRequest request;
    final ObjectMapper json=new ObjectMapper();
    final SecureRandom random=new SecureRandom();
    final List<String> locales=List.of("zh-CN","en");
    final List<String> levels=List.of("MASTERED","PARTIAL","UNFAMILIAR");
    final String env=System.getenv().getOrDefault("APP_ENV","test");
    final String instance=System.getenv().getOrDefault("INSTANCE_ID","local");
    final String admin=System.getenv().getOrDefault("ADMIN_EMAIL","").toLowerCase(Locale.ROOT);

    static void check(boolean ok,int status){
        if(!ok) throw new ResponseStatusException(HttpStatus.valueOf(status));
    }
    String token(){byte[] b=new byte[32];random.nextBytes(b);return HexFormat.of().formatHex(b);}
    String hash(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    JsonNode parse(String s){
        try{return json.readTree(s);}catch(Exception e){throw new IllegalArgumentException(e);}
    }
    int count(String sql,Object... args){return db.queryForObject(sql,Integer.class,args);}
    String user(){
        var s=request.getSession(false);
        if(s==null||s.getAttribute("email")==null)return "";
        String email=(String)s.getAttribute("email");
        return count("select count(*) from users where email=? and revision=?",email,s.getAttribute("revision"))==1?email:"";
    }
    void write(){check("1".equals(request.getHeader("X-Interviews")),403);}
    String loginRequired(){write();String u=user();check(!u.isEmpty(),401);return u;}
    void adminOnly(){check(loginRequired().equals(admin),403);}
    final Map<String,Deque<Long>> limits=new HashMap<>();
    synchronized void throttle(String key,int max){
        long cutoff=System.currentTimeMillis()-60000;
        limits.values().removeIf(q->q.isEmpty()||q.peekLast()<cutoff);
        var q=limits.computeIfAbsent(key,k->new ArrayDeque<>());
        while(!q.isEmpty()&&q.peek()<cutoff)q.remove();
        check(q.size()<max,429);q.add(System.currentTimeMillis());
    }
}

@RestController
class Auth extends Base {
    @Autowired JavaMailSender mail;
    final Argon2PasswordEncoder passwords=Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    final String pepper=System.getenv().getOrDefault("OTP_HMAC_SECRET",token());

    @GetMapping("/actuator/health") Map<?,?> health(){return Map.of("status",count("select 1")==1?"UP":"DOWN");}
    @GetMapping("/api/v1/locales") Map<?,?> languages(){return Map.of("enabledLocales",locales,"requiredLocales",locales,"defaultLocale",locales.getFirst());}
    @GetMapping("/api/v1/me") Map<?,?> me(){
        String u=user();
        Map<String,String> positions=new HashMap<>();
        if(!u.isEmpty()) db.query("select slug,question_id from reading_position where email=?",rs->{
            positions.put(rs.getString(1),rs.getString(2));
        },u);
        return Map.of("positions",positions,"email",u,"admin",!u.isEmpty()&&u.equals(admin),"locale",u.isEmpty()?"":db.queryForObject("select coalesce(locale,'') from users where email=?",String.class,u));
    }
    @PutMapping("/api/v1/me/position") void position(@RequestBody JsonNode body){
        String email=loginRequired();
        check(db.update("""
            insert into reading_position(email,slug,question_id)
            select ?,slug,question_id from membership where question_id=? and slug=?
            on conflict(email,slug) do update set question_id=excluded.question_id
            """,email,body.path("id").asText(),body.path("slug").asText())==1,400);
    }
    @PatchMapping("/api/v1/me/preferences") void preference(@RequestBody JsonNode body){
        String locale=body.path("locale").asText();check(locales.contains(locale),400);
        db.update("update users set locale=? where email=?",locale,loginRequired());
    }
    // Keep waiting registrations out of the shared login/reset monitor.
    final java.util.concurrent.Semaphore registration=new java.util.concurrent.Semaphore(1);
    @PostMapping("/api/v1/auth/register")
    void register(@RequestBody JsonNode body){
        write();
        String email=body.path("email").asText("").strip().toLowerCase(Locale.ROOT);
        String password=body.path("password").asText("");
        check(body.path("password").isTextual()&&password.length()>=8&&password.length()<=128,400);
        String label="[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
        String atom="[a-z0-9!#$%&'*+/=?^_`{|}~-]+";
        check(email.length()<=254&&email.indexOf('@')<=64&&
            email.matches(atom+"(?:\\."+atom+")*@(?:"+label+"\\.)+[a-z]{2,63}"),400);
        check(!email.equals(admin),409);
        check(registration.tryAcquire(),429);
        try{
            throttle("register/"+request.getRemoteAddr(),5);
            try{Thread.sleep(1000);}
            catch(InterruptedException e){
                Thread.currentThread().interrupt();
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
            }
            check(count("select count(*) from users where email=?",email)==0,409);
            check(db.update("insert into users(email,password_hash) values(?,?) on conflict(email) do nothing",
                email,passwords.encode(password))==1,409);
        }finally{registration.release();}
    }

    @PostMapping("/api/v1/auth/{action}")
    synchronized void auth(@PathVariable String action,@RequestBody JsonNode body){
        write();
        if(action.equals("logout")){request.getSession().invalidate();return;}
        String email=body.path("email").asText().trim().toLowerCase(Locale.ROOT);
        check(email.length()<255&&email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"),400);
        throttle(request.getRemoteAddr(),60);throttle(email,12);
        boolean exists=count("select count(*) from users where email=?",email)>0;
        long now=System.currentTimeMillis();
        if(action.equals("codes")){
            String purpose=body.path("purpose").asText("");
            check(purpose.equals("RESET_PASSWORD"),400);
            throttle("send/"+email,1);
            if(!exists&&!email.equals(admin))return;
            String code=String.valueOf(random.nextInt(900000)+100000);
            db.update("insert into codes values(?,?,?,?,0) on conflict(email,purpose) do update set digest=excluded.digest,sent=excluded.sent,attempts=0",
                email,purpose,hash(pepper+email+purpose+code),now);
            boolean en=body.path("locale").asText().equals("en");
            String subject=en?"Interview verification code":"面试复习验证码";
            String text=code+(en?" · Valid for five minutes":" · 五分钟内有效");
            String from=System.getenv().getOrDefault("MAIL_FROM","interviews@example.com");
            String key=System.getenv("MAIL_API_KEY");
            if(key!=null){
                RestClient.create().post().uri("https://api.resend.com/emails").headers(h->h.setBearerAuth(key))
                    .body(Map.of("from",from,"to",List.of(email),"subject",subject,"text",text)).retrieve().toBodilessEntity();
            }else{
                var m=new SimpleMailMessage();m.setFrom(from);m.setTo(email);m.setSubject(subject);m.setText(text);mail.send(m);
            }
            return;
        }
        String password=body.path("password").asText();
        check(password.length()>=8&&password.length()<=128,400);
        if(action.equals("login")){
            check(exists&&passwords.matches(password,db.queryForObject("select password_hash from users where email=?",String.class,email)),401);
            var session=request.getSession();request.changeSessionId();
            session.setAttribute("email",email);
            session.setAttribute("revision",count("select revision from users where email=?",email));
            return;
        }
        check(action.equals("reset-password"),404);
        String purpose="RESET_PASSWORD";
        db.update("update codes set attempts=attempts+1 where email=? and purpose=?",email,purpose);
        tx.executeWithoutResult(t->{
            check(db.update("delete from codes where email=? and purpose=? and digest=? and sent>? and attempts<=5",
                email,purpose,hash(pepper+email+purpose+body.path("code").asText()),now-300000)==1,400);
            if(!exists&&email.equals(admin))db.update("insert into users(email,password_hash) values(?,?)",email,passwords.encode(password));
            else db.update("update users set password_hash=?,revision=revision+1 where email=?",passwords.encode(password),email);
        });
    }
}
