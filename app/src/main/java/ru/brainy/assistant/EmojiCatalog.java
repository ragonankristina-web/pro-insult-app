package ru.brainy.assistant;

import java.io.*;
import java.util.*;

final class EmojiCatalog {
    static final String BRAINY="Брэйни", RECENT="Недавние";
    static final String[] FACES={"🙂","😀","😉","😍","😘","😂","😇","😎","😮","😢","😴","😡"};
    static final class Item {
        final String text,label;
        final int offset,size;
        final boolean tone;
        Item(String[] fields){
            text=fields[1];label=fields[2];
            offset=Integer.parseInt(fields[3]);size=Integer.parseInt(fields[4]);
            tone=text.codePoints().anyMatch(c->c>=0x1f3fb&&c<=0x1f3ff);
        }
    }
    final LinkedHashMap<String,List<Item>> groups=new LinkedHashMap<>();
    final byte[] images;
    EmojiCatalog(InputStream index,InputStream data)throws IOException{
        groups.put(BRAINY,new ArrayList<>());
        groups.put(RECENT,new ArrayList<>());
        Map<String,Item> byText=new HashMap<>();
        int length=0;
        BufferedReader reader=new BufferedReader(new InputStreamReader(index,"UTF-8"));
        String line;
        while((line=reader.readLine())!=null){
            String[] fields=line.split("\t");
            Item item=new Item(fields);
            groups.computeIfAbsent(fields[0],k->new ArrayList<>()).add(item);
            byText.put(item.text,item);
            length=item.offset+item.size;
        }
        for(String face:FACES)groups.get(BRAINY).add(Objects.requireNonNull(byText.get(face)));
        images=new byte[length];
        new DataInputStream(data).readFully(images);
    }
    void remember(Item item){
        List<Item> recent=groups.get(RECENT);
        recent.remove(item);recent.add(0,item);
        if(recent.size()>24)recent.remove(24);
    }

    // Work in code points. A family, a keycap and a flag each take one backspace.
    static int deleteCount(CharSequence before){
        if(before==null||before.length()==0)return 1;
        int end=before.length(),pos=end,last=Character.codePointBefore(before,pos);
        if(regional(last)){
            int run=0;
            while(pos>0&&regional(Character.codePointBefore(before,pos))){pos-=2;run++;}
            return run%2==0?2:1;
        }
        do{
            int cp;
            do{
                cp=Character.codePointBefore(before,pos);
                pos-=Character.charCount(cp);
                if(pos>0&&cp>=0x1f3fb&&cp<=0x1f3ff&&!pictograph(Character.codePointBefore(before,pos)))break;
            }while(pos>0&&(cp==0xfe0f||cp==0xfe0e||cp==0x20e3||
                (cp>=0x1f3fb&&cp<=0x1f3ff)||(cp>=0xe0020&&cp<=0xe007f)));
            if(pos<2||before.charAt(pos-1)!='\u200d'||!pictograph(cp)||
                !pictograph(Character.codePointBefore(before,pos-1)))break;
            pos--;
        }while(pos>0);
        return Character.codePointCount(before,pos,end);
    }
    private static boolean regional(int cp){return cp>=0x1f1e6&&cp<=0x1f1ff;}
    private static boolean pictograph(int cp){
        return cp>=0x1f000&&cp<=0x1faff||cp>=0x2190&&cp<=0x2bff||cp==0xfe0f;
    }
}
