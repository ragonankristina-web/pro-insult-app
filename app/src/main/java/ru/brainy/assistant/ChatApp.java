package ru.brainy.assistant;

enum ChatApp {
    MAX("MAX","ru.oneme.app"),
    VK("ВКонтакте","com.vk.im","com.vkontakte.android"),
    TELEGRAM("Telegram","org.telegram.messenger","org.telegram.messenger.web");

    final String label;
    final String[] packages;
    ChatApp(String label,String... packages){this.label=label;this.packages=packages;}
    static ChatApp installedClient(String packageName){
        for(ChatApp app:values())for(String id:app.packages)if(id.equals(packageName))return app;
        return null;
    }
    static ChatApp spoken(String words){
        if(words.matches("макс[еи]?|мэкс|max"))return MAX;
        if(words.matches("телеграм мессенджер|телеграмм?(?:е|у)?|телегу|telegram"))return TELEGRAM;
        if(words.matches("вк|в к|вконтакте|в контакте|вэ ка|вэка|vk"))return VK;
        return null;
    }
}
