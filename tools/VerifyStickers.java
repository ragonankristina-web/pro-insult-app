package ru.brainy.assistant;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

public class VerifyStickers {
    static int checks;
    static void expect(String text,String expected){
        Stickers.Face face=Stickers.suggest(text);
        String actual=face==null?null:face.id;
        if(!Objects.equals(expected,actual))throw new AssertionError(text+" expected "+expected+" got "+actual);
        checks++;
    }
    public static void main(String[] args)throws Exception{
        String[] cases={"Мне так грустно…","Я злюсь!","Как интересно","Я в восторге!",
            "Стесняюсь","Я не понимаю","Привет, мам","Спасибо за помощь","Я люблю тебя",
            "Вот это да!","Я перезвоню","Целую!","Вперёд!","Я устала сегодня","Горжусь тобой",
            "Меня тошнит","Всё хорошо","Пришла зарплата","У меня нет денег","Я уже в дороге",
            "И тебе тоже","Это для тебя","Я в шоке","Ахахаха","Спокойной ночи",
            "Крепко обнимаю","Поздравляю!","Волнуюсь","Извини, пожалуйста","Подождите минутку"};
        Set<String> names=new HashSet<>();
        if(cases.length!=Stickers.ALL.length)throw new AssertionError();
        try(ZipFile apk=new ZipFile(args[0])){
            for(int i=0;i<cases.length;i++){
                var face=Stickers.ALL[i];
                expect(cases[i],face.id);
                if(!names.add(face.id))throw new AssertionError("Duplicate");
                try(var in=apk.getInputStream(apk.getEntry("assets/"+face.asset()))){
                    var image=ImageIO.read(in);
                    if(image.getWidth()!=512||image.getHeight()!=512||!image.getColorModel().hasAlpha())throw new AssertionError(face.id);
                    for(int x=0;x<512;x++)if(((image.getRGB(x,0)|image.getRGB(x,511)|image.getRGB(0,x)|image.getRGB(511,x))>>>24)!=0)
                        throw new AssertionError("Clipping: "+face.id);
                }
            }
        }
        for(String s:new String[]{"","я не злюсь","мне не грустно","не очень интересно","не люблю",
                "не хочу спать","мне уже не так смешно","я ни на кого не злюсь","мне не надо кофе",
                "На столе лежит тетрадь","срочно помогите!","Спасибо. Встреча завтра.","Сходи туда","беда","всемирный"})expect(s,null);
        expect("Грустно. Теперь рад!","happy");
        expect("Грущу","sad");
        expect("Соскучилась","sad");
        expect("Я не сержусь",null);
        expect("Урок классики",null);
        expect("Купи еду",null);
        expect("Хочу радугу",null);
        expect("Я злюсь, но уже очень устал","tired");
        expect("Мне не грустно, мне интересно!","curious");
        expect("А я не понял","confused");
        expect("Доброе утро!","hi");
        expect("Привет!\nСпасибо!","thanks");
        expect("Всё получилось!","proud");
        expect("Мне нужно время","wait");
        expect("Когда-то я грустил. "+"длинное сообщение ".repeat(30)+"Спокойной ночи.","sleep");
        System.out.println("PASS: "+checks+" Russian inputs, "+names.size()+" transparent sticker assets with clear edges");
    }
}
