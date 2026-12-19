package ru.brainy.assistant;

import android.content.*;
import android.speech.tts.*;
import android.os.Bundle;
import java.io.*;
import java.util.*;

final class Voice {
    private final MainActivity owner;
    private final SharedPreferences prefs;
    private final List<android.speech.tts.Voice> available=new ArrayList<>();
    private TextToSpeech tts;
    private String pending;
    private File wav;
    private File video;
    private boolean closed;
    private int calibrationHz;
    private VoiceSample reference;
    Voice(MainActivity owner){
        this.owner=owner;prefs=owner.getSharedPreferences("voice",0);
        tts=new TextToSpeech(owner,status->owner.runOnUiThread(()->{
            if(closed||status!=TextToSpeech.SUCCESS||tts==null)return;
            Set<android.speech.tts.Voice> voices=tts.getVoices();
            if(voices!=null)for(android.speech.tts.Voice v:voices){
                if("ru".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()
                    &&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))available.add(v);
            }
            available.sort(Comparator.comparing(android.speech.tts.Voice::getName));
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String id){}
                public void onDone(String id){owner.runOnUiThread(()->complete(id,true));}
                public void onError(String id){owner.runOnUiThread(()->complete(id,false));}
            });
        }));
    }
    int selected(){
        String name=prefs.getString("name","");
        for(int i=0;i<available.size();i++)if(available.get(i).getName().equals(name))return i;
        return 0;
    }
    void select(int i){if(i>=0&&i<available.size())prefs.edit().putString("name",available.get(i).getName()).apply();}
    String[] names(){
        String[] result=new String[available.size()];
        for(int i=0;i<result.length;i++)result[i]="Голос "+(i+1);
        return result;
    }
    int pitch(){return prefs.getInt("pitch",100);}
    int tempo(){return prefs.getInt("tempo",95);}
    void tune(int pitch,int speed){prefs.edit().putInt("pitch",pitch).putInt("tempo",speed).apply();}
    void stop(){tts.stop();pending=null;calibrationHz=0;reference=null;if(wav!=null)wav.delete();wav=null;}
    void matchPitch(int hz){calibrate(hz,null);}
    void matchRecording(VoiceSample sample){calibrate(sample.pitch,sample);}
    private void calibrate(int hz,VoiceSample sample){
        if(available.isEmpty()){owner.missingVoice();return;}
        stop();
        calibrationHz=hz;reference=sample;
        pending=UUID.randomUUID().toString();
        wav=new File(owner.getCacheDir(),pending+".wav");
        owner.progress(true,"Сравниваю высоту голоса с образцом…");
        tts.setVoice(available.get(selected()));tts.setPitch(1f);tts.setSpeechRate(1f);
        if(tts.synthesizeToFile("Доброе утро. Я хочу выпить стакан воды. Сейчас я дома и могу поговорить.",new Bundle(),wav,pending)==TextToSpeech.ERROR)
            complete(pending,false);
        else owner.timeout(pending);
    }
    void close(){closed=true;stop();tts.shutdown();}
    void speak(String text,boolean export,File clip){
        if(text.trim().isEmpty()){owner.notice("Сначала напишите или продиктуйте сообщение");return;}
        if(available.isEmpty()){
            owner.missingVoice();return;
        }
        stop();
        if(tts.setVoice(available.get(selected()))==TextToSpeech.ERROR){owner.missingVoice();return;}
        tts.setPitch(pitch()/100f);tts.setSpeechRate(tempo()/100f);
        if(!export){
            if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"play")==TextToSpeech.ERROR)owner.missingVoice();
            return;
        }
        pending=UUID.randomUUID().toString();
        video=clip;
        wav=new File(owner.getCacheDir(),pending+".wav");
        owner.progress(true,"Готовлю сообщение…");
        if(tts.synthesizeToFile(text,new Bundle(),wav,pending)==TextToSpeech.ERROR)complete(pending,false);
        else owner.timeout(pending);
    }
    void timeout(String id){if(id.equals(pending)){tts.stop();complete(id,false);}}
    private void complete(String id,boolean ok){
        if(closed||!id.equals(pending))return;
        pending=null;
        File input=wav,clip=video;
        wav=null;
        int target=calibrationHz;calibrationHz=0;
        VoiceSample sample=reference;reference=null;
        if(!ok){input.delete();owner.progress(false,"Голос недоступен. Выберите другой голос.");return;}
        if(target>0){
            new Thread(()->{
                try{
                    short[] sound=new MessageMedia.Wave(input).mono16();
                    int base=Speech.pitch(sound,sound.length);
                    if(base==0)throw new IOException();
                    int ratio=Math.max(70,Math.min(135,Math.round(target*100f/base)));
                    VoiceSample baseline=sample==null?null:VoiceSample.measure(sound,sound.length);
                    owner.runOnUiThread(()->{
                        if(closed)return;
                        if(sample!=null){
                            owner.offerVoice(sample.pitchRelativeTo(base),sample.speedRelativeTo(baseline,tempo()),
                                sample.rhythm>0&&baseline!=null&&baseline.rhythm>0);
                            return;
                        }
                        tune(ratio,tempo());
                        owner.calibrated();
                    });
                }catch(Exception e){
                    owner.runOnUiThread(()->{if(!closed)owner.progress(false,"Подберите высоту голоса вручную.");});
                }finally{input.delete();}
            },"voice-profile").start();
            return;
        }
        new Thread(()->{
            File out=new File(owner.getCacheDir(),id+(clip==null?".m4a":".mp4"));
            try{
                if(clip!=null){
                    MessageMedia.Wave wave=new MessageMedia.Wave(input);
                    if(wave.time(wave.length)>59500000L){
                        owner.runOnUiThread(()->{if(!closed)owner.progress(false,"Озвучка длиннее минуты. Сократите текст или увеличьте скорость голоса.");});
                        return;
                    }
                }
                MessageMedia.export(input,clip,out);
                owner.runOnUiThread(()->{if(!closed)owner.preview(out,clip!=null);});
            }catch(Exception e){
                out.delete();
                owner.runOnUiThread(()->{if(!closed)owner.progress(false,"Не удалось создать файл. Попробуйте другой голос или отправьте текст.");});
            }finally{input.delete();}
        },"message-export").start();
    }
    void listenWith(int pitch,int speed){
        if(available.isEmpty()){owner.missingVoice();return;}
        stop();
        if(tts.setVoice(available.get(selected()))==TextToSpeech.ERROR){owner.missingVoice();return;}
        tts.setPitch(pitch/100f);tts.setSpeechRate(speed/100f);
        tts.speak("Добрый день. Я дома, давайте поговорим.",TextToSpeech.QUEUE_FLUSH,null,"reference-preview");
    }
}
