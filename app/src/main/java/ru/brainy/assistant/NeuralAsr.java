package ru.brainy.assistant;

import ai.onnxruntime.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** Offline post-processing, 16 kHz mono. Sessions never overlap between engines. */
final class NeuralAsr {
    private static final String ABC=" абвгдежзийклмнопрстуфхцчшщъыьэюя";
    static final class Result {
        final Utterance.Timings timings=new Utterance.Timings();
        String text="",alternative="",status="Быстрый режим";
        void compare(String other){
            alternative="";
            if(other.isEmpty()){status="GigaAM · нет сверки";return;}
            if(Speech.normalize(text).equals(Speech.normalize(other)))status="GigaAM и Whisper совпали";
            else{alternative=other;status="GigaAM · есть вариант Whisper";}
        }
    }

    private static OrtSession open(File dir,String name)throws OrtException{
        try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);
            opts.setCPUArenaAllocator(false);
            opts.addConfigEntry("session.intra_op.allow_spinning","0");
            return OrtEnvironment.getEnvironment().createSession(new File(dir,name).getAbsolutePath(),opts);
        }
    }
    static int split(short[] audio,int start,int total){
        if(total-start<=256000)return total;
        long best=Long.MAX_VALUE;
        int split=start+240000;
        for(int i=start+176000;i<=start+240000;i+=800){
            long power=0;
            for(int j=i-800;j<i+800;j++)power+=audio[j]*audio[j];
            if(power<=best){split=i;best=power;}
        }
        return split;
    }
    private static boolean silent(short[] audio,int start,int end){
        for(int i=start;i<end;i++)if(Math.abs((int)audio[i])>36)return false;
        return true;
    }
    static Result giga(File dir,short[] audio,int count,BooleanSupplier stop)throws OrtException{
        Result result=new Result();
        if(count<3200||stop.getAsBoolean()||silent(audio,0,count))return result;
        NeuralMel mel=new NeuralMel(false);
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession session=open(dir,"gigactc.onnx")){
            for(int start=0,end;start<count;start=end){
                if(stop.getAsBoolean())return new Result();
                end=split(audio,start,count);
                if(silent(audio,start,end))continue;
                float[] x=mel.compute(audio,start,end-start);
                int t=x.length/64;
                try(OnnxTensor features=OnnxTensor.createTensor(env,FloatBuffer.wrap(x),new long[]{1,64,t});
                    OnnxTensor length=OnnxTensor.createTensor(env,new long[]{t})){
                    Map<String,OnnxTensor> in=new HashMap<>();
                    in.put("features",features);in.put("feature_lengths",length);
                    try(OrtSession.Result out=session.run(in)){
                        decode(((float[][][])out.get(0).getValue())[0],start,end,result.timings);
                    }
                }
            }
        }
        result.text=String.join(" ",result.timings.tokens);
        result.status="GigaAM";
        return result;
    }
    private static void decode(float[][] logits,int start,int end,Utterance.Timings times){
        int last=33,first=0,tail=0,boundary=0;
        StringBuilder word=new StringBuilder();
        for(int i=0;i<=logits.length;i++){
            int id=0;
            if(i<logits.length)for(int j=1;j<34;j++)if(logits[i][j]>logits[i][id])id=j;
            if(id!=last&&id!=33){
                if(id==0){
                    if(word.length()>0){
                        times.tokens.add(word.toString());
                        times.options.add(new ArrayList<>());
                        times.spans.add(new int[]{start+Math.max(boundary,first-4)*640,
                                Math.min(end,start+Math.min(i+1,tail+4)*640)});
                        // Pool per-letter CTC probabilities over three parts of the word.
                        byte[] evidence=new byte[PersonalHead.CTC];
                        for(int k=first;k<=tail;k++){
                            int base=33*((k-first)*3/(tail-first+1));
                            for(int c=0;c<33;c++){
                                int p=(int)Math.round(127*Math.exp(Math.min(0,logits[k][c])));
                                evidence[base+c]=(byte)Math.max(evidence[base+c],p);
                            }
                        }
                        times.evidence.add(evidence);word.setLength(0);
                    }
                    boundary=i+1;
                }else{
                    if(word.length()==0)first=i;
                    word.append(ABC.charAt(id));tail=i;
                }
            }
            last=id;
        }
    }

    static String whisper(File dir,short[] audio,int count,BooleanSupplier stop)throws IOException,OrtException{
        if(count<3200||stop.getAsBoolean()||silent(audio,0,count))return "";
        byte[][] tokens=new byte[50257][];
        try(DataInputStream data=new DataInputStream(new BufferedInputStream(new FileInputStream(new File(dir,"tokens.bin"))))){
            for(int i=0;i<tokens.length;i++){
                tokens[i]=new byte[data.readUnsignedShort()];data.readFully(tokens[i]);
            }
        }
        NeuralMel mel=new NeuralMel(true);
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        StringJoiner text=new StringJoiner(" ");
        try(OrtSession enc=open(dir,"encoder.onnx");OrtSession dec=open(dir,"merged.onnx")){
            for(int start=0,end;start<count;start=end){
                if(stop.getAsBoolean())return "";
                end=split(audio,start,count);
                if(silent(audio,start,end))continue;
                float[] x=mel.compute(audio,start,end-start);
                try(OnnxTensor features=OnnxTensor.createTensor(env,FloatBuffer.wrap(x),new long[]{1,80,3000});
                    OrtSession.Result out=enc.run(Collections.singletonMap("input_features",features))){
                    String segment=generate(dec,(OnnxTensor)out.get(0),tokens,stop,Math.min(128,18+(end-start)/1600));
                    if(segment.isEmpty())return "";
                    text.add(segment);
                }
            }
        }
        return text.toString();
    }
    private static String generate(OrtSession dec,OnnxTensor hidden,byte[][] tokens,BooleanSupplier stop,int limit)throws OrtException{
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        Map<String,OnnxTensor> in=new HashMap<>();
        in.put("encoder_hidden_states",hidden);
        long[][] ids={{50258,50263,50359,50363}};
        ByteArrayOutputStream text=new ByteArrayOutputStream();
        OrtSession.Result initial=null,previous=null;
        try(OnnxTensor empty=OnnxTensor.createTensor(env,FloatBuffer.allocate(0),new long[]{1,8,0,64});
            OnnxTensor yes=OnnxTensor.createTensor(env,new boolean[]{true});
            OnnxTensor no=OnnxTensor.createTensor(env,new boolean[]{false})){
            for(int n=0;n<limit&&!stop.getAsBoolean();n++){
                in.put("use_cache_branch",n==0?no:yes);
                for(int layer=0;layer<6;layer++)for(String key:new String[]{"decoder.key","decoder.value","encoder.key","encoder.value"}){
                    String name=layer+"."+key;
                    OrtSession.Result source=key.startsWith("encoder")?initial:previous;
                    in.put("past_key_values."+name,source==null?empty:(OnnxTensor)source.get("present."+name).get());
                }
                try(OnnxTensor input=OnnxTensor.createTensor(env,ids)){
                    in.put("input_ids",input);
                    OrtSession.Result current=dec.run(in);
                    if(previous!=initial)previous.close();
                    if(n==0)initial=current;
                    previous=current;
                }
                FloatBuffer logits=((OnnxTensor)previous.get(0)).getFloatBuffer();
                int offset=logits.limit()-51865,top=50257;
                float max=n==0?Float.NEGATIVE_INFINITY:logits.get(offset+top);
                for(int i=0;i<tokens.length;i++){
                    if(tokens[i].length==0||(n==0&&i==220))continue;
                    float score=logits.get(offset+i);
                    if(score>max){top=i;max=score;}
                }
                if(top==50257){
                    String phrase=new String(text.toByteArray(),StandardCharsets.UTF_8).trim();
                    if(!phrase.matches("(?s).*[а-яёА-ЯЁ].*")||phrase.contains("\uFFFD")||
                            phrase.matches("(?is).*?(.{4,40})\\1\\1\\1.*"))return "";
                    return phrase;
                }
                text.write(tokens[top],0,tokens[top].length);
                ids=new long[][]{{top}};
            }
            return "";
        }finally{
            if(previous!=null&&previous!=initial)previous.close();
            if(initial!=null)initial.close();
        }
    }
}
