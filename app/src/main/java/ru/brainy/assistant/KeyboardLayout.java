package ru.brainy.assistant;

final class KeyboardLayout {
    static final String STORE="typing", HAND="hand", FAST="fast";
    static final int BOTH=0, LEFT=1, RIGHT=2;
    static final String[] HANDS={"Обе руки","Левая рука","Правая рука"};
    static final String[] PHRASES={"Да","Нет","Спасибо!","Мне нужно время","Повторите, пожалуйста","Я перезвоню"};
    static final String[][] FULL={
        {"йцукенгшщзхъ","фывапролджэ","ячсмитьбюё"},
        {"qwertyuiop","asdfghjkl","zxcvbnm"},
        {"1234567890","-/:;()₽@&\"","!?+*=#_%'"}
    };
    static final String[][][] LARGE={
        {{"абвгде","ёжзийк","лмнопр"},{"стуфхц","чшщъыь","эюя?!"}},
        {{"abcdef","ghijkl","mn"},{"opqrst","uvwxyz","?!"}},
        {{"12345","67890","-+/@₽"},{"!?:;()","&\"*=#_","%'[]$"}}
    };
    static final String[][] PAGES={{"А–Р","С–Я"},{"A–N","O–Z"},{"0–9","!?#"}};
    static int inset(int width,int hand){
        if(hand==BOTH)return 0;
        int target=Math.max(300,Math.min(344,Math.round(width*0.86f)));
        return Math.max(0,width-target);
    }
    static int hand(int value){return value>=0&&value<HANDS.length?value:BOTH;}
    static String[] keys(int hand,int mode,int page){
        return hand==BOTH?FULL[mode]:LARGE[mode][page];
    }
}
