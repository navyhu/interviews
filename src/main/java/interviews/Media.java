package interviews;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;

@RestController
class Media extends Base {
    @PostMapping("/api/v1/assets")
    Map<?,?> upload(@RequestParam MultipartFile file) throws IOException {
        adminOnly();
        try(var stream=ImageIO.createImageInputStream(file.getInputStream())){
            var readers=ImageIO.getImageReaders(stream);
            check(readers.hasNext(),422);
            var reader=readers.next();
            try{
                reader.setInput(stream);
                check(List.of("png","jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT)),422);
                check((long)reader.getWidth(0)*reader.getHeight(0)<=8000000,422);
                var out=new ByteArrayOutputStream();
                ImageIO.write(reader.read(0),"png",out);
                check(out.size()<=2097152,413);
                String data=Base64.getEncoder().encodeToString(out.toByteArray()),id=hash(data);
                db.update("insert into assets values(?,?) on conflict do nothing",id,data);
                return Map.of("id",id);
            }finally{reader.dispose();}
        }
    }
    @GetMapping(value="/api/v1/assets/{id}",produces="image/png")
    byte[] image(@PathVariable String id){
        check(id.matches("[a-f0-9]{64}")&&count("select count(*) from translations t join questions q on q.id=t.question_id where q.status='PUBLISHED' and t.body like ?","%asset:"+id+"%")>0,404);
        var rows=db.queryForList("select encoded from assets where id=?",String.class,id);
        check(!rows.isEmpty(),404);return Base64.getDecoder().decode(rows.getFirst());
    }
}
