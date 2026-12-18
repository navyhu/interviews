package interviews;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.util.*;

@RestController
class Catalog extends Base {

    @GetMapping("/api/v1/categories") List<?> categories(){
        return db.query("select * from categories order by slug",(r,n)->Map.of("slug",r.getString(1),"labels",parse(r.getString(2))));
    }
    @PostMapping("/api/v1/admin/categories") void createCategory(@RequestBody JsonNode body){
        adminOnly();
        String slug=body.path("slug").asText();
        check(slug.matches("[a-z0-9-]{1,64}"),400);
        for(String l:locales)check(!body.path("labels").path(l).asText("").isBlank(),422);
        check(db.update("insert into categories values(?,?) on conflict do nothing",slug,body.path("labels").toString())==1,409);
    }

    @GetMapping("/api/v1/questions")
    List<ObjectNode> questions(@RequestParam(defaultValue="zh-CN") String locale,
            @RequestParam(defaultValue="") List<String> categories,@RequestParam(defaultValue="") List<String> levels,
            @RequestParam(defaultValue="false") boolean pending){
        if(pending)adminOnly();
        String u=user();
        check(!u.isEmpty()||levels.isEmpty(),401);
        check(locales.contains(locale),400);
        var args=new ArrayList<Object>(List.of(locale,u,pending?"PENDING_REVIEW":"PUBLISHED"));
        String sql="""
            select q.id,q.content,t.body,coalesce(p.level,'UNSEEN') as mastery from questions q
            join translations t on t.question_id=q.id and t.locale=?
            left join progress p on p.question_id=q.id and p.email=?
            where q.status=?
            """;
        if(!categories.isEmpty()){
            sql+=" and exists(select 1 from membership m where m.question_id=q.id and m.slug in ("+String.join(",",Collections.nCopies(categories.size(),"?"))+"))";
            args.addAll(categories);
        }
        if(!levels.isEmpty()){
            sql+=" and coalesce(p.level,'UNSEEN') in ("+String.join(",",Collections.nCopies(levels.size(),"?"))+")";
            args.addAll(levels);
        }
        return db.query(sql+" order by q.id",(r,n)->{
            var item=(ObjectNode)parse(r.getString(2));
            item.setAll((ObjectNode)parse(r.getString(3)));return item.put("id",r.getString(1)).put("level",r.getString(4));
        },args.toArray());
    }
    List<String> strings(JsonNode n){
        var values=new ArrayList<String>();n.forEach(x->values.add(x.asText()));return values;
    }
    @PostMapping("/api/v1/practice/random") List<?> practice(@RequestBody JsonNode b){
        write();
        var items=questions(b.path("locale").asText("zh-CN"),strings(b.path("categories")),strings(b.path("levels")),false);
        Collections.shuffle(items,random);
        return items.stream().limit(Math.clamp(b.path("count").asInt(1),1,50)).toList();
    }
    @PutMapping("/api/v1/me/progress/{id}") void mark(@PathVariable String id,@RequestBody JsonNode body){
        String u=loginRequired(), level=body.path("level").asText();
        check(levels.contains(level),400);
        check(count("select count(*) from questions where id=? and status='PUBLISHED'",id)==1,404);
        db.update("insert into progress values(?,?,?) on conflict(email,question_id) do update set level=excluded.level",u,id,level);
    }
    @DeleteMapping("/api/v1/me/progress/{id}") void clear(@PathVariable String id){
        db.update("delete from progress where email=? and question_id=?",loginRequired(),id);
    }

    boolean review(){return count("select review from settings where id=1")==1;}
    @GetMapping("/api/v1/admin/import-settings") Map<?,?> settings(){adminOnly();return Map.of("reviewRequired",review());}
    @PutMapping("/api/v1/admin/import-settings") void settings(@RequestBody JsonNode b){
        adminOnly();check(b.path("reviewRequired").isBoolean(),400);
        db.update("update settings set review=? where id=1",b.get("reviewRequired").asBoolean()?1:0);
    }
    @PostMapping("/api/v1/admin/questions/publish") void publish(@RequestBody List<String> ids){
        adminOnly();for(String id:ids)db.update("update questions set status='PUBLISHED' where id=? and status='PENDING_REVIEW'",id);
    }
    @PostMapping("/api/v1/admin/api-keys") Map<?,?> key(@RequestParam(defaultValue="false") boolean maintenance){
        adminOnly();String secret=token(),id=UUID.randomUUID().toString();
        db.update("insert into agent_keys(id,digest,expires,maintenance) values(?,?,?,?)",id,hash(secret),System.currentTimeMillis()+90L*86400000,maintenance?1:0);
        return Map.of("id",id,"secret",secret);
    }
    @GetMapping("/api/v1/admin/api-keys") List<?> keys(){adminOnly();return db.queryForList("select id,expires,maintenance from agent_keys");}
    @DeleteMapping("/api/v1/admin/api-keys/{id}") void revoke(@PathVariable String id){adminOnly();db.update("delete from agent_keys where id=?",id);}
    void agent(){
        String h=request.getHeader("Authorization");
        check(h!=null&&h.startsWith("Bearer ")&&count("select count(*) from agent_keys where digest=? and expires>?",hash(h.substring(7)),System.currentTimeMillis())==1,401);
        throttle(hash(h),100);
    }
    @GetMapping("/api/v1/agent/context") Map<?,?> context(){
        agent();return Map.of("maintenance",canMaintain(),"environment",env,"instanceId",instance,"categories",categories(),"requiredLocales",locales,"enabledLocales",locales,"reviewRequired",review());
    }
    void valid(boolean ok){if(!ok)throw new IllegalArgumentException();}
    void field(JsonNode n,String key){valid(n.path(key).isTextual()&&!n.path(key).asText().isBlank());}
    record Checked(ObjectNode item,JsonNode translations,Set<String> slugs,String fp){}
    Checked validate(JsonNode input){
        valid(input.isObject());
        ObjectNode item=input.deepCopy();
        field(item,"externalId");
        String ext=item.get("externalId").asText();
        var translations=item.remove("translations");
        valid(translations!=null&&translations.isObject());
        valid(item.path("topics").isArray()&&!item.path("topics").isEmpty());
        for(String l:locales){
            var t=translations.path(l);
            for(String k:List.of("title","promptMd","answerMd","analysisMd"))field(t,k);
            for(var topic:item.get("topics"))field(topic.path("translations").path(l),"name");
        }
        valid(item.path("categorySlugs").isArray());
        var slugs=new TreeSet<>(strings(item.path("categorySlugs")));
        valid(!slugs.isEmpty());
        for(String s:slugs)valid(count("select count(*) from categories where slug=?",s)>0);
        String url=item.path("leetcodeUrl").asText("");
        if(item.has("leetcodeUrl"))field(item,"leetcodeUrl");
        valid(!item.has("sources")||item.get("sources").isArray());
        for(var source:item.path("sources")){
            field(source,"url");
            valid(source.get("url").asText().startsWith("https://"));
        }
        boolean lc=!url.isBlank()||slugs.contains("leetcode");
        valid(!item.has("solutions")||item.get("solutions").isArray());
        if(lc){
            valid(url.matches("https://leetcode\\.(com|cn)/problems/[a-z0-9-]+/?"));
            valid(item.path("solutions").isArray()&&!item.path("solutions").isEmpty());
        }
        for(var sol:item.path("solutions"))for(String k:List.of("programmingLanguage","code","timeComplexity","spaceComplexity"))field(sol,k);
        String fp=lc?"lc/"+url.split("/")[4]:slugs+"/"+translations.path("en").get("title").asText().strip().toLowerCase(Locale.ROOT);
        return new Checked(item,translations,slugs,fp);
    }
    Map<String,String> save(JsonNode input,boolean dry,String status){
        var checked=validate(input);
        var item=checked.item();
        var translations=checked.translations();
        var slugs=checked.slugs();
        String ext=item.get("externalId").asText(),fp=checked.fp();
        var rows=db.queryForList("select id,content,external_id from questions where external_id=? or fingerprint=?",ext,fp);
        if(!rows.isEmpty()){
            var r=rows.getFirst();String id=r.get("id").toString();
            boolean same=parse(r.get("content").toString()).equals(item);
            for(String l:locales)same&=parse(db.queryForObject("select body from translations where question_id=? and locale=?",String.class,id,l)).equals(translations.get(l));
            return Map.of("status",same||!ext.equals(r.get("external_id"))?"DUPLICATE":"CONFLICT","questionId",id);
        }
        if(dry)return Map.of("status","WOULD_CREATE");
        String id=UUID.randomUUID().toString();
        db.update("insert into questions(id,external_id,fingerprint,content,status) values(?,?,?,?,?)",id,ext,fp,item.toString(),status);
        for(String l:locales)db.update("insert into translations values(?,?,?)",id,l,translations.get(l).toString());
        for(String s:slugs)db.update("insert into membership values(?,?)",id,s);
        return Map.of("status","CREATED","publicationStatus",status,"questionId",id);
    }
    @PostMapping("/api/v1/imports/questions")
    List<?> imports(@RequestParam(defaultValue="true") boolean dryRun,@RequestBody JsonNode b){
        agent();check(env.equals(b.path("environment").asText())&&instance.equals(b.path("instanceId").asText()),409);
        var items=b.path("items");check(items.isArray()&&items.size()<=50,400);
        String status=review()?"PENDING_REVIEW":"PUBLISHED";
        var results=new ArrayList<Map<String,String>>();
        for(var item:items){
            var result=new HashMap<String,String>();result.put("externalId",item.path("externalId").asText());
            try{result.putAll(tx.execute(t->save(item,dryRun,status)));}
            catch(IllegalArgumentException e){result.put("status","INVALID");}
            catch(org.springframework.dao.DuplicateKeyException e){result.put("status","CONFLICT");}
            results.add(result);
        }
        return results;
    }
    @PostMapping("/api/v1/admin/questions") Map<?,?> create(@RequestBody JsonNode item){
        adminOnly();return tx.execute(t->save(item,false,"PUBLISHED"));
    }
    boolean canMaintain(){
        String secret=request.getHeader("Authorization").substring(7);
        return count("select count(*) from agent_keys where digest=? and maintenance=1",hash(secret))==1;
    }

    @GetMapping("/api/v1/agent/questions")
    List<ObjectNode> inventory(@RequestParam String category){
        agent();
        check(count("select count(*) from categories where slug=?",category)==1,404);
        var result=new LinkedHashMap<String,ObjectNode>();
        db.query("""
            select q.*, t.locale,t.body,c.id as pending from questions q
            join membership m on m.question_id=q.id
            join translations t on t.question_id=q.id
            left join question_changes c on c.question_id=q.id
            where m.slug=? order by q.id,t.locale
            """, (org.springframework.jdbc.core.RowCallbackHandler)r->{
                String id=r.getString("id");
                if(!result.containsKey(id)){
                    var item=(ObjectNode)parse(r.getString("content"));
                    item.put("externalId",r.getString("external_id"));
                    item.putObject("translations");
                    var row=json.createObjectNode().put("questionId",id).put("revision",r.getInt("revision"))
                        .put("status",r.getString("status")).put("pendingChange",r.getString("pending")!=null);
                    row.set("item",item);
                    result.put(id,row);
                }
                ((ObjectNode)result.get(id).at("/item/translations")).set(r.getString("locale"),parse(r.getString("body")));
            },category);
        return List.copyOf(result.values());
    }

    // The category, revision and question ID must all refer to the same snapshot.
    Map<String,Object> maintain(JsonNode command,boolean dry,boolean approve){
        String id=command.path("questionId").asText(),category=command.path("category").asText();
        String action=command.path("action").asText();
        int version=command.path("revision").asInt(-1);
        valid(List.of("UPDATE","DETACH","ARCHIVE","RESTORE").contains(action));
        valid(action.equals("UPDATE")||!command.has("patch"));
        var rows=db.queryForList("""
            select q.* from questions q join membership m on m.question_id=q.id
            where q.id=? and q.revision=? and m.slug=?
            """,id,version,category);
        check(rows.size()==1,409);
        if(!approve)check(count("select count(*) from question_changes where question_id=?",id)==0,409);
        var r=rows.getFirst();
        boolean restore=action.equals("RESTORE"),archive=action.equals("ARCHIVE");
        check((restore?"ARCHIVED":"PUBLISHED").equals(r.get("status")),409);
        var item=(ObjectNode)parse(r.get("content").toString());
        item.put("externalId",r.get("external_id").toString());
        ObjectNode texts=item.putObject("translations");
        for(var tr:db.queryForList("select locale,body from translations where question_id=?",id))
            texts.set(tr.get("locale").toString(),parse(tr.get("body").toString()));
        var before=item.deepCopy();
        var groups=strings(item.path("categorySlugs"));
        if(action.equals("DETACH")){
            valid(groups.remove(category)&&!groups.isEmpty());
            item.set("categorySlugs",json.valueToTree(groups));
        }else if(action.equals("UPDATE")){
            JsonNode patch=command.path("patch");
            valid(patch.isObject()&&!patch.isEmpty());
            patch.fields().forEachRemaining(entry->{
                String key=entry.getKey();
                var value=entry.getValue();
                if(key.equals("translations")){
                    valid(value.isObject());
                    value.fields().forEachRemaining(lang->{
                        valid(locales.contains(lang.getKey())&&lang.getValue().isObject());
                        lang.getValue().fieldNames().forEachRemaining(k->valid(List.of("title","promptMd","answerMd","analysisMd").contains(k)));
                        ((ObjectNode)texts.get(lang.getKey())).setAll((ObjectNode)lang.getValue());
                    });
                }else{
                    valid(List.of("topics","sources","solutions","leetcodeUrl","difficulty").contains(key));
                    item.set(key,value);
                }
            });
            if(before.equals(item))return Map.of("status","UNCHANGED");
        }
        var checked=validate(item);
        check(count("select count(*) from questions where fingerprint=? and id<>?",checked.fp(),id)==0,409);
        String status=archive?"ARCHIVED":"PUBLISHED";
        if(dry)return Map.of("status","WOULD_"+action,"before",before,"after",item,"targetStatus",status,"reviewRequired",review());
        if(!approve&&review()){
            db.update("insert into question_changes values(?,?,?)",UUID.randomUUID().toString(),id,command.toString());
            return Map.of("status","PENDING_REVIEW");
        }
        check(db.update("update questions set content=?,fingerprint=?,status=?,revision=revision+1 where id=? and revision=?",
            checked.item().toString(),checked.fp(),status,id,version)==1,409);
        for(String lang:locales)db.update("update translations set body=? where question_id=? and locale=?",texts.get(lang).toString(),id,lang);
        if(action.equals("DETACH"))db.update("delete from membership where question_id=? and slug=?",id,category);
        return Map.of("status","APPLIED","revision",version+1);
    }

    @PostMapping("/api/v1/agent/changes")
    Map<String,Object> change(@RequestBody JsonNode body,@RequestParam(defaultValue="true") boolean dryRun){
        agent();
        check(env.equals(body.path("environment").asText())&&instance.equals(body.path("instanceId").asText()),409);
        check(dryRun||canMaintain(),403);
        return tx.execute(t->maintain(body,dryRun,false));
    }

    @GetMapping("/api/v1/admin/changes")
    List<?> changes(){
        adminOnly();
        return db.query("""
            select c.id,c.payload,t.body,q.content from question_changes c
            join translations t on t.question_id=c.question_id and t.locale='zh-CN'
            join questions q on q.id=c.question_id
            """,(r,n)->Map.of("id",r.getString(1),"command",parse(r.getString(2)),
                "title",parse(r.getString(3)).path("title"),"categories",parse(r.getString(4)).path("categorySlugs")));
    }
    @PostMapping("/api/v1/admin/changes/{id}")
    void resolve(@PathVariable String id,@RequestParam boolean approve){
        adminOnly();
        tx.executeWithoutResult(t->{
            var rows=db.queryForList("select payload from question_changes where id=?",String.class,id);
            check(rows.size()==1,404);
            if(approve)maintain(parse(rows.getFirst()),false,true);
            check(db.update("delete from question_changes where id=?",id)==1,409);
        });
    }

    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class) @ResponseStatus(HttpStatus.CONFLICT)
    void conflict(){}
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    void invalid(){}
}
