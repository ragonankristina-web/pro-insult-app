package ru.brainy.assistant;

import android.media.*;
import java.io.*;
import java.nio.*;

final class MessageMedia {
    // Android TTS generates RIFF/WAVE. Other sample formats must not silently become noise.
    static final class Wave {
        final byte[] bytes;
        int offset,length,rate,channels;
        Wave(File file)throws IOException{
            bytes=java.nio.file.Files.readAllBytes(file.toPath());
            ByteBuffer buf=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            if(bytes.length<44||buf.getInt(0)!=0x46464952||buf.getInt(8)!=0x45564157)throw new IOException();
            for(int i=12;i<=bytes.length-8;){
                int type=buf.getInt(i),size=buf.getInt(i+4);
                i+=8;
                if(size<0||size>bytes.length-i)throw new IOException();
                if(type==0x20746d66&&size>=16){
                    if(buf.getShort(i)!=1||buf.getShort(i+14)!=16)throw new IOException();
                    channels=buf.getShort(i+2);rate=buf.getInt(i+4);
                }
                if(type==0x61746164){offset=i;length=size;break;}
                i+=size+(size&1);
            }
            if(length<2||rate<8000||rate>96000||channels<1||channels>2)throw new IOException();
        }
        long time(int bytesRead){return bytesRead*1000000L/(2*channels*rate);}
        short[] mono16(){
            int n=(int)Math.min(160000L,(long)length*16000/(rate*channels*2));
            short[] mono=new short[n];
            ByteBuffer source=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            for(int i=0;i<n;i++){
                int frame=(int)((long)i*rate/16000);
                mono[i]=source.getShort(offset+frame*2*channels);
            }
            return mono;
        }
        int pitch(){short[] mono=mono16();return Speech.pitch(mono,mono.length);}
    }
    static void export(File wav,File video,File out)throws IOException{
        Wave wave=new Wave(wav);
        MediaExtractor extractor=new MediaExtractor();
        MediaMuxer muxer=new MediaMuxer(out.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        MediaCodec encoder=null;
        try{
            int videoTrack=-1;
            long duration=0;
            if(video!=null){
                extractor.setDataSource(video.getPath());
                MediaFormat source=extractor.getTrackFormat(0);
                videoTrack=muxer.addTrack(source);
                extractor.selectTrack(0);
                duration=source.getLong(MediaFormat.KEY_DURATION);
                if(duration<=0)throw new IOException();
            }
            MediaFormat audio=MediaFormat.createAudioFormat("audio/mp4a-latm",wave.rate,wave.channels);
            audio.setInteger(MediaFormat.KEY_BIT_RATE,80000);
            audio.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            encoder=MediaCodec.createEncoderByType("audio/mp4a-latm");
            encoder.configure(audio,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            int pos=0,track=-1,empty=0;
            boolean eos=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(true){
                if(!eos){
                    int id=encoder.dequeueInputBuffer(10000);
                    if(id>=0){
                        ByteBuffer input=encoder.getInputBuffer(id);
                        int size=Math.min(input.remaining(),wave.length-pos);
                        input.put(wave.bytes,wave.offset+pos,size);
                        eos=size==0;
                        encoder.queueInputBuffer(id,0,size,wave.time(pos),eos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                        pos+=size;empty=0;
                    }
                }
                int id=encoder.dequeueOutputBuffer(info,10000);
                if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    track=muxer.addTrack(encoder.getOutputFormat());muxer.start();
                }else if(id>=0){
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        info.presentationTimeUs=Math.max(0,info.presentationTimeUs);
                        muxer.writeSampleData(track,encoder.getOutputBuffer(id),info);
                    }
                    encoder.releaseOutputBuffer(id,false);empty=0;
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }else if(++empty>300)throw new IOException();
            }
            if(video!=null){
                ByteBuffer buffer=ByteBuffer.allocateDirect(2*1024*1024);
                long first=extractor.getSampleTime();
                while(true){
                    buffer.clear();
                    int size=extractor.readSampleData(buffer,0);
                    if(size<0)break;
                    long pts=Math.round((extractor.getSampleTime()-first)*(double)wave.time(wave.length)/duration);
                    int flags=(extractor.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
                    info.set(0,size,pts,flags);
                    muxer.writeSampleData(videoTrack,buffer,info);
                    extractor.advance();
                }
            }
            muxer.stop();
        }finally{
            if(encoder!=null)encoder.release();
            extractor.release();muxer.release();
        }
    }
}
