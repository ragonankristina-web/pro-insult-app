package ru.brainy.assistant;

import android.app.ActivityManager;
import android.content.Context;
import java.io.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Single inference slot shared by the activity and the input method. */
final class OfflineDictation {
    static final String[] MODES={"Быстрый · Vosk","GigaAM","GigaAM + сверка Whisper"};
    static int mode(Context c){
        return c.getSharedPreferences("recognition",0).getInt("mode",2);
    }
    static void select(Context c,int mode){
        c.getSharedPreferences("recognition",0).edit().putInt("mode",mode).apply();
    }
    private static boolean memory(Context c,long mb){
        ActivityManager am=c.getSystemService(ActivityManager.class);
        if(am==null||am.isLowRamDevice())return false;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return !info.lowMemory&&info.availMem>info.threshold+(mb<<20);
    }
    private static void stage(Context c,File dir,String name,long size,BooleanSupplier stop)throws IOException{
        File file=new File(dir,name);
        if(file.length()==size)return;
        if(dir.getUsableSpace()<size+64L*1024*1024)throw new IOException();
        File tmp=new File(dir,name+".tmp");
        try{
            try(InputStream in=c.getAssets().open("neural/"+name);
                OutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[65536];
                int n;
                while((n=in.read(buf))!=-1){
                    if(stop.getAsBoolean())throw new InterruptedIOException();
                    out.write(buf,0,n);
                }
            }
            if(tmp.length()!=size||!tmp.renameTo(file))throw new IOException();
        }finally{if(tmp.exists())tmp.delete();}
    }
    static synchronized NeuralAsr.Result run(Context c,short[] pcm,int count,BooleanSupplier stop,Consumer<String> progress){
        NeuralAsr.Result r=new NeuralAsr.Result();
        int mode=mode(c);
        if(mode==0||stop.getAsBoolean())return r;
        File dir=new File(c.getNoBackupFilesDir(),"speech-v3-11");
        try{
            if(!memory(c,900)){
                r.status="Быстрый режим · мало памяти";return r;
            }
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
            progress.accept("Распознаю с GigaAM…");
            stage(c,dir,"gigactc.onnx",224721181,stop);
            r=NeuralAsr.giga(dir,pcm,count,stop);
            if(r.text.isEmpty()){r.status="Быстрый режим · GigaAM не расслышал";return r;}
            if(mode==2&&!stop.getAsBoolean()){
                if(!memory(c,400)){r.status="GigaAM · мало памяти для сверки";return r;}
                progress.accept("Сверяю с Whisper…");
                stage(c,dir,"encoder.onnx",23201314,stop);
                stage(c,dir,"merged.onnx",53693315,stop);
                stage(c,dir,"tokens.bin",407379,stop);
                r.compare(NeuralAsr.whisper(dir,pcm,count,stop));
            }
        }catch(Exception|LinkageError|OutOfMemoryError unavailable){
            r.status=r.text.isEmpty()?"Быстрый режим · GigaAM недоступен":"GigaAM · сверка недоступна";
        }
        return r;
    }
}
