package ru.brainy.assistant;

import static ru.brainy.assistant.KeyboardLayout.*;

final class TypingTest {
    static int routes;
    static void route(String command,ChatApp app,String name,boolean audio,boolean video){
        MessageRoute r=MessageRoute.parse(command);
        assert r!=null && r.app==app && r.name.equals(name) && r.audio==audio && r.video==video:
            command+" -> "+(r==null?"null":r.title());
        routes++;
    }
    public static void main(String[] args){
        if(!TypingTest.class.desiredAssertionStatus())throw new AssertionError("Use -ea");
        route("Брэйни, напиши маме в Макс",ChatApp.MAX,"маме",false,false);
        route("Отправь голосовое Анне Петровне в МАКСе",ChatApp.MAX,"анне петровне",true,false);
        route("Запиши кружок через MAX для мамы",ChatApp.MAX,"мамы",false,true);
        route("Отправь сообщение в Макс",ChatApp.MAX,"",false,false);
        route("Напиши Максу в Телеграм",ChatApp.TELEGRAM,"максу",false,false);
        route("Напиши Макс в ВК",ChatApp.VK,"макс",false,false);
        route("Напиши маме в контакте",ChatApp.VK,"маме",false,false);
        route("Брэйни, отправь голосовое в ВК Анне",ChatApp.VK,"анне",true,false);
        route("Брэйни, запиши видео маме в Телеграме",ChatApp.TELEGRAM,"маме",false,true);
        route("Напиши сообщение в Telegram пользователю Пете",ChatApp.TELEGRAM,"пете",false,false);
        route("Отправь сообщение Анне через ВКонтакте",ChatApp.VK,"анне",false,false);
        route("запиши кружок маме в макси",ChatApp.MAX,"маме",false,true);
        route("в районе отправь голосовой маме в телеграмм",ChatApp.TELEGRAM,"маме",true,false);
        route("в районе напиши маме в макс",ChatApp.MAX,"маме",false,false);
        route("напишешь маме вконтакте",ChatApp.VK,"маме",false,false);
        assert MessageRoute.uncertain("не открой макс");
        assert MessageRoute.uncertain("отправь сообщение не вы к");
        assert !MessageRoute.uncertain("напиши маме в макс");
        assert MessageRoute.parse("напиши не маме в макс")==null;
        assert MessageRoute.parse("Напиши Макс")==null;
        assert MessageRoute.parse("Открой Макс")==null;
        assert ChatApp.spoken("макс")==ChatApp.MAX;
        assert ChatApp.spoken("в контакте")==ChatApp.VK;
        assert ChatApp.spoken("телеграмм")==ChatApp.TELEGRAM;
        for(ChatApp app:ChatApp.values())for(String id:app.packages)assert ChatApp.installedClient(id)==app;
        assert ChatApp.installedClient("ru.oneme.app.test")==null;
        System.out.println("PASS "+routes+" message commands, app launch aliases and package routing");
        String[] alphabet={"абвгдеёжзийклмнопрстуфхцчшщъыьэюя","abcdefghijklmnopqrstuvwxyz","0123456789-/:;()₽@&\"!?+*=#_%'"};
        for(int hand:new int[]{LEFT,RIGHT,BOTH}){
            for(int width:new int[]{280,320,360,393,480,780,1080}){
                int occupied=width-inset(width,hand);
                assert hand==BOTH?occupied==width:occupied>=Math.min(width,300)&&occupied<=344;
            }
            for(int mode=0;mode<3;mode++){
                String all="";
                for(int page=0;page<(hand==BOTH?1:2);page++){
                    for(String row:keys(hand,mode,page)){
                        if(hand!=BOTH)assert row.length()<=6;
                        all+=row;
                    }
                }
                for(char ch:alphabet[mode].toCharArray())
                    assert all.indexOf(ch)>=0&&all.indexOf(ch)==all.lastIndexOf(ch):"missing or repeated "+ch;
            }
        }
        System.out.println("PASS keyboard layouts: 3 hands, 7 widths, Cyrillic, Latin, symbols");
        Dictation d=new Dictation("  Мама,   я приеду сегодня вечером ");
        d.select(2);
        assert d.current().equals("приеду")&&d.offset()==8;
        d.replace("не приеду");
        assert d.text().equals("Мама, я не приеду сегодня вечером");
        assert d.canUndo();
        d.undo();
        assert d.current().equals("приеду")&&d.size()==5&&!d.canUndo();
        d.select(4);d.replace("");
        assert d.current().equals("сегодня")&&d.text().equals("Мама, я приеду сегодня");
        d.undo();d.select(-1);d.select(99);
        assert d.current().equals("вечером");
        Dictation single=new Dictation("да");single.replace("");
        assert single.text().equals("да");
        assert Dictation.spaced("привет","я","!").equals(" привет");
        assert Dictation.spaced("Привет","«","м").equals("Привет ");
        assert Dictation.spaced("да",null,null).equals("да");
        System.out.println("PASS review, voice replacement, undo, positions, spacing");
    }
}
