package ru.brainy.assistant;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MessageRoute {
    private static final Pattern APP=Pattern.compile(
        "(?:^| )(в |через )?(телеграм мессенджер|телеграмм?(?:е|у)?|telegram|вк|в к|вконтакте|в контакте|вэ ка|вэка|vk|макс[еи]?|мэкс|max)(?= |$)");
    final ChatApp app;
    final String name;
    final boolean video;
    final boolean audio;

    MessageRoute(ChatApp app,String name,boolean video,boolean audio){
        this.app=app;
        this.name=name;
        this.video=video;
        this.audio=audio;
    }
    String service(){return app.label;}
    String title(){return name.isEmpty()?service():service()+" · "+name;}

    static MessageRoute parse(String text){
        // Only normalize these variants within a request that still requires review.
        String command=Speech.command(text)
            .replaceFirst("^в районе (?=напиши |отправь |запиши )","")
            .replaceFirst("^напишешь ","напиши ")
            .replaceFirst("^(отправь|запиши|пошли) голосовой ","$1 голосовое ");
        if(!command.matches("^(отправь|пошли|напиши|запиши|передай|сообщение|голосовое|кружок) .+"))return null;
        Matcher app=APP.matcher(command);
        ChatApp target;
        do {
            if(!app.find())return null;
            target=ChatApp.spoken(app.group(2));
            // «Макс» can also be the recipient. Require «в Макс» or «через Макс».
        } while(target==null || target==ChatApp.MAX && app.group(1)==null);
        String rest=(command.substring(0,app.start())+" "+command.substring(app.end())).trim();
        boolean video=rest.matches(".*\\b(кружок|видео|видеосообщение)\\b.*");
        boolean audio=rest.matches(".*\\b(голосовое|аудиосообщение)\\b.*");
        String name=rest.replaceFirst("^(отправь|пошли|напиши|запиши|передай)\\b","")
            .replaceAll("\\b(сообщение|текстовое|голосовое|аудиосообщение|видео|кружок|видеосообщение|пользователю|контакту)\\b"," ")
            .trim().replaceAll(" +"," ").replaceFirst("^для ","");
        if(uncertain(name))return null;
        return new MessageRoute(target,name,video,audio);
    }
    static boolean uncertain(String phrase){
        return phrase.matches(".*\\b(не|нет|отмена|отмени|стоп)\\b.*")||phrase.endsWith(" вы к");
    }
}
