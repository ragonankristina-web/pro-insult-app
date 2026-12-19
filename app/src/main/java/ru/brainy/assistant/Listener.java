package ru.brainy.assistant;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.*;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Listener {
    interface Callback {
        void ready();
        void partial(String words,int seconds);
        void done(String words,int pitch,int seconds);
        void failed(String reason);
    }
    private final ExecutorService queue=Executors.newSingleThreadExecutor();
    private Model model;
    private final Context context;
    private final AtomicBoolean stop=new AtomicBoolean();
    private volatile boolean cancelled;
    Listener(Context context){this.context=context.getApplicationContext();}
    void finish(){stop.set(true);}
    void cancel(){cancelled=true;finish();}
    void close(){
        cancel();
        queue.execute(()->{if(model!=null)model.close();});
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
    void start(boolean command,Callback callback){
        stop.set(false);cancelled=false;
        queue.execute(()->{
            AudioRecord mic=null;
            try {
                if(model==null){
                    File dir=new File(context.getFilesDir(),"ru-small-022");
                    File marker=new File(dir,".ready");
                    if(!marker.exists()){
                        extract(context.getAssets(),"model",dir);
                        if(!marker.createNewFile()&&!marker.isFile())throw new IOException();
                    }
                    model=new Model(dir.getAbsolutePath());
                }
                if(stop.get()){callback.failed("Запись остановлена");return;}
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,32000));
                StringBuilder words=new StringBuilder();
                short[] audio=new short[16000*(command?15:60)];
                short[] block=new short[1600];
                int total=0;
                try(Recognizer rec=new Recognizer(model,16000f)){
                    mic.startRecording();
                    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
                    callback.ready();
                    while(!stop.get()&&total<audio.length){
                        int size=mic.read(block,0,Math.min(block.length,audio.length-total));
                        if(size<=0)throw new IOException();
                        System.arraycopy(block,0,audio,total,size);total+=size;
                        boolean endpoint=rec.acceptWaveForm(block,size);
                        if(endpoint){
                            String segment=new JSONObject(rec.getResult()).optString("text");
                            if(!segment.isEmpty())words.append(segment).append(' ');
                            if(command && Speech.command(words.toString()).matches(".*(откр|запусти|звон|камер|сообщен|видео|скажи|напиш).* .+|камера|видео|сообщение"))break;
                        }
                        String partial=new JSONObject(rec.getPartialResult()).optString("partial");
                        callback.partial(words.toString()+partial,total/16000);
                    }
                    mic.stop();
                    words.append(new JSONObject(rec.getFinalResult()).optString("text"));
                }
                if(cancelled){callback.failed("Запись отменена");return;}
                callback.done(words.toString().trim(),Speech.pitch(audio,Math.min(total,16000*12)),Math.max(1,total/16000));
            }catch(Exception|LinkageError e){
                callback.failed("Не удалось начать запись. Проверьте микрофон и свободное место на телефоне.");
            }finally{if(mic!=null)mic.release();}
        });
    }
}
