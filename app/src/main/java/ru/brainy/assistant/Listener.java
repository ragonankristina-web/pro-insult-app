package ru.brainy.assistant;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.*;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.concurrent.*;

final class Listener {
    interface Callback {
        void ready();
        void partial(String words,int seconds);
        void processing(String label);
        void done(String words,int pitch,int seconds,Utterance speech,NeuralAsr.Result check);
        void failed(String reason);
    }
    private final ExecutorService queue=Executors.newSingleThreadExecutor();
    private static Model model;
    private static int users;
    private boolean acquired;
    private final Context context;
    private static final class Session {
        volatile boolean stop,cancelled,fast;
    }
    private Session session=new Session();
    Listener(Context context){this.context=context.getApplicationContext();}
    void finish(){session.stop=true;}
    void finishFast(){session.fast=true;finish();}
    void cancel(){session.cancelled=true;finish();}
    void close(){
        cancel();
        queue.execute(()->{
            synchronized(Listener.class){
                if(acquired && --users==0){model.close();model=null;}
                acquired=false;
            }
        });
        queue.shutdown();
    }
    private void extract(AssetManager assets,String name,File dst) throws IOException {
        String[] files=assets.list(name);
        if(files!=null && files.length>0){
            if(!dst.isDirectory()&&!dst.mkdirs())throw new IOException();
            for(String file:files)extract(assets,name+"/"+file,new File(dst,file));
        }else try(InputStream in=assets.open(name);OutputStream out=new FileOutputStream(dst)){
            byte[] buf=new byte[65536];
            int n;
            while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
    }
    private Model acquire()throws IOException{
        synchronized(Listener.class){
            if(model==null){
                File dir=new File(context.getFilesDir(),"ru-small-022");
                File marker=new File(dir,".ready");
                if(!marker.exists()){
                    extract(context.getAssets(),"model",dir);
                    if(!marker.createNewFile()&&!marker.isFile())throw new IOException();
                }
                model=new Model(dir.getAbsolutePath());
            }
            if(!acquired){users++;acquired=true;}
            return model;
        }
    }
    void start(boolean command,boolean dictation,boolean allowLearning,Callback callback){
        cancel();
        Session current=new Session();
        session=current;
        queue.execute(()->{
            AudioRecord mic=null;
            try {
                Model activeModel=acquire();
                if(current.stop){callback.failed("Запись остановлена");return;}
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,32000));
                StringBuilder words=new StringBuilder();
                short[] audio=new short[16000*(command?15:60)];
                short[] block=new short[1600];
                int total=0;
                Learning learning=new Learning(context);
                boolean analyse=!command&&dictation&&allowLearning&&learning.enabled();
                PersonalModel model=analyse?learning.read():null;
                Utterance.Timings timings=new Utterance.Timings();
                try(Recognizer rec=new Recognizer(activeModel,16000f)){
                    if(analyse)rec.setWords(true);
                    if(model!=null&&!new SoundPatterns(model.examples).active().isEmpty())rec.setMaxAlternatives(4);
                    if(current.stop){callback.failed("Запись остановлена");return;}
                    mic.startRecording();
                    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
                    callback.ready();
                    while(!current.stop&&total<audio.length){
                        int size=mic.read(block,0,Math.min(block.length,audio.length-total));
                        if(size<=0)throw new IOException();
                        System.arraycopy(block,0,audio,total,size);total+=size;
                        boolean endpoint=rec.acceptWaveForm(block,size);
                        if(endpoint){
                            String segment=timings.append(new JSONObject(rec.getResult()));
                            if(!segment.isEmpty())words.append(segment).append(' ');
                            String phrase=Speech.command(words.toString());
                            MessageRoute parsed=command?MessageRoute.parse(phrase):null;
                            if(command && ((parsed!=null&&!parsed.name.isEmpty()) ||
                                phrase.matches("^(открой|запусти|позвони|набери|скажи) .+|камера|видео")))break;
                        }
                        String partial=new JSONObject(rec.getPartialResult()).optString("partial");
                        callback.partial(words.toString()+partial,total/16000);
                    }
                    mic.stop();mic.release();mic=null;
                    words.append(timings.append(new JSONObject(rec.getFinalResult())));
                }
                if(current.cancelled){callback.failed("Запись отменена");return;}
                NeuralAsr.Result check=null;
                if(!command&&dictation&&!current.fast){
                    callback.processing("Обрабатываю запись…");
                    check=OfflineDictation.run(context,audio,total,()->current.cancelled||current.fast,callback::processing);
                    if(current.cancelled){callback.failed("Запись отменена");return;}
                    if(!current.fast&&!check.text.isEmpty()){
                        if(analyse)check.timings.inheritOptions(timings);
                        words=new StringBuilder(check.text);timings=check.timings;
                    }
                }
                Utterance speech=null;
                if(model!=null&&!current.fast&&learning.enabled())speech=timings.analyse(audio,total,model);
                if(check!=null){
                    check.timings.evidence.clear();check.timings.options.clear();
                    check.timings.tokens.clear();check.timings.spans.clear();
                }
                if(current.cancelled){callback.failed("Запись отменена");return;}
                callback.done(words.toString().trim(),command||dictation?0:Speech.pitch(audio,total),Math.max(1,total/16000),speech,check);
            }catch(Exception|LinkageError e){
                callback.failed("Не удалось начать запись. Проверьте микрофон и свободное место на телефоне.");
            }finally{if(mic!=null)mic.release();}
        });
    }
}
