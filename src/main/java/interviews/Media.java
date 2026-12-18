package interviews;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;

@RestController
class Media extends Base {
    static String normalize(String encoded) {
        if(encoded.length()>5592408)throw new IllegalArgumentException();
        byte[] bytes=Base64.getDecoder().decode(encoded);
        if(bytes.length>4194304)throw new IllegalArgumentException();
        try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext())throw new IllegalArgumentException();
            var reader=readers.next();
            try{
                reader.setInput(stream);
                if(!List.of("png","jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT)))throw new IllegalArgumentException();
                if((long)reader.getWidth(0)*reader.getHeight(0)>8000000)throw new IllegalArgumentException();
                var out=new ByteArrayOutputStream();
                ImageIO.write(reader.read(0),"png",out);
                if(out.size()>2097152)throw new IllegalArgumentException();
                return Base64.getEncoder().encodeToString(out.toByteArray());
            }finally{reader.dispose();}
        }catch(IOException e){throw new IllegalArgumentException(e);}
    }
    @GetMapping(value="/api/v1/assets/{id}",produces="image/png")
    byte[] image(@PathVariable String id){
        check(id.matches("[a-f0-9]{64}")&&count("select count(*) from translations t join questions q on q.id=t.question_id where q.status='PUBLISHED' and t.body like ?","%asset:"+id+"%")>0,404);
        var rows=db.queryForList("select encoded from assets where id=?",String.class,id);
        check(!rows.isEmpty(),404);return Base64.getDecoder().decode(rows.getFirst());
    }
}
