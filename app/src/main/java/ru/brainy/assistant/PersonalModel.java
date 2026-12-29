package ru.brainy.assistant;

import java.io.*;
import java.util.*;

/** Encrypted examples, acoustic distance guard and optional GigaAM adapter. */
final class PersonalModel {
    static final int LIMIT=160, PER_PAIR=5;
    private static final int LEGACY=0x42525031,FORMAT=0x42525032;
    static final class Example {
        final String heard,wanted;
        final byte[] features;
        final byte[] posterior;
        final int context;
        Example(String heard,String wanted,byte[] features,int context){
            this(heard,wanted,features,context,null);
        }
        Example(String heard,String wanted,byte[] features,int context,byte[] posterior){
            this.posterior=posterior;
            this.context=context;
            this.heard=heard;this.wanted=wanted;this.features=features;
        }
        String label(){return heard.equals(wanted)?"Оставить «"+heard+"»":heard+" → "+wanted;}
    }
    static final class Match {
        final String word;
        final boolean strong,phonetic;
        Match(String word,boolean strong){this(word,strong,false);}
        Match(String word,boolean strong,boolean phonetic){
            this.word=word;this.strong=strong;this.phonetic=phonetic;
        }
    }
    final List<Example> examples=new ArrayList<>();

    static String token(String text){
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("^[«(]+|[»).,!?…:;]+$","");
    }
    static boolean eligible(String word){
        return word.matches("[а-яё]{3,30}")&&!word.matches(
            "нет|никогда|нельзя|без|нужен|нужна|нужно|отмена|стоп|давай|никто|ничего|никак|нигде|никому|"+
            "ноль|нуль|один|одна|одно|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять|"+
            ".*надцать|.*дцать|сорок|.*десят|сто|двести|триста|четыреста|пятьсот|шестьсот|семьсот|восемьсот|девятьсот|тысяч.*|миллион.*");
    }
    // Keep only a broad grammatical cue and the end-of-phrase flag, never adjacent words.
    static int cue(String previous,boolean last){
        int group=previous.isEmpty()?1:previous.matches("в|во|на|при|из|от|по|для|с|со|у|без|до|за|про")?2:
            previous.matches("надо|нужно|хочу|можно|буду|могу|могут|должен|должна|нельзя|хотел|хотела")?3:
            previous.matches("пожалуйста|прошу")?4:previous.matches("не|нет|ни")?5:0;
        return group+(last?8:0);
    }
    boolean learn(String heard,String wanted,byte[] f,int context){
        return learn(heard,wanted,f,context,null);
    }
    boolean learn(String heard,String wanted,byte[] f,int context,byte[] posterior){
        if(posterior!=null&&posterior.length!=PersonalHead.CTC)return false;
        heard=token(heard);wanted=token(wanted);
        if(!eligible(heard)||!eligible(wanted)||!Acoustics.valid(f)||context<0||context>13||(context&7)>5)return false;
        int n=0;
        for(int i=examples.size()-1;i>=0;i--){
            Example e=examples.get(i);
            if(!e.heard.equals(heard))continue;
            if(Arrays.equals(e.features,f)){
                if(e.wanted.equals(wanted))return false;
                examples.remove(i);
            }else if(e.wanted.equals(wanted)&&++n>=PER_PAIR)examples.remove(i);
        }
        if(examples.size()>=LIMIT)examples.remove(0);
        examples.add(new Example(heard,wanted,f.clone(),context,posterior==null?null:posterior.clone()));
        return true;
    }

    Match predict(String heard,byte[] f,int context){
        return predict(heard,f,context,null);
    }
    Match predict(String heard,byte[] f,int context,byte[] posterior){
        if(!Acoustics.valid(f))return null;
        String best=null;
        double first=Double.POSITIVE_INFINITY,second=first,rival=first;
        Map<String,double[]> scores=new HashMap<>();
        int age=0;
        for(int i=examples.size()-1;i>=0;i--){
            Example e=examples.get(i);
            if(!e.heard.equals(heard))continue;
            // A modal ("надо купить") and a polite request ("пожалуйста, купи")
            // can sound almost identical. Do not transfer a correction across cue groups.
            if((e.context&7)!=(context&7))continue;
            // Age only against newer confirmations of this word in this context.
            if(age>=5)break;
            double d=Acoustics.distance(f,e.features);
            d+=0.018*age++;
            if(e.context!=context)d+=0.12;
            double[] pair=scores.computeIfAbsent(e.wanted,k->new double[]{Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY});
            if(d<pair[0]){pair[1]=pair[0];pair[0]=d;}
            else if(d<pair[1])pair[1]=d;
        }
        for(Map.Entry<String,double[]> item:scores.entrySet()){
            double[] pair=item.getValue();
            if(pair[0]<first){
                rival=first;first=pair[0];second=pair[1];best=item.getKey();
            }else rival=Math.min(rival,pair[0]);
        }
        // Conservative working thresholds, not calibrated clinical confidence.
        if(best==null||best.equals(heard)||first>0.17)return null;
        if(posterior!=null){
            String predicted=PersonalHead.predict(examples,heard,context,f,posterior);
            if(predicted!=null&&(!best.equals(predicted)||rival-first<0.03)){
                // Allow a learned alternative only with matching, close recordings.
                double[] pair=scores.get(predicted);
                if(predicted.equals(heard)||pair==null||pair[1]>0.15||pair[0]>first+0.07)return null;
                return new Match(predicted,false);
            }
        }
        if(rival-first<0.03)return null;
        return new Match(best,(context&7)!=5&&first<=0.09&&second<0.12&&rival-second>=0.05);
    }

    byte[] encode(){
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(FORMAT);out.writeInt(examples.size());
            for(Example e:examples){
                out.writeUTF(e.heard);out.writeUTF(e.wanted);out.writeByte(e.context);
                out.writeShort(e.features.length);out.write(e.features);
                out.writeBoolean(e.posterior!=null);
                if(e.posterior!=null)out.write(e.posterior);
            }
        }catch(IOException impossible){throw new AssertionError(impossible);}
        return bytes.toByteArray();
    }
    static PersonalModel decode(byte[] bytes)throws IOException{
        PersonalModel model=new PersonalModel();
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))){
            int format=in.readInt();
            if(format!=FORMAT&&format!=LEGACY)throw new IOException();
            int count=in.readInt();
            if(count<0||count>LIMIT)throw new IOException();
            for(int i=0;i<count;i++){
                String word=in.readUTF(),target=in.readUTF();
                int context=in.readUnsignedByte(),n=in.readUnsignedShort();
                if(n>Acoustics.DIM*Acoustics.MAX_FRAMES)throw new IOException();
                byte[] f=new byte[n];in.readFully(f);
                byte[] posterior=null;
                if(format==FORMAT&&in.readBoolean()){
                    posterior=new byte[PersonalHead.CTC];in.readFully(posterior);
                }
                if(!model.learn(word,target,f,context,posterior))throw new IOException();
            }
            if(in.read()!=-1)throw new IOException();
        }
        return model;
    }
}
