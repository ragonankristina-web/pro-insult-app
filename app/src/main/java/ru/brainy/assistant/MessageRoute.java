package ru.brainy.assistant;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MessageRoute {
    private static final Pattern APP=Pattern.compile(
        "(?:^| )(?:в |через )?(телеграм мессенджер|телеграмм?(?:е|у)?|telegram|вк|в к|вконтакте|в контакте|вэ ка|вэка|vk)(?= |$)");
    final boolean telegram;
    final String name;
    final boolean video;
    final boolean audio;

    MessageRoute(boolean telegram,String name,boolean video,boolean audio){
        this.telegram=telegram;
        this.name=name;
        this.video=video;
        this.audio=audio;
    }
    String service(){return telegram?"Telegram":"ВКонтакте";}
    String title(){return name.isEmpty()?service():service()+" · "+name;}

    static MessageRoute parse(String text){
        String command=Speech.command(text);
        if(!command.matches("^(отправь|пошли|напиши|запиши|передай|сообщение|голосовое|кружок) .+"))return null;
        Matcher app=APP.matcher(command);
        if(!app.find())return null;
        String network=app.group(1);
        boolean telegram=network.startsWith("теле")||network.equals("telegram");
        String rest=(command.substring(0,app.start())+" "+command.substring(app.end())).trim();
        boolean video=rest.matches(".*\\b(кружок|видео|видеосообщение)\\b.*");
        boolean audio=rest.matches(".*\\b(голосовое|аудиосообщение)\\b.*");
        String name=rest.replaceFirst("^(отправь|пошли|напиши|запиши|передай)\\b","")
            .replaceAll("\\b(сообщение|текстовое|голосовое|аудиосообщение|видео|кружок|видеосообщение|пользователю|контакту)\\b"," ")
            .trim().replaceAll(" +"," ").replaceFirst("^для ","");
        return new MessageRoute(telegram,name,video,audio);
    }
}
