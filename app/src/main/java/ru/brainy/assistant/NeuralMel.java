package ru.brainy.assistant;

/** Log-mel analysis for 16 kHz PCM. GigaAM v3 uses HTK, Whisper uses Slaney.
 * Mixed-radix FFT: the trained windows have 320 and 400 samples, not powers of 2. */
final class NeuralMel {
    private final boolean whisper;
    private final int n,bands;
    private final double[] window,cos,sin,real,imag,power,frame;
    private final double[] r=new double[5],im=new double[5];
    private final double[][] filters;
    private final int[] left,right;

    NeuralMel(boolean whisper){
        this.whisper=whisper;
        n=whisper?400:320;bands=whisper?80:64;
        frame=new double[n];real=new double[n];imag=new double[n];power=new double[n/2+1];
        window=new double[n];cos=new double[n];sin=new double[n];
        for(int i=0;i<n;i++){
            cos[i]=Math.cos(2*Math.PI*i/n);sin[i]=-Math.sin(2*Math.PI*i/n);
            window[i]=(1-cos[i])/65536;
        }
        filters=new double[bands][n/2+1];left=new int[bands];right=new int[bands];
        double[] hz=new double[bands+2];
        for(int i=0;i<hz.length;i++){
            double f=i/(bands+1.0),mel=f*(15+27*Math.log(8)/Math.log(6.4));
            hz[i]=whisper?(mel<15?mel*200/3:1000*Math.exp((mel-15)*Math.log(6.4)/27)):
                700*Math.expm1(f*Math.log1p(8000.0/700));
        }
        for(int b=0;b<bands;b++){
            left[b]=n/2;
            for(int j=0;j<=n/2;j++){
                double f=16000.0*j/n;
                double weight=Math.min((f-hz[b])/(hz[b+1]-hz[b]),(hz[b+2]-f)/(hz[b+2]-hz[b+1]));
                if(weight<=0)continue;
                filters[b][j]=weight*(whisper?2/(hz[b+2]-hz[b]):1);
                left[b]=Math.min(left[b],j);right[b]=j;
            }
        }
    }
    private void fft(int src,int step,int out,int size){
        if(size==1){real[out]=frame[src];imag[out]=0;return;}
        int radix=size%2==0?2:5,m=size/radix;
        for(int j=0;j<radix;j++)fft(src+j*step,step*radix,out+j*m,m);
        for(int k=0;k<m;k++){
            int a=out+k;
            if(radix==2){
                int b=a+m,t=k*step;
                double x=real[b]*cos[t]-imag[b]*sin[t],y=real[b]*sin[t]+imag[b]*cos[t];
                real[b]=real[a]-x;imag[b]=imag[a]-y;real[a]+=x;imag[a]+=y;
            }else{
                for(int j=0;j<5;j++){r[j]=real[a+j*m];im[j]=imag[a+j*m];}
                for(int u=0;u<5;u++){
                    double x=r[0],y=im[0];
                    for(int j=1;j<5;j++){
                        int t=((u*m+k)*j*step)%n;
                        x+=r[j]*cos[t]-im[j]*sin[t];y+=r[j]*sin[t]+im[j]*cos[t];
                    }
                    real[a+u*m]=x;imag[a+u*m]=y;
                }
            }
        }
    }
    float[] compute(short[] pcm,int start,int length){
        int frames=whisper?3000:Math.max(1,(length-n)/160+1);
        float[] out=new float[frames*bands];
        if(whisper)java.util.Arrays.fill(out,-10f);
        float peak=-10f;
        for(int t=0;t<frames;t++){
            int base=t*160-(whisper?n/2:0);
            if(base>=length)break;
            for(int j=0;j<n;j++){
                int pos=Math.abs(base+j);
                frame[j]=pos<length?pcm[start+pos]*window[j]:0;
            }
            fft(0,1,0,n);
            for(int j=0;j<=n/2;j++)power[j]=real[j]*real[j]+imag[j]*imag[j];
            for(int b=0;b<bands;b++){
                double sum=0;
                for(int j=left[b];j<=right[b];j++)sum+=power[j]*filters[b][j];
                float v=(float)(whisper?Math.log10(Math.max(1e-10,sum)):Math.log(Math.max(1e-9,sum)));
                out[b*frames+t]=v;
                if(v>peak)peak=v;
            }
        }
        if(whisper)for(int i=0;i<out.length;i++)out[i]=(Math.max(peak-8,out[i])+4)*0.25f;
        return out;
    }
}
