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
    @Test void progress() throws Exception {
        mvc.perform(get(api+"questions?locale=en")).andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Can a HashMap key change?"));
        String path=api+"me/progress/map";
        mvc.perform(put(path).header("X-Interviews","1").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        String data="{\"email\":\"test@example.org\",\"password\":\"test123456\"";
        mvc.perform(post(api+"auth/codes").header("X-Interviews","1").contentType("application/json").content(data+"}")).andExpect(status().isOk());
        var sent=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        var form=data+",\"code\":\""+sent.getValue().getText().substring(0,6)+"\"}";
        mvc.perform(post(api+"auth/register").header("X-Interviews","1").contentType("application/json").content(form)).andExpect(status().isOk());
        mvc.perform(post(api+"auth/register").header("X-Interviews","1").contentType("application/json").content(form)).andExpect(status().isBadRequest());
        var session=new MockHttpSession();
        mvc.perform(post(api+"auth/login").session(session).header("X-Interviews","1").contentType("application/json").content(data+"}")).andExpect(status().isOk());
        mvc.perform(put(path).session(session).header("X-Interviews","1").contentType("application/json").content("{\"level\":\"PARTIAL\"}")).andExpect(status().isOk());
        mvc.perform(get(api+"questions?levels=PARTIAL").session(session)).andExpect(jsonPath("$[0].id").value("map"));
        var second=new MockHttpSession();
        db.update("insert into users(email,password_hash) values('second@example.org','unused')");
        second.setAttribute("email","second@example.org");
        second.setAttribute("revision",0);
        mvc.perform(get(api+"questions?levels=PARTIAL").session(second)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(api+"questions")).andExpect(jsonPath("$[0].level").value("UNSEEN"));
    }
    @Test void imports() throws Exception {
        db.update("insert into agent_keys values(?,?,?)","k",catalog.hash("sample"),Long.MAX_VALUE);
        String text="{\"title\":\"Test\",\"answerMd\":\"a\",\"analysisMd\":\"b\",\"promptMd\":\"p\"}";
        String payload="""
        {"environment":"test","instanceId":"local","items":[{"externalId":"x","categorySlugs":["cloud"],
        "topics":[{"translations":{"en":{"name":"Cloud"},"zh-CN":{"name":"云"}}}],
        "translations":{"en":%s,"zh-CN":%s}},{}]}
        """.formatted(text,text);
        String url=api+"imports/questions?dryRun=";
        for(String expected:new String[]{"WOULD_CREATE","CREATED","DUPLICATE"}){
            mvc.perform(post(url+expected.startsWith("WOULD")).header("Authorization","Bearer sample").contentType("application/json").content(payload))
               .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value(expected)).andExpect(jsonPath("$[1].status").value("INVALID"));
        }
        mvc.perform(get(api+"questions?categories=cloud")).andExpect(jsonPath("$.length()").value(2));
        db.update("update settings set review=1");
        String other=payload.replace("Test","Different").replace("\"x\"","\"y\"");
        mvc.perform(post(url+"false").header("Authorization","Bearer sample").contentType("application/json").content(other))
            .andExpect(jsonPath("$[0].publicationStatus").value("PENDING_REVIEW"));
        mvc.perform(get(api+"questions?categories=cloud")).andExpect(jsonPath("$.length()").value(2));
        db.update("delete from agent_keys");
        mvc.perform(get(api+"agent/context").header("Authorization","Bearer sample")).andExpect(status().isUnauthorized());
    }
}
