package ru.brainy.assistant;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

// Run with assertions enabled and a built APK as the first argument.
class VerifyKeyboard {
    public static void main(String[] args)throws Exception{
        EmojiCatalog catalog;
        try(ZipFile apk=new ZipFile(args[0]);
            InputStream index=apk.getInputStream(apk.getEntry("assets/emoji.tsv"));
            InputStream images=apk.getInputStream(apk.getEntry("assets/emoji.bin"))){
            catalog=new EmojiCatalog(index,images);
            assert apk.getEntry("assets/LICENSE-Twemoji.txt")!=null;
            assert apk.getEntry("assets/LICENSE-Unicode.txt")!=null;
        }
        assert catalog.groups.size()==16;
        assert catalog.groups.get(EmojiCatalog.BRAINY).size()==12;
        ImageIO.setUseCache(false);
        Set<String> seen=new HashSet<>();
        List<EmojiCatalog.Item> all=new ArrayList<>();
        for(Map.Entry<String,List<EmojiCatalog.Item>> group:catalog.groups.entrySet()){
            if(group.getKey().equals(EmojiCatalog.BRAINY))continue;
            for(EmojiCatalog.Item item:group.getValue()){
                all.add(item);
                assert seen.add(item.text);
                assert !item.label.trim().isEmpty();
                assert EmojiCatalog.deleteCount("Тест🙂"+item.text)==item.text.codePointCount(0,item.text.length()):item.label;
                var icon=ImageIO.read(new ByteArrayInputStream(catalog.images,item.offset,item.size));
                assert icon.getWidth()==72&&icon.getHeight()==72;
            }
        }
        assert all.size()==3944;
        for(var item:all)catalog.remember(item);
        catalog.remember(all.get(3940));
        assert catalog.groups.get(EmojiCatalog.RECENT).get(0)==all.get(3940);
        assert catalog.groups.get(EmojiCatalog.RECENT).size()==24;
        assert EmojiCatalog.deleteCount("абв")==1;
        assert EmojiCatalog.deleteCount("текст🏽")==1;
        assert EmojiCatalog.deleteCount("🏳️‍🌈а")==1;
        assert EmojiCatalog.deleteCount("🇦🇲🇷🇺")==2;
        assert EmojiCatalog.deleteCount("🇦🇲🇷")==1;
        assert EmojiCatalog.deleteCount("👨‍👧‍👦👋🏽")==2;
        for(int max:new int[]{0,220,430,1850}){
            for(int x=-100;x<max+100;x++){
                float f=BubblePosition.save(x,max);
                assert f>=0&&f<=1;
                assert BubblePosition.restore(f,max)==Math.min(max,Math.max(0,x));
                assert BubblePosition.restore(f,301)<=301;
            }
        }
        assert !BubblePosition.drag(4,4,8)&&BubblePosition.drag(7,7,8);
        System.out.println("PASS: 3944 unique emoji, labels, PNG decoding and deletion, 12 face shortcuts, recents and bubble geometry");
    }
}
