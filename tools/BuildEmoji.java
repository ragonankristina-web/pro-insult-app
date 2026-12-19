import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

// JDK 17. Pass a directory with emoji-test.txt (Unicode 17), ru.xml and ru-derived.xml
// (CLDR release-48), twemoji.zip (v17.0.3 source), then the Android assets directory.
class BuildEmoji {
    static String group(String name,String sub) {
        return switch(name){
            case "Smileys & Emotion" -> sub.startsWith("heart")||sub.equals("emotion")?"Сердца":"Лица";
            case "People & Body" -> sub.startsWith("hand")||sub.equals("body-parts")?"Жесты":
                sub.equals("family")?"Семья":sub.equals("person-role")?"Профессии":
                sub.matches("person-(sport|activity|resting)")?"Движение":"Люди";
            case "Animals & Nature" -> "Природа";
            case "Food & Drink" -> "Еда";
            case "Travel & Places" -> "Поездки";
            case "Activities" -> "Досуг";
            case "Objects" -> "Предметы";
            case "Symbols" -> "Знаки";
            case "Flags" -> "Флаги";
            default -> throw new IllegalArgumentException(name);
        };
    }
    public static void main(String[] args)throws Exception{
        Path src=Path.of(args[0]),out=Path.of(args[1]);
        var names=new HashMap<String,String>();
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd",false);
        factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD,"");
        for(String file:List.of("ru.xml","ru-derived.xml")){
            var list=factory.newDocumentBuilder().parse(src.resolve(file).toFile()).getElementsByTagName("annotation");
            for(int i=0;i<list.getLength();i++){
                Element e=(Element)list.item(i);
                if("tts".equals(e.getAttribute("type")))names.put(e.getAttribute("cp"),e.getTextContent());
            }
        }
        String heading="",sub="";
        int total=0;
        var data=new ByteArrayOutputStream();
        var index=new StringBuilder();
        try(var zip=new ZipFile(src.resolve("twemoji.zip").toFile())){
            for(String line:Files.readAllLines(src.resolve("emoji-test.txt"))){
                if(line.startsWith("# group: "))heading=line.substring(9);
                if(line.startsWith("# subgroup: "))sub=line.substring(12);
                if(!line.contains("; fully-qualified"))continue;
                var codes=new StringJoiner("-");
                var glyph=new StringBuilder();
                for(String part:line.split(";")[0].trim().split(" +")){
                    int c=Integer.parseInt(part,16);
                    codes.add(Integer.toHexString(c));glyph.appendCodePoint(c);
                }
                String id=codes.toString(),name=names.get(glyph.toString().replace("\ufe0f",""));
                String dir="twemoji-17.0.3/assets/72x72/";
                ZipEntry icon=zip.getEntry(dir+id+".png");
                if(icon==null)icon=zip.getEntry(dir+id.replace("-fe0f","")+".png");
                if(icon==null||name==null||name.isBlank()||name.equals("↑↑↑")){
                    System.out.println("Missing "+id+" icon="+(icon!=null)+" ru="+name);continue;
                }
                index.append(group(heading,sub)).append('\t').append(glyph).append('\t').append(name)
                    .append('\t').append(data.size()).append('\t').append(icon.getSize()).append('\n');
                try(var in=zip.getInputStream(icon)){in.transferTo(data);}
                total++;
            }
        }
        if(total!=3944)throw new IOException("Incomplete catalog: "+total);
        Files.writeString(out.resolve("emoji.tsv"),index);
        Files.write(out.resolve("emoji.bin"),data.toByteArray());
        Files.copy(src.resolve("Unicode-license.txt"),out.resolve("LICENSE-Unicode.txt"),StandardCopyOption.REPLACE_EXISTING);
        System.out.println(total+" emoji, PNG bytes "+data.size());
    }
}
