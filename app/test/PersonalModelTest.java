package ru.brainy.assistant;

import java.util.Arrays;
import java.io.IOException;
import org.json.*;

/** Run with -ea and a JVM implementation of org.json. No microphone or private data. */
final class PersonalModelTest {
    static short[] wave(int hz,int length){
        short[] x=new short[length];
        for(int i=0;i<length;i++){
            double t=2*Math.PI*i/16000;
            x[i]=(short)(6000*Math.sin(t*hz)+2700*Math.cos(t*hz*2.7)+900*Math.sin(5.2*t*hz));
        }
        return x;
    }
    static byte[] example(int hz){
        return new Acoustics().extract(wave(hz,8000),0,8000);
    }
    static void corrupt(byte[] bytes){
        try{PersonalModel.decode(bytes);throw new AssertionError();}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        if(!PersonalModelTest.class.desiredAssertionStatus())throw new AssertionError("Use -ea");
        Acoustics a=new Acoustics();
        assert a.extract(new short[8000],0,8000)==null;
        short[] clipped=new short[8000];Arrays.fill(clipped,(short)32767);
        assert a.extract(clipped,0,8000)==null;
        assert a.extract(wave(300,8000),0,1000)==null;
        byte[] one=example(200),two=one.clone(),test=one.clone(),other=example(1270);
        two[4]++;test[5]--;
        assert Acoustics.distance(one,one)==0;
        assert Acoustics.distance(one,other)>0.17;
        assert Acoustics.distance(null,one)==Double.POSITIVE_INFINITY;
        int cue=PersonalModel.cue("пожалуйста",false);
        PersonalModel model=new PersonalModel();
        assert model.predict("купить",test,cue)==null;
        assert model.learn("купить","Купи!",one,cue);
        assert !model.learn("купить","купи",one,cue);
        assert model.predict("купить",test,cue).word.equals("купи");
        assert !model.predict("купить",test,cue).strong;
        assert model.learn("купить","купи",two,cue);
        assert model.predict("купить",test,cue).strong;
        assert model.predict("купить",other,cue)==null;
        assert model.predict("купить",test,PersonalModel.cue("надо",false))==null;
        assert model.predict("купить",test,PersonalModel.cue("не",false))==null;
        assert model.predict("купил",test,cue)==null;
        for(String invalid:new String[]{"не","нет","пять","1234","без","два слова","1.5","сто","стоп"}){
            assert !model.learn(invalid,"купи",one,cue);
            assert !model.learn("купить",invalid,one,cue);
        }
        assert PersonalModel.eligible("пожалуйста");
        byte[] saved=model.encode();
        javax.crypto.SecretKey key=javax.crypto.KeyGenerator.getInstance("AES").generateKey();
        String sealed=ProfileStorage.seal(saved,key);
        assert Arrays.equals(saved,ProfileStorage.open(sealed,key));
        model=PersonalModel.decode(saved);
        assert model.predict("купить",test,cue).strong;
        corrupt(Arrays.copyOf(saved,saved.length-1));corrupt(new byte[8]);
        Utterance.Timings t=new Utterance.Timings();
        t.append(new JSONObject("{text:'пожалуйста',result:[{word:'пожалуйста',start:0,end:0.5}]}"));
        t.append(new JSONObject("{text:'купить хлеб',result:[{word:'купить',start:0.5,end:1},{word:'хлеб',start:1,end:1.5}]}"));
        short[] pcm=wave(200,24000);
        String raw="пожалуйста купить хлеб";
        Utterance u=t.analyse(pcm,pcm.length,model);
        assert u.prepare(raw,false).equals(raw)&&u.firstMatch()==1;
        assert u.words[1].canLearn("купить");
        assert u.words[1].canLearn("купи");
        assert !u.words[1].canLearn("купи два");
        assert u.aligned(Utterance.split("Пожалуйста, купи хлеб!"))[1];
        assert !u.aligned(Utterance.split("купи хлеб"))[1];
        assert !u.aligned(Utterance.split("купить хлеб утром"))[1];
        u=t.analyse(pcm,pcm.length,model);
        assert u.prepare(raw,true).equals("пожалуйста купи хлеб");
        u=t.analyse(pcm,pcm.length,model);
        assert u.prepare("пожалуйста принеси хлеб",true).equals("пожалуйста принеси хлеб");
        assert u.at(1)==null;
        assert !t.analyse(pcm,500,model).usable();
        assert model.learn("купить","купить",test,cue);
        assert model.predict("купить",test,cue)==null;
        assert model.predict("купить",one,cue)==null;
        Dictation d=new Dictation(raw);
        d.select(1);d.replace("принеси мне");assert d.original()==-1;
        d.select(3);assert d.original()==2;
        d.undo();assert d.original()==1;d.replace("");assert d.original()==2;
        d.undo();d.replace("купи");assert d.original()==1;
        PersonalModel cap=new PersonalModel();
        for(int i=0;i<7;i++){
            byte[] f=one.clone();f[10]=(byte)i;
            assert cap.learn("дома","домой",f,0);
        }
        assert cap.examples.size()==PersonalModel.PER_PAIR;
        for(int i=0;i<180;i++){
            String sample="тест"+(char)('а'+i/30)+(char)('а'+i%30);
            assert cap.learn(sample,"пример",one,0);
        }
        assert cap.examples.size()==PersonalModel.LIMIT;
        assert PersonalModel.decode(cap.encode()).examples.size()==PersonalModel.LIMIT;
        System.out.println("PASS: acoustics, timestamps, context, correction, counterexamples, preview, alignment, limits, reload");
    }
}
