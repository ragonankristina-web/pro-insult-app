package ru.brainy.assistant;

import java.util.*;
import org.json.*;

final class AdaptationTest {
    static JSONObject alternative(String word,double start)throws Exception{
        return new JSONObject().put("text",word).put("result",new JSONArray().put(new JSONObject()
            .put("word",word).put("start",start).put("end",0.5)));
    }
    static short[] wave(int hz,int pulse){
        short[] pcm=new short[16000*4];
        for(int i=0;i<pcm.length;i++){
            double a=0.55+0.45*Math.sin(2*Math.PI*pulse*i/16000);
            pcm[i]=(short)(a*9000*Math.sin(2*Math.PI*hz*i/16000));
        }
        return pcm;
    }
    static Utterance decode(PersonalModel model,double start)throws Exception{
        Utterance.Timings timings=new Utterance.Timings();
        JSONArray options=new JSONArray().put(alternative("том",0)).put(alternative("дом",start));
        assert timings.append(new JSONObject().put("alternatives",options)).equals("том");
        return timings.analyse(wave(170,4),64000,model);
    }
    public static void main(String[] args)throws Exception{
        if(!AdaptationTest.class.desiredAssertionStatus())throw new AssertionError("Use -ea");
        assert "т → д".equals(SoundPatterns.contrast("том","дом"));
        assert "л’ → р’".equals(SoundPatterns.contrast("лес","рес"));
        assert SoundPatterns.contrast("код","кот")==null;
        assert SoundPatterns.contrast("том","дым")==null;
        assert SoundPatterns.contrast("дома","дому")==null;
        assert SoundPatterns.contrast("брак","враг")==null;
        PersonalModel m=new PersonalModel();
        byte[] f=new Acoustics().extract(wave(180,4),0,8000);
        assert m.learn("точка","дочка",f,9);
        assert decode(m,0).firstMatch()<0;
        assert m.learn("там","дам",f,9);
        assert decode(m,0.3).firstMatch()<0;
        Utterance u=decode(m,0);
        assert u.at(0).match.phonetic&&u.at(0).match.word.equals("дом");
        assert u.prepare("том",true).equals("том");
        assert m.learn("том","том",u.at(0).features,9);
        assert decode(m,0).firstMatch()<0;
        assert m.learn("там","там",f,9);
        assert new SoundPatterns(m.examples).active().isEmpty();
        PersonalModel recent=new PersonalModel();
        for(int i=0;i<7;i++){
            byte[] v=f.clone();v[0]=(byte)(i+1);
            assert recent.learn("папа",i<2?"мама":"лапа",v,1);
        }
        assert PersonalModel.decode(recent.encode()).predict("папа",f,1).word.equals("лапа");
        assert VoiceSample.measure(new short[64000],64000)==null;
        assert VoiceSample.measure(wave(190,4),1600)==null;
        VoiceSample voice=VoiceSample.measure(wave(190,4),64000);
        VoiceSample base=VoiceSample.measure(wave(160,3),64000);
        assert voice!=null&&base!=null;
        assert Math.abs(voice.pitch-190)<=4;
        assert voice.pitchRelativeTo(160)>=116&&voice.pitchRelativeTo(160)<=122;
        assert voice.speedRelativeTo(base,95)>100;
        assert voice.speedRelativeTo(null,95)==95;
        assert voice.pitchRelativeTo(90)==135&&voice.pitchRelativeTo(320)==70;
        System.out.println("PASS: sound contrasts, aligned alternatives, feedback, recent examples and pitch/rhythm");
    }
}
