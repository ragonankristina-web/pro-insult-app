package ru.brainy.assistant;

import java.util.*;

/** Tiny speaker-specific softmax layer over MFCC and GigaAM CTC features.
 * Fit lazily from the bounded, encrypted examples. Forgetting needs no weight file. */
final class PersonalHead {
    static final int CTC=99;
    private static final int MEL=6*Acoustics.DIM, DIM=MEL+CTC+1;

    private static double[] vector(byte[] f,byte[] posterior){
        double[] x=new double[DIM];
        int frames=f.length/Acoustics.DIM;
        for(int part=0;part<6;part++){
            int from=part*frames/6,to=(part+1)*frames/6;
            for(int t=from;t<to;t++)for(int k=0;k<Acoustics.DIM;k++)
                x[part*Acoustics.DIM+k]+=f[t*Acoustics.DIM+k]/(120.0*(to-from));
        }
        if(posterior!=null)for(int i=0;i<CTC;i++)x[MEL+i]=posterior[i]/127.0;
        double norm=0;
        for(double v:x)norm+=v*v;
        for(int i=0;i<DIM-1;i++)x[i]/=Math.sqrt(norm+1e-8);
        x[DIM-1]=0.22;
        return x;
    }
    private static double[] scores(double[][] weights,double[] x){
        double[] p=new double[weights.length];
        double sum=0;
        for(int i=0;i<p.length;i++){
            double dot=0;
            for(int j=0;j<DIM;j++)dot+=weights[i][j]*x[j];
            sum+=p[i]=Math.exp(dot);
        }
        for(int i=0;i<p.length;i++)p[i]/=sum;
        return p;
    }
    static String predict(List<PersonalModel.Example> samples,String heard,int cue,byte[] f,byte[] posterior){
        List<String> labels=new ArrayList<>();
        labels.add(heard);
        List<double[]> train=new ArrayList<>();
        int[] target=new int[5];
        for(int i=samples.size()-1;i>=0&&train.size()<5;i--){
            PersonalModel.Example e=samples.get(i);
            if(!heard.equals(e.heard)||cue!=e.context||e.posterior==null)continue;
            if(!labels.contains(e.wanted))labels.add(e.wanted);
            target[train.size()]=labels.indexOf(e.wanted);
            train.add(vector(e.features,e.posterior));
        }
        if(train.isEmpty())return null;
        if(labels.size()==1)return heard;
        double[][] w=new double[labels.size()][DIM];
        // Cross-entropy SGD. Replay from oldest to newest, discount stale examples.
        for(int epoch=0;epoch<14;epoch++)for(int k=train.size()-1;k>=0;k--){
            double[] x=train.get(k),p=scores(w,x);
            for(int c=0;c<p.length;c++){
                double step=0.46*Math.pow(0.82,k)*((c==target[k]?1:0)-p[c]);
                for(int j=0;j<DIM;j++)w[c][j]=0.998*w[c][j]+step*x[j];
            }
        }
        double[] p=scores(w,vector(f,posterior));
        int best=0;
        for(int i=1;i<p.length;i++)if(p[i]>p[best])best=i;
        return p[best]>=0.68?labels.get(best):heard;
    }
}
