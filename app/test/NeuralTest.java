package ru.brainy.assistant;

import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.file.Files;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** java -ea ... NeuralTest [model-directory TEST-only-16k-mono-s16le.pcm ...] */
final class NeuralTest {
    private static void adaptation(byte[] f,byte[] posterior)throws Exception{
        PersonalModel m=new PersonalModel();
        int cue=1;
        byte[] nearby=f.clone();nearby[0]^=1;
        assert m.predict("дочка",nearby,cue,posterior)==null;
        assert m.learn("дочка","точка",f,cue,posterior);
        assert !m.learn("дочка","точка",f,cue,posterior);
        assert !m.learn("дочка","нет",f,cue,posterior);
        assert "точка".equals(PersonalHead.predict(m.examples,"дочка",cue,nearby,posterior));
        PersonalModel.Match hint=m.predict("дочка",nearby,cue,posterior);
        assert hint!=null&&!hint.strong&&hint.word.equals("точка");
        assert m.predict("дочка",nearby,2,posterior)==null;
        SecretKey key=KeyGenerator.getInstance("AES").generateKey();
        m=PersonalModel.decode(ProfileStorage.open(ProfileStorage.seal(m.encode(),key),key));
        assert Arrays.equals(m.examples.get(0).posterior,posterior);
        assert m.predict("дочка",nearby,cue,posterior).word.equals("точка");
        assert m.learn("дочка","дочка",nearby,cue,posterior);
        assert m.predict("дочка",nearby,cue,posterior)==null;
        assert PersonalHead.predict(m.examples,"дочка",cue,f,posterior).equals("дочка");
        m.examples.clear();
        assert m.predict("дочка",f,cue,posterior)==null;
        assert PersonalHead.predict(m.examples,"дочка",cue,f,posterior)==null;

        // Close competitors: a single neighbour cannot break a tie.
        // Three consistent CTC examples can offer a manual choice.
        byte[] opponent=posterior.clone();
        Arrays.fill(opponent,(byte)100);
        for(int i=1;i<=3;i++){
            byte[] copy=f.clone();copy[i]^=1;
            assert m.learn("дочка","точка",copy,cue,posterior);
        }
        assert m.learn("дочка","кочка",nearby,cue,opponent);
        assert m.predict("дочка",f,cue)==null;
        PersonalModel.Match chosen=m.predict("дочка",f,cue,posterior);
        assert chosen!=null&&!chosen.strong&&chosen.word.equals("точка");

        ByteArrayOutputStream old=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(old)){
            out.writeInt(0x42525031);out.writeInt(1);
            out.writeUTF("дочка");out.writeUTF("точка");out.writeByte(cue);
            out.writeShort(f.length);out.write(f);
        }
        m=PersonalModel.decode(old.toByteArray());
        assert m.predict("дочка",nearby,cue,posterior).word.equals("точка");
        assert m.examples.get(0).posterior==null;
        assert PersonalModel.decode(m.encode()).examples.size()==1;
    }
    public static void main(String[] args)throws Exception{
        if(!NeuralTest.class.desiredAssertionStatus())throw new AssertionError("Use -ea");
        NeuralAsr.Result r=new NeuralAsr.Result();
        r.text="мама не придет";
        r.compare("Мама не придёт.");
        assert r.alternative.isEmpty();
        r.compare("Мама придёт.");
        assert r.alternative.equals("Мама придёт.")&&r.text.equals("мама не придет");
        short[] silence=new short[16000];
        assert NeuralAsr.giga(null,silence,silence.length,()->false).text.isEmpty();
        assert NeuralAsr.whisper(null,silence,silence.length,()->false).isEmpty();
        short[] longClip=new short[960000];Arrays.fill(longClip,(short)1200);
        Arrays.fill(longClip,191200,192800,(short)0);
        assert NeuralAsr.split(longClip,0,longClip.length)==192000;
        assert NeuralAsr.giga(null,longClip,longClip.length,()->true).text.isEmpty();
        assert NeuralAsr.whisper(null,longClip,longClip.length,()->true).isEmpty();
        byte[] test=new byte[99];test[6]=100;test[39]=120;test[93]=110;
        adaptation(PersonalModelTest.example(330),test);
        for(int i=1;i<args.length;i++){
            File dir=new File(args[0]);
            byte[] data=Files.readAllBytes(new File(args[i]).toPath());
            short[] pcm=new short[data.length/2];
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            NeuralAsr.Result result=NeuralAsr.giga(dir,pcm,pcm.length,()->false);
            String second=NeuralAsr.whisper(dir,pcm,pcm.length,()->false);
            assert !result.text.isEmpty()&&!second.isEmpty();
            Utterance u=result.timings.analyse(pcm,pcm.length,new PersonalModel());
            assert u.usable();
            u.prepare(result.text,false);
            assert !u.samePositions(result.text+" другое");
            assert u.samePositions(result.text);
            for(Utterance.Word word:u.words)if(word!=null){
                assert word.posterior.length==99;
                boolean positive=false;
                for(byte p:word.posterior)if(p>0)positive=true;
                assert positive;
                adaptation(word.features,word.posterior);
                break;
            }
        }
        System.out.println("PASS: dual ASR, cancellation, silence, segmentation, SGD, corrections, encrypted reload, legacy profile. Audio files: "+Math.max(0,args.length-1));
    }
}
