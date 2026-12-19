package ru.brainy.assistant;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.io.IOException;
import java.nio.*;

final class RecordingReader {
    private final short[] mono=new short[VoiceSample.MAX];
    private int count,rate;
    private long position;
    private void append(ByteBuffer data,MediaFormat format)throws IOException{
        int channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int hz=format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        if(channels<1||channels>8||hz<8000||hz>192000)throw new IOException();
        if(format.containsKey(MediaFormat.KEY_PCM_ENCODING)&&
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException();
        if(rate!=0&&hz!=rate)throw new IOException();
        rate=hz;
        data.order(ByteOrder.LITTLE_ENDIAN);
        while(data.remaining()>=2*channels&&count<mono.length){
            int sum=0;
            for(int i=0;i<channels;i++)sum+=data.getShort();
            position+=VoiceSample.RATE;
            while(position>=rate&&count<mono.length){
                mono[count++]=(short)(sum/channels);position-=rate;
            }
        }
    }

    VoiceSample read(Context context,Uri uri)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException();
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        try{
            extractor.setDataSource(context,uri,null);
            MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat track=extractor.getTrackFormat(i);
                String mime=track.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){
                    extractor.selectTrack(i);format=track;break;
                }
            }
            if(format==null)throw new IOException();
            String mime=format.getString(MediaFormat.KEY_MIME);
            long deadline=android.os.SystemClock.elapsedRealtime()+18000;
            if("audio/raw".equals(mime)){
                ByteBuffer pcm=ByteBuffer.allocate(262144);
                while(count<mono.length&&android.os.SystemClock.elapsedRealtime()<deadline){
                    pcm.clear();
                    int bytes=extractor.readSampleData(pcm,0);
                    if(bytes<0)break;
                    pcm.position(0);pcm.limit(bytes);append(pcm,format);
                    if(!extractor.advance())break;
                }
            }else{
                codec=MediaCodec.createDecoderByType(mime);
                codec.configure(format,null,null,0);codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                boolean finished=false;
                while(count<mono.length&&android.os.SystemClock.elapsedRealtime()<deadline){
                    if(!finished){
                        int idx=codec.dequeueInputBuffer(5000);
                        if(idx>=0){
                            ByteBuffer input=codec.getInputBuffer(idx);
                            if(input==null)throw new IOException();
                            input.clear();
                            int n=extractor.readSampleData(input,0);
                            if(n<0){
                                codec.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                finished=true;
                            }else{
                                codec.queueInputBuffer(idx,0,n,extractor.getSampleTime(),0);
                                extractor.advance();
                            }
                        }
                    }
                    int idx=codec.dequeueOutputBuffer(info,5000);
                    if(idx>=0){
                        try{
                            if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                                ByteBuffer buf=codec.getOutputBuffer(idx);
                                if(buf==null)throw new IOException();
                                buf.position(info.offset);buf.limit(info.offset+info.size);
                                append(buf,codec.getOutputFormat(idx));
                            }
                        }finally{codec.releaseOutputBuffer(idx,false);}
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                }
            }
            return VoiceSample.measure(mono,count);
        }finally{
            java.util.Arrays.fill(mono,(short)0);
            try{if(codec!=null)codec.release();}finally{extractor.release();}
        }
    }
}
