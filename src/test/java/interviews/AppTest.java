package interviews;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest(properties={"spring.datasource.url=jdbc:sqlite::memory:","spring.profiles.active=sqlite"})
@AutoConfigureMockMvc
class AppTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired Catalog catalog;
    @MockitoBean JavaMailSender mail;
    String api="/api/v1/";
    @Test void kamaLink(){
        var item=(com.fasterxml.jackson.databind.node.ObjectNode)catalog.parse(db.queryForObject(
            "select content from questions where id='sample-leetcode'",String.class));
        item.put("externalId","kamacoder/1065");
        item.remove("leetcodeUrl");
        var translations=item.putObject("translations");
        for(String lang:catalog.locales)translations.set(lang,catalog.parse(db.queryForObject(
            "select body from translations where question_id='sample-leetcode' and locale=?",String.class,lang)));
        item.put("kamaUrl","https://kamacoder.com/problempage.php?pid=1065");
        org.junit.jupiter.api.Assertions.assertEquals("kama/1065",catalog.validate(item).fp());
        item.put("kamaUrl","https://kamacoder.com.example.org/problempage.php?pid=1065");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->catalog.validate(item));
    }
    @Autowired Auth auth;
    @Test void registrationLimits() throws Exception {
        String ip="192.0.2.1";
        var request=post(api+"auth/register").with(r->{r.setRemoteAddr(ip);return r;})
            .header("X-Interviews","1").contentType("application/json")
            .content("{\"email\":\"busy@example.org\",\"password\":\"test123456\"}");
        auth.registration.acquire();
        try{
            mvc.perform(request).andExpect(status().isTooManyRequests());
        }finally{auth.registration.release();}
        for(int i=0;i<5;i++)auth.throttle("register/"+ip,5);
        mvc.perform(request).andExpect(status().isTooManyRequests());
    }

    @Test void progress() throws Exception {
        mvc.perform(get(api+"questions?locale=en")).andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Can a HashMap key change?"));
        String path=api+"me/progress/map";
        mvc.perform(put(path).header("X-Interviews","1").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        String data="{\"email\":\"test@example.org\",\"password\":\"test123456\"";
        var form=data+"}";
        String register=api+"auth/register";
        mvc.perform(post(register).header("X-Interviews","1").contentType("application/json").content(form.replace("test@","test..@"))).andExpect(status().isBadRequest());
        mvc.perform(post(register).header("X-Interviews","1").contentType("application/json").content(form)).andExpect(status().isOk());
        mvc.perform(post(register).header("X-Interviews","1").contentType("application/json").content(form.replace("test@"," TEST@"))).andExpect(status().isConflict());
        mvc.perform(post(api+"auth/codes").header("X-Interviews","1").contentType("application/json").content(form)).andExpect(status().isBadRequest());
        verifyNoInteractions(mail);
        mvc.perform(post(api+"auth/codes").header("X-Interviews","1").contentType("application/json").content(data+",\"purpose\":\"RESET_PASSWORD\"}")).andExpect(status().isOk());
        var sent=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        mvc.perform(post(api+"auth/reset-password").header("X-Interviews","1").contentType("application/json")
            .content(data+",\"code\":\""+sent.getValue().getText().substring(0,6)+"\"}")).andExpect(status().isOk());
        var session=new MockHttpSession();
        mvc.perform(post(api+"auth/login").session(session).header("X-Interviews","1").contentType("application/json").content(data+"}")).andExpect(status().isOk());
        mvc.perform(put(path).session(session).header("X-Interviews","1").contentType("application/json").content("{\"level\":\"PARTIAL\"}")).andExpect(status().isOk());
        mvc.perform(get(api+"questions?levels=PARTIAL").session(session)).andExpect(jsonPath("$[0].id").value("map"));
        mvc.perform(put(api+"me/position").session(session).header("X-Interviews","1")
            .contentType("application/json").content("{\"slug\":\"java\",\"id\":\"map\"}")).andExpect(status().isOk());
        mvc.perform(get(api+"me").session(session)).andExpect(jsonPath("$.positions.java").value("map"));
        var second=new MockHttpSession();
        db.update("insert into users(email,password_hash) values('second@example.org','unused')");
        second.setAttribute("email","second@example.org");
        second.setAttribute("revision",0);
        mvc.perform(get(api+"me").session(second)).andExpect(jsonPath("$.positions.java").doesNotExist());
        mvc.perform(get(api+"questions?levels=PARTIAL").session(second)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(api+"questions")).andExpect(jsonPath("$[0].level").value("UNSEEN"));
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void personalExclusions() throws Exception {
        var first=new MockHttpSession();
        var other=new MockHttpSession();
        for(var session:java.util.List.of(first,other)){
            String email=session.getId()+"@example.org";
            db.update("insert into users(email,password_hash) values(?,?)",email,"unused");
            session.setAttribute("email",email);
            session.setAttribute("revision",0);
        }
        String path=api+"me/exclusions/map";
        String filter=api+"questions?categories=java&difficulties=MEDIUM,HARD";
        db.update("insert into progress values(?,?,?)",first.getAttribute("email"),"map","PARTIAL");
        mvc.perform(put(path).header("X-Interviews","1")).andExpect(status().isUnauthorized());
        mvc.perform(put(path).session(first).header("X-Interviews","1")).andExpect(status().isOk());
        mvc.perform(get(filter).session(first)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(filter).session(other)).andExpect(jsonPath("$[0].excluded").value(false));
        mvc.perform(get(filter)).andExpect(jsonPath("$[0].id").value("map"));
        mvc.perform(get(filter+"&includeExcluded=true").session(first)).andExpect(jsonPath("$[0].excluded").value(true));
        for(boolean include:new boolean[]{true,false}){
            String body="""
                {"categories":["java"],"difficulties":["MEDIUM"],"levels":["PARTIAL"],"includeExcluded":%s}
                """.formatted(include);
            mvc.perform(post(api+"practice/random").session(first).header("X-Interviews","1").contentType("application/json").content(body))
                .andExpect(jsonPath("$.length()").value(include?1:0));
        }
        mvc.perform(delete(path).header("X-Interviews","1").session(first)).andExpect(status().isOk());
        mvc.perform(get(filter).session(first)).andExpect(jsonPath("$[0].level").value("PARTIAL"));
        mvc.perform(get(api+"questions?categories=java&difficulties=EASY")).andExpect(jsonPath("$.length()").value(0));
    }
    @org.springframework.transaction.annotation.Transactional
    @Test void imports() throws Exception {
        db.update("insert into agent_keys(id,digest,expires) values(?,?,?)","k",catalog.hash("sample"),Long.MAX_VALUE);
        String text="{\"title\":\"Test\",\"answerMd\":\"a\",\"analysisMd\":\"b\",\"promptMd\":\"p\"}";
        String payload="""
        {"environment":"test","instanceId":"local","items":[{"externalId":"x","categorySlugs":["cloud"],"subcategorySlugs":{"cloud":"aws"},
        "topics":[{"translations":{"en":{"name":"Cloud"},"zh-CN":{"name":"云"}}}],
        "translations":{"en":%s,"zh-CN":%s}},{}]}
        """.formatted(text,text);
        String url=api+"imports/questions?dryRun=";
        for(String expected:new String[]{"WOULD_CREATE","CREATED","DUPLICATE"}){
            mvc.perform(post(url+expected.startsWith("WOULD")).header("Authorization","Bearer sample").contentType("application/json").content(payload))
               .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value(expected)).andExpect(jsonPath("$[1].status").value("INVALID"));
        }
        mvc.perform(get(api+"questions?categories=cloud")).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(api+"questions?subcategories=cloud/aws")).andExpect(jsonPath("$[0].title").value("Test"));
        mvc.perform(post(url+"true").header("Authorization","Bearer sample").contentType("application/json")
            .content(payload.replace("aws","collections"))).andExpect(jsonPath("$[0].status").value("INVALID"));
        db.update("update settings set review=1");
        String other=payload.replace("Test","Different").replace("\"x\"","\"y\"");
        mvc.perform(post(url+"false").header("Authorization","Bearer sample").contentType("application/json").content(other))
            .andExpect(jsonPath("$[0].publicationStatus").value("PENDING_REVIEW"));
        mvc.perform(get(api+"questions?categories=cloud")).andExpect(jsonPath("$.length()").value(2));
        db.update("delete from agent_keys");
        mvc.perform(get(api+"agent/context").header("Authorization","Bearer sample")).andExpect(status().isUnauthorized());
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void embeddedImages() throws Exception {
        db.update("insert into agent_keys values(?,?,?,1)","image",catalog.hash("image"),Long.MAX_VALUE);
        db.update("update settings set review=0");
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,1),"png",bytes);
        String data=java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        String patch="""
            {"images":{"fig":"%s"},"translations":{"en":{"promptMd":"Look ![chart](image:fig)"},
             "zh-CN":{"promptMd":"![图](image:fig)"}}}
            """.formatted(data);
        String body="""
            {"environment":"test","instanceId":"local","category":"java","questionId":"map",
             "action":"UPDATE","revision":2,"patch":%s}
            """.formatted(patch);
        String batch="""
            {"environment":"test","instanceId":"local","items":[{"externalId":"pic","categorySlugs":["cloud"],
            "topics":[{"translations":{"en":{"name":"Cloud"},"zh-CN":{"name":"云"}}}],
            "images":{"fig":"%s"},"translations":{"en":%s,"zh-CN":%s}}]}
            """;
        String text="""
            {"title":"pic","promptMd":"p","analysisMd":"b","answerMd":"![chart](image:fig)"}
            """;
        String url=api+"imports/questions?dryRun=";
        for(String expected:new String[]{"INVALID","WOULD_CREATE"}){
            mvc.perform(post(url+expected.startsWith("WOULD")).header("Authorization","Bearer image")
                .contentType("application/json").content(batch.formatted(expected.equals("INVALID")?"bad":data,text,text)))
                .andExpect(jsonPath("$[0].status").value(expected));
        }
        String path=api+"agent/changes?dryRun=";
        for(boolean dry:new boolean[]{true,false}){
            mvc.perform(post(path+dry).header("Authorization","Bearer image").contentType("application/json").content(body))
                .andExpect(jsonPath("$.status").value(dry?"WOULD_UPDATE":"APPLIED"));
            org.junit.jupiter.api.Assertions.assertEquals(dry?0:1,catalog.count("select count(*) from assets"));
        }
        var id=db.queryForObject("select id from assets",String.class);
        mvc.perform(get(api+"assets/"+id)).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(2,catalog.count("select count(*) from translations where body like ?","%asset:"+id+"%"));
        for(String expected:new String[]{"CREATED","DUPLICATE"}){
            mvc.perform(post(url+"false").header("Authorization","Bearer image")
                .contentType("application/json").content(batch.formatted(data,text,text)))
                .andExpect(jsonPath("$[0].status").value(expected));
        }
        org.junit.jupiter.api.Assertions.assertEquals(1,catalog.count("select count(*) from assets"));
    }

    private org.springframework.test.web.servlet.ResultActions command(String action,int revision,boolean dry) throws Exception {
        String patch=action.equals("UPDATE")?",\"patch\":{\"translations\":{\"en\":{\"title\":\"New title\"}}}":"";
        String data="""
            {"environment":"test","instanceId":"local","category":"java","questionId":"map",
             "action":"%s","revision":%d%s}
            """.formatted(action,revision,patch);
        return mvc.perform(post(api+"agent/changes?dryRun="+dry).header("Authorization","Bearer editor")
            .contentType("application/json").content(data));
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void maintenance() throws Exception {
        db.update("insert into agent_keys values(?,?,?,0)","editor",catalog.hash("editor"),Long.MAX_VALUE);
        db.update("update settings set review=0");
        mvc.perform(get(api+"agent/questions?category=java").header("Authorization","Bearer editor"))
            .andExpect(jsonPath("$[0].item.translations.en.title").exists())
            .andExpect(jsonPath("$[0].revision").value(2));
        command("UPDATE",2,true).andExpect(jsonPath("$.after.translations.en.title").value("New title"));
        command("UPDATE",2,false).andExpect(status().isForbidden());
        db.update("update agent_keys set maintenance=1 where id='editor'");
        command("UPDATE",2,false).andExpect(jsonPath("$.revision").value(3));
        command("ARCHIVE",2,false).andExpect(status().isConflict());
        command("DETACH",3,false).andExpect(status().isUnprocessableEntity());
        command("ARCHIVE",3,false).andExpect(jsonPath("$.revision").value(4));
        mvc.perform(get(api+"questions?categories=java")).andExpect(jsonPath("$.length()").value(0));
        command("RESTORE",4,false).andExpect(jsonPath("$.revision").value(5));
        db.update("update settings set review=1");
        command("ARCHIVE",5,false).andExpect(jsonPath("$.status").value("PENDING_REVIEW"));
        mvc.perform(get(api+"questions?categories=java&locale=en")).andExpect(jsonPath("$[0].title").value("New title"));
        var payload=db.queryForObject("select payload from question_changes where question_id='map'",String.class);
        catalog.maintain(catalog.parse(payload),false,true);
        mvc.perform(get(api+"questions?categories=java")).andExpect(jsonPath("$.length()").value(0));
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void subcategoryFilters() throws Exception {
        mvc.perform(get(api+"questions?subcategories=java/collections&difficulties=MEDIUM"))
            .andExpect(jsonPath("$[0].id").value("map"))
            .andExpect(jsonPath("$[0].subcategorySlugs.java").value("collections"));
        mvc.perform(get(api+"questions?subcategories=java/concurrency")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(api+"questions?subcategories=java/collections,cpp/raii")).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(post(api+"practice/random").header("X-Interviews","1").contentType("application/json")
            .content("{\"subcategories\":[\"leetcode/hash-table\"]}"))
            .andExpect(jsonPath("$[0].id").value("sample-leetcode"));
        db.update("insert into agent_keys values(?,?,?,1)","child",catalog.hash("child"),Long.MAX_VALUE);
        db.update("update settings set review=0");
        var create="""
            {"environment":"test","instanceId":"local","parent":"java","slug":"maps","labels":{"en":"Maps","zh-CN":"映射"}}
            """;
        for(boolean dry:new boolean[]{true,false}){
            mvc.perform(post(api+"agent/subcategories?dryRun="+dry).header("Authorization","Bearer child").contentType("application/json").content(create))
                .andExpect(jsonPath("$.status").value(dry?"WOULD_CREATE":"CREATED"));
        }
        var move="""
            {"environment":"test","instanceId":"local","category":"java","action":"UPDATE","questionId":"map",
             "revision":2,"patch":{"subcategory":"maps"}}
            """;
        mvc.perform(post(api+"agent/changes?dryRun=false").header("Authorization","Bearer child")
            .contentType("application/json").content(move.replace("maps","raii"))).andExpect(status().isUnprocessableEntity());
        mvc.perform(post(api+"agent/changes?dryRun=false").header("Authorization","Bearer child")
            .contentType("application/json").content(move)).andExpect(jsonPath("$.status").value("APPLIED"));
        mvc.perform(get(api+"agent/questions?category=java&subcategory=maps").header("Authorization","Bearer child"))
            .andExpect(jsonPath("$[0].item.subcategorySlugs.java").value("maps"));
        mvc.perform(get(api+"questions?subcategories=java/collections")).andExpect(jsonPath("$.length()").value(0));
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void agentCategories() throws Exception {
        String path=api+"agent/categories";
        String body="""
            {"environment":"test","instanceId":"local","slug":"jvm","labels":{"zh-CN":"虚拟机","en":"JVM"}}
            """;
        String auth="Bearer category-test";
        db.update("insert into agent_keys values(?,?,?,0)","cat",catalog.hash("category-test"),Long.MAX_VALUE);
        db.update("update settings set review=0");
        mvc.perform(post(path).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).header("Authorization",auth).contentType("application/json").content(body))
            .andExpect(jsonPath("$.status").value("WOULD_CREATE"));
        var write=path+"?dryRun=false";
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body))
            .andExpect(status().isForbidden());
        db.update("update agent_keys set maintenance=1 where id='cat'");
        db.update("update settings set review=1");
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body))
            .andExpect(status().isForbidden());
        db.update("update settings set review=0");
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body.replace("local","wrong")))
            .andExpect(status().isConflict());
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body.replace("jvm","Invalid Slug")))
            .andExpect(status().isBadRequest());
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body.replace("虚拟机"," ")))
            .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(write).header("Authorization",auth).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CREATED"));
        mvc.perform(get(api+"agent/context").header("Authorization",auth))
            .andExpect(jsonPath("$.categories[?(@.slug=='jvm')].subcategories[0].slug").value(org.hamcrest.Matchers.contains("general")));
        for(String endpoint:new String[]{path,write}){
            mvc.perform(post(endpoint).header("Authorization",auth).contentType("application/json").content(body))
                .andExpect(status().isConflict());
        }
    }
}
