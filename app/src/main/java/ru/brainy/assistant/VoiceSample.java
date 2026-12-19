package ru.brainy.assistant;

/** Bounded mono speech analysis. Only coarse settings are retained. */
final class VoiceSample {
    static final int RATE=16000,MAX=RATE*20;
    final int pitch;
    final double rhythm;
    VoiceSample(int pitch,double rhythm){this.pitch=pitch;this.rhythm=rhythm;}

    static VoiceSample measure(short[] a,int size){
        if(size<RATE*2||size>MAX||size>a.length)return null;
        int pitch=Speech.pitch(a,size);
        if(pitch<75||pitch>330)return null;
        // Count separated energy peaks in a smoothed 10 ms RMS envelope.
        int n=size/160;
        double[] energy=new double[n];
        double max=0;
        int clipped=0;
        for(int i=0;i<n;i++){
            double sum=0;
            for(int j=0;j<160;j++){
                double v=a[i*160+j];sum+=v*v;
                if(Math.abs(v)>32600)clipped++;
            }
            energy[i]=Math.sqrt(sum/160);
            max=Math.max(max,energy[i]);
        }
        if(max<180||clipped>size/20)return null;
        double[] smoothed=new double[n];
        for(int i=3;i<n-3;i++)for(int j=-3;j<=3;j++)smoothed[i]+=energy[i+j]/7;
        int first=-1,last=0,peaks=0,prev=-20,active=0;
        double valley=0;
        for(int i=4;i<n-4;i++){
            double v=smoothed[i];
            if(v>max*0.055){
                if(first<0)first=i;
                last=i;active++;
            }
            valley=Math.min(valley,v);
            if(i-prev>=12&&v>max*0.10&&v>smoothed[i-1]&&v>=smoothed[i+1]&&valley<0.7*v){
                prev=i;peaks++;valley=v;
            }
        }
        if(active<70||last-first<110)return null;
        double rhythm=100.0*peaks/(last-first+1);
        return new VoiceSample(pitch,peaks>=5&&rhythm>=1.2&&rhythm<=7?rhythm:0);
    }
    int pitchRelativeTo(int base){
        return Math.max(70,Math.min(135,Math.round(pitch*100f/base)));
    }
    int speedRelativeTo(VoiceSample base,int fallback){
        if(rhythm<=0||base==null||base.rhythm<=0)return fallback;
        return Math.max(80,Math.min(115,(int)Math.round(100*rhythm/base.rhythm)));
    }
}
