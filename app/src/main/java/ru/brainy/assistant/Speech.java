package ru.brainy.assistant;

import java.util.*;
import java.util.regex.*;

final class Speech {
    static final String[] PROMPTS={
        "Съешь ещё этих мягких французских булок да выпей чаю с ежевикой.",
        "У входа в цирк этот рыжий щенок в жёлтом шарфе чуть не съел Юлин пирог с яблоками и изюмом.",
        "Этим утром юный Федя съездил в рощу, чтобы услышать пение птиц и шорох ежей под густой ёлкой."
    };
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
    static final class Comparison {
        int substitutions,insertions,deletions;
        final List<String> missed=new ArrayList<>();
        final Map<String,String> suggestions=new LinkedHashMap<>();
        int errors(){return substitutions+insertions+deletions;}
    }
    static Comparison compare(String reference,String recognized){
        String[] original=reference.replaceAll("[.,!?]","").trim().split(" +");
        String[] a=normalize(reference).split(" ");
        String normalized=normalize(recognized);
        String[] b=normalized.isEmpty()?new String[0]:normalized.split(" ");
        int[][] cost=new int[a.length+1][b.length+1];
        for(int i=0;i<=a.length;i++)cost[i][0]=i;
        for(int j=0;j<=b.length;j++)cost[0][j]=j;
        for(int i=1;i<=a.length;i++)for(int j=1;j<=b.length;j++){
            int change=cost[i-1][j-1]+(a[i-1].equals(b[j-1])?0:1);
            cost[i][j]=Math.min(change,1+Math.min(cost[i-1][j],cost[i][j-1]));
        }
        Comparison result=new Comparison();
        int i=a.length,j=b.length;
        while(i>0||j>0){
            if(i>0&&j>0&&a[i-1].equals(b[j-1])){i--;j--;continue;}
            if(i>0&&j>0&&cost[i][j]==cost[i-1][j-1]+1){
                result.substitutions++;
                String wanted=original[--i],heard=b[--j];
                result.missed.add(wanted);
                if(heard.length()>2)result.suggestions.put(heard,wanted);
            }else if(i>0&&cost[i][j]==cost[i-1][j]+1){
                result.deletions++;result.missed.add(original[--i]);
            }else{result.insertions++;j--;}
        }
        Collections.reverse(result.missed);
        return result;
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
