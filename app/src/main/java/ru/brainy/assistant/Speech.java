package ru.brainy.assistant;

import java.util.*;
import java.util.regex.*;

final class Speech {
    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^а-яa-z0-9+]+", " ").trim();
    }
    static String command(String input) {
        return normalize(input).replaceFirst("^(?:брэйни|брейни|брени|брейне|брэйне|брайни|брей ни|брейн|брони|бренди|брейну) +", "")
            .replaceFirst("^пожалуйста +","").replaceFirst(" пожалуйста$","");
    }
    static String correct(String input, Map<String,?> dict) {
        if (dict.isEmpty()) return input.trim();
        ArrayList<String> keys = new ArrayList<>(dict.keySet());
        keys.sort((a,b)->Integer.compare(b.length(),a.length()));
        StringJoiner choices = new StringJoiner("|");
        for (String key : keys) if (!key.isEmpty()) choices.add(Pattern.quote(key));
        if (choices.length()==0) return input;
        Matcher m = Pattern.compile("(?<![\\p{L}\\p{N}])(?:"+choices+")(?![\\p{L}\\p{N}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(input);
        StringBuffer result = new StringBuffer();
        while (m.find()) {
            String key = m.group().toLowerCase(Locale.ROOT);
            m.appendReplacement(result,Matcher.quoteReplacement(String.valueOf(dict.get(key))));
        }
        m.appendTail(result);
        return result.toString().trim();
    }
    static int errors(String reference,String recognized) {
        String[] a = normalize(reference).split(" ");
        String[] b = normalize(recognized).isEmpty()?new String[0]:normalize(recognized).split(" ");
        int[] row = new int[b.length+1];
        for (int i=0;i<row.length;i++) row[i]=i;
        for (String word:a) {
            int diagonal=row[0]++;
            for(int i=1;i<row.length;i++){
                int old=row[i];
                row[i]=Math.min(Math.min(row[i-1],old)+1,diagonal+(word.equals(b[i-1])?0:1));
                diagonal=old;
            }
        }
        return row[b.length];
    }
    // Normalized autocorrelation of voiced 40 ms frames, downsampled to 8 kHz.
    static int pitch(short[] samples,int n) {
        ArrayList<Integer> estimates=new ArrayList<>();
        double[] x=new double[320];
        for(int start=0; start+640<=n; start+=640){
            double sum=0;
            for(int k=0;k<x.length;k++){
                x[k]=(samples[start+2*k]+samples[start+2*k+1])*0.5;
                sum+=x[k];
            }
            double energy=0;
            for(int k=0;k<x.length;k++){x[k]-=sum/x.length;energy+=x[k]*x[k];}
            if(energy<320*120*120)continue;
            double best=0.64;
            int period=0;
            for(int lag=24;lag<=106;lag++){
                double xy=0,xx=0,yy=0;
                for(int k=lag;k<x.length;k++){
                    xy+=x[k]*x[k-lag];xx+=x[k]*x[k];yy+=x[k-lag]*x[k-lag];
                }
                double corr=xy/Math.sqrt(xx*yy+1)-lag*0.0007;
                if(corr>best){best=corr;period=lag;}
            }
            if(period!=0)estimates.add(Math.round(8000f/period));
        }
        Collections.sort(estimates);
        return estimates.size()<5?0:estimates.get(estimates.size()/2);
    }
}
