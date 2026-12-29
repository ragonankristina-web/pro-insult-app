package ru.brainy.assistant;

import android.graphics.*;
import android.hardware.Camera;
import android.media.*;
import android.view.TextureView;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("deprecation")
final class RoundVideo {
    private static final int SIZE=480;
    private static final int FPS=15;
    private Camera camera;
    private int width,height,rotation;
    private boolean front;
    private final ExecutorService queue=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean();
    private MediaCodec encoder;
    private MediaMuxer muxer;
    private int track=-1;
    private long start,last;
    private volatile boolean broken;
    private volatile boolean filming;
    private int count;
    final File output;
    RoundVideo(File output){this.output=output;}

    void open(TextureView preview) throws Exception {
        Camera.CameraInfo info=new Camera.CameraInfo();
        int id=0;
        for(int i=0;i<Camera.getNumberOfCameras();i++){
            Camera.getCameraInfo(i,info);
            if(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT){id=i;break;}
        }
        Camera.getCameraInfo(id,info);
        front=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT;
        rotation=info.orientation;
        camera=Camera.open(id);
        Camera.Parameters params=camera.getParameters();
        Camera.Size chosen=null;
        for(Camera.Size size:params.getSupportedPreviewSizes()){
            if(Math.min(size.width,size.height)<SIZE)continue;
            if(chosen==null||size.width*size.height<chosen.width*chosen.height)chosen=size;
        }
        if(chosen==null)throw new IOException();
        width=chosen.width;height=chosen.height;
        params.setPreviewSize(width,height);
        params.setPreviewFormat(ImageFormat.NV21);
        camera.setParameters(params);
        camera.setDisplayOrientation(front?(360-rotation)%360:rotation);
        camera.setPreviewTexture(preview.getSurfaceTexture());
        float aspect=(rotation%180==0)?(float)width/height:(float)height/width;
        Matrix matrix=new Matrix();
        matrix.setScale(Math.max(1f,aspect),Math.max(1f,1f/aspect),preview.getWidth()/2f,preview.getHeight()/2f);
        preview.setTransform(matrix);
        MediaFormat format=MediaFormat.createVideoFormat("video/avc",SIZE,SIZE);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE,1200000);
        format.setInteger(MediaFormat.KEY_FRAME_RATE,FPS);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        encoder=MediaCodec.createEncoderByType("video/avc");
        encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
        encoder.start();
        muxer=new MediaMuxer(output.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        camera.setPreviewCallback((data,source)->{
            long now=System.nanoTime()/1000;
            if(data==null||!filming||broken||now-last<1000000/FPS||!busy.compareAndSet(false,true))return;
            last=now;
            byte[] copy=data.clone();
            queue.execute(()->{
                try{frame(copy,now-start);}catch(Exception e){broken=true;}finally{busy.set(false);}
            });
        });
        camera.startPreview();
    }
    void begin(){start=System.nanoTime()/1000;filming=true;}
    private void frame(byte[] data,long time)throws IOException{
        drain(false);
        int index=encoder.dequeueInputBuffer(12000);
        if(index<0)return;
        Image img=encoder.getInputImage(index);
        if(img==null)throw new IOException();
        Image.Plane[] planes=img.getPlanes();
        int crop=Math.min(width,height);
        for(int color=0;color<3;color++){
            int divisor=color==0?1:2;
            int side=SIZE/divisor;
            Image.Plane plane=planes[color];
            ByteBuffer dst=plane.getBuffer();
            int pixel=plane.getPixelStride(),row=plane.getRowStride(),base=dst.position();
            for(int y=0;y<side;y++)for(int x=0;x<side;x++){
                // Do not export camera pixels beyond the circular viewfinder.
                int dx=2*x+1-side,dy=2*y+1-side;
                if(dx*dx+dy*dy>=side*side){
                    dst.put(base+y*row+x*pixel,(byte)(color==0?16:128));
                    continue;
                }
                int a=front?side-1-x:x;
                int u=rotation==90?y:rotation==270?side-1-y:rotation==180?side-1-a:a;
                int v=rotation==90?side-1-a:rotation==270?a:rotation==180?side-1-y:y;
                int sx=((width-crop)/2+u*crop/side)/divisor;
                int sy=((height-crop)/2+v*crop/side)/divisor;
                int offset=color==0?sy*width+sx:width*height+sy*width+sx*2+(color==1?1:0);
                dst.put(base+y*row+x*pixel,data[offset]);
            }
        }
        encoder.queueInputBuffer(index,0,SIZE*SIZE*3/2,time,0);
    }
    private void drain(boolean end)throws IOException{
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        int retries=0;
        while(true){
            int index=encoder.dequeueOutputBuffer(info,end?10000:0);
            if(index==MediaCodec.INFO_TRY_AGAIN_LATER){
                if(!end)return;
                if(++retries>200)throw new IOException();
            }else if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                track=muxer.addTrack(encoder.getOutputFormat());muxer.start();
            }else if(index>=0){
                if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                    muxer.writeSampleData(track,encoder.getOutputBuffer(index),info);count++;
                }
                encoder.releaseOutputBuffer(index,false);
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return;
            }
        }
    }
    private long stopped;
    void stopCapture(){
        if(stopped!=0)return;
        stopped=System.nanoTime()/1000;
        filming=false;
        if(camera!=null){camera.setPreviewCallback(null);camera.release();camera=null;}
    }
    void finish(java.util.function.Consumer<Boolean> callback){
        stopCapture();
        queue.execute(()->{
            try{
                if(encoder==null||broken)throw new IOException();
                drain(false);
                int index=encoder.dequeueInputBuffer(200000);
                if(index<0)throw new IOException();
                encoder.queueInputBuffer(index,0,0,stopped-start,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                drain(true);
                if(track>=0)muxer.stop();
            }catch(Exception e){broken=true;}
            finally{
                if(encoder!=null)encoder.release();
                if(muxer!=null)muxer.release();
                callback.accept(!broken&&count>1);
            }
        });
        queue.shutdown();
    }
}
