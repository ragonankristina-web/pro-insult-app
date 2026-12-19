package ru.brainy.assistant;

import java.util.Arrays;

/** 16 kHz mono PCM -> quantized MFCC trajectories. Never writes PCM to disk. */
final class Acoustics {
    private static final int WINDOW=400, HOP=320, FFT=512, BANDS=24;
    static final int DIM=12, MAX_FRAMES=100, MIN_FRAMES=6;
    private static final double[] window=new double[WINDOW],cos=new double[FFT/2],sin=new double[FFT/2];
    private static final int[] bins=new int[BANDS+2];
    private static final double[][] dct=new double[DIM][BANDS];
    static {
        for(int i=0;i<WINDOW;i++)window[i]=0.54-0.46*Math.cos(2*Math.PI*i/(WINDOW-1));
        for(int i=0;i<FFT/2;i++){
            cos[i]=Math.cos(2*Math.PI*i/FFT);
            sin[i]=-Math.sin(2*Math.PI*i/FFT);
        }
        double low=Math.log1p(80.0/700),high=Math.log1p(7600.0/700);
        for(int i=0;i<bins.length;i++){
            double hz=700*Math.expm1(low+(high-low)*i/(BANDS+1));
            bins[i]=(int)Math.round(FFT*hz/16000);
        }
        for(int i=0;i<DIM;i++)for(int j=0;j<BANDS;j++)
            dct[i][j]=Math.cos(Math.PI*(i+1)*(j+0.5)/BANDS);
    }

    private final double[] re=new double[FFT],im=new double[FFT],logMel=new double[BANDS],coeff=new double[DIM];

    private void spectrum(short[] audio,int start){
        Arrays.fill(re,0);Arrays.fill(im,0);
        double prev=audio[start];
        for(int i=0;i<WINDOW;i++){
            double current=audio[start+i];
            re[Integer.reverse(i)>>>23]=(current-0.97*prev)*window[i];
            prev=current;
        }
        for(int span=2;span<=FFT;span*=2){
            int half=span/2;
            for(int base=0;base<FFT;base+=span){
                for(int j=0;j<half;j++){
                    int a=base+j,b=a+half,k=j*(FFT/span);
                    double x=cos[k]*re[b]-sin[k]*im[b];
                    double y=sin[k]*re[b]+cos[k]*im[b];
                    re[b]=re[a]-x;im[b]=im[a]-y;
                    re[a]+=x;im[a]+=y;
                }
            }
        }
        for(int i=0;i<=FFT/2;i++)re[i]=re[i]*re[i]+im[i]*im[i];
        for(int b=0;b<BANDS;b++){
            int left=bins[b],center=bins[b+1],right=bins[b+2];
            double power=0;
            for(int i=left+1;i<=center;i++)power+=re[i]*(i-left)/(center-left);
            for(int i=center+1;i<right;i++)power+=re[i]*(right-i)/(right-center);
            logMel[b]=Math.log(1+power);
        }
    }

    byte[] extract(short[] audio,int start,int end){
        int length=end-start;
        if(start<0||end>audio.length||length<WINDOW+(MIN_FRAMES-1)*HOP||length>MAX_FRAMES*HOP)return null;
        long energy=0;
        int clipped=0;
        for(int i=start;i<end;i++){
            int v=audio[i];
            energy+=(long)v*v;
            if(Math.abs(v)>32600)clipped++;
        }
        if(energy<length*60L*60||clipped>length/12)return null;
        int frames=1+(length-WINDOW)/HOP;
        byte[] out=new byte[frames*DIM];
        for(int f=0;f<frames;f++){
            spectrum(audio,start+f*HOP);
            double norm=0;
            for(int k=0;k<DIM;k++){
                double sum=0;
                for(int j=0;j<BANDS;j++)sum+=logMel[j]*dct[k][j];
                coeff[k]=sum;norm+=sum*sum;
            }
            double scale=120/Math.sqrt(norm+1e-8);
            for(int k=0;k<DIM;k++)out[f*DIM+k]=(byte)Math.round(coeff[k]*scale);
        }
        return out;
    }

    static boolean valid(byte[] a){
        return a!=null&&a.length%DIM==0&&a.length>=MIN_FRAMES*DIM&&a.length<=MAX_FRAMES*DIM;
    }

    // Constrained DTW. Diagonal cost has weight 2 so every path has total weight n+m.
    static double distance(byte[] a,byte[] b){
        if(!valid(a)||!valid(b))return Double.POSITIVE_INFINITY;
        int n=a.length/DIM,m=b.length/DIM;
        if(Math.max(n,m)>2*Math.min(n,m))return Double.POSITIVE_INFINITY;
        double[] prev=new double[m+1],next=new double[m+1];
        Arrays.fill(prev,Double.POSITIVE_INFINITY);prev[0]=0;
        int band=Math.max(3,m/4);
        for(int i=1;i<=n;i++){
            Arrays.fill(next,Double.POSITIVE_INFINITY);
            int center=(i*m+n/2)/n;
            for(int j=Math.max(1,center-band);j<=Math.min(m,center+band);j++){
                int sum=0;
                for(int k=0;k<DIM;k++){
                    int d=a[(i-1)*DIM+k]-b[(j-1)*DIM+k];
                    sum+=d*d;
                }
                double cost=sum/(2.0*120*120);
                next[j]=cost+Math.min(prev[j-1]+cost,Math.min(next[j-1],prev[j]));
            }
            double[] tmp=next;next=prev;prev=tmp;
        }
        return prev[m]/(n+m);
    }
}
