package ru.brainy.assistant;

import java.util.*;
import org.json.*;

/** One transient dictation. The only persisted data is a confirmed word example. */
final class Utterance {
    static final class Word {
        final String heard;
        final byte[] features;
        final byte[] posterior;
        final PersonalModel.Match match;
        boolean saved;
        final int context;
        Word(String heard,byte[] features,PersonalModel model,int context,SoundPatterns sounds,List<String> options){
            this(heard,features,model,context,sounds,options,null);
        }
        Word(String heard,byte[] features,PersonalModel model,int context,SoundPatterns sounds,List<String> options,byte[] posterior){
            this.posterior=posterior;
            this.context=context;
            this.heard=heard;this.features=features;
            PersonalModel.Match exact=model.predict(heard,features,context,posterior);
            this.match=exact!=null?exact:sounds.suggest(heard,options,context);
        }
        boolean canLearn(String value){
            String corrected=PersonalModel.token(value);
            return !saved&&PersonalModel.eligible(corrected)&&(!heard.equals(corrected)||match!=null);
        }
        String label(String value){
            String corrected=PersonalModel.token(value);
            return heard.equals(corrected)?"Оставить «"+heard+"»":heard+" → "+corrected;
        }
    }

    static final class Timings {
        final List<int[]> spans=new ArrayList<>();
        final List<String> tokens=new ArrayList<>();
        final List<List<String>> options=new ArrayList<>();
        final List<byte[]> evidence=new ArrayList<>();
        String append(JSONObject response){
            JSONArray alternatives=response.optJSONArray("alternatives");
            if(alternatives!=null&&alternatives.optJSONObject(0)!=null)response=alternatives.optJSONObject(0);
            String text=response.optString("text","").trim();
            if(text.isEmpty())return "";
            JSONArray times=response.optJSONArray("result");
            String[] words=text.split("\\s+");
            for(int i=0;i<words.length;i++){
                String word=words[i];
                tokens.add(word);
                List<String> candidates=new ArrayList<>();options.add(candidates);
                JSONObject time=times==null?null:times.optJSONObject(i);
                if(time==null||!word.equals(time.optString("word"))){spans.add(null);continue;}
                int start=(int)Math.round(time.optDouble("start",-1)*16000);
                int end=(int)Math.round(time.optDouble("end",-1)*16000);
                spans.add(new int[]{start,end});
                if(alternatives==null)continue;
                for(int n=1;n<Math.min(4,alternatives.length());n++){
                    JSONObject other=alternatives.optJSONObject(n);
                    if(other==null)continue;
                    JSONArray alt=other.optJSONArray("result");
                    if(alt==null||alt.length()!=words.length)continue;
                    JSONObject item=alt.optJSONObject(i);
                    if(item==null)continue;
                    String alternative=item.optString("word","");
                    if(word.equals(alternative))continue;
                    int left=(int)Math.round(item.optDouble("start",-1)*16000);
                    int right=(int)Math.round(item.optDouble("end",-1)*16000);
                    int overlap=Math.min(end,right)-Math.max(start,left);
                    if(left>=0&&overlap>0&&overlap>=0.75*Math.max(right-left,end-start))candidates.add(alternative);
                }
            }
            return text;
        }
        // Retain time-aligned Vosk alternatives only for the same word in the same slot.
        void inheritOptions(Timings live){
            if(!tokens.equals(live.tokens))return;
            for(int i=0;i<tokens.size();i++){
                int[] a=spans.get(i),b=live.spans.get(i);
                if(a==null||b==null||live.options.get(i).isEmpty())continue;
                int overlap=Math.min(a[1],b[1])-Math.max(a[0],b[0]);
                if(overlap>0&&overlap>=0.60*Math.max(a[1]-a[0],b[1]-b[0]))
                    options.get(i).addAll(live.options.get(i));
            }
        }
        Utterance analyse(short[] pcm,int count,PersonalModel model){
            Acoustics extractor=new Acoustics();
            SoundPatterns sounds=new SoundPatterns(model.examples);
            Word[] words=new Word[tokens.size()];
            for(int i=0;i<words.length;i++){
                int[] span=spans.get(i);
                String token=tokens.get(i);
                if(span==null||span[0]<0||span[1]>count+480||!PersonalModel.eligible(token))continue;
                byte[] f=extractor.extract(pcm,span[0],Math.min(span[1],count));
                if(f!=null)words[i]=new Word(token,f,model,
                    PersonalModel.cue(i==0?"":tokens.get(i-1),i==words.length-1),sounds,options.get(i),
                    i<evidence.size()?evidence.get(i):null);
            }
            return new Utterance(words);
        }
    }

    final Word[] words;
    private String[] preview;
    Utterance(Word[] words){this.words=words;}
    Word at(int index){return index>=0&&index<words.length?words[index]:null;}
    int firstMatch(){
        for(int i=0;i<words.length;i++)if(words[i]!=null&&words[i].match!=null)return i;
        return -1;
    }
    boolean usable(){for(Word w:words)if(w!=null)return true;return false;}
    boolean samePositions(String text){
        String[] parts=split(text);
        if(preview==null||preview.length!=words.length||parts.length!=words.length)return false;
        boolean[] valid=aligned(parts);
        int changes=0;
        for(int i=0;i<words.length;i++){
            if(words[i]!=null&&!valid[i])return false;
            if(!PersonalModel.token(parts[i]).equals(PersonalModel.token(preview[i])))changes++;
        }
        return changes<=1;
    }

    // A fixed dictionary takes precedence. Do not assign recordings to shifted words.
    String prepare(String baseline,boolean automatic){
        String[] parts=split(baseline);
        boolean modified=false;
        for(int i=0;i<words.length;i++){
            Word w=words[i];
            if(w==null)continue;
            if(parts.length!=words.length||!parts[i].equals(w.heard)){words[i]=null;continue;}
            if(automatic&&w.match!=null&&w.match.strong){parts[i]=w.match.word;modified=true;}
        }
        preview=parts;
        return modified?String.join(" ",parts):baseline;
    }
    // Keep only unambiguous single word substitutions in free-form editor text.
    // Shifts or ambiguous repeated tokens can associate a spelling with the wrong audio.
    boolean[] aligned(String[] edited){
        boolean[] valid=new boolean[words.length];
        int n=words.length;
        if(preview==null||preview.length!=n||n!=edited.length||n>250)return valid;
        String[] before=new String[n],after=new String[n];
        for(int i=0;i<n;i++){
            before[i]=PersonalModel.token(preview[i]);after[i]=PersonalModel.token(edited[i]);
        }
        int[][] forward=distances(before,after,false),back=distances(before,after,true);
        for(int i=0;i<n;i++){
            if(words[i]==null)continue;
            boolean shifted=false;
            for(int j=0;j<=n&&!shifted;j++){
                int cost=forward[i][j];
                if(cost+1+back[n-i-1][n-j]==forward[n][n])shifted=true;
                if(j!=i&&j<n&&cost+(before[i].equals(after[j])?0:1)+back[n-i-1][n-j-1]==forward[n][n])shifted=true;
            }
            valid[i]=!shifted;
        }
        return valid;
    }
    private static int[][] distances(String[] a,String[] b,boolean reverse){
        int n=a.length;
        int[][] d=new int[n+1][n+1];
        for(int i=0;i<=n;i++){d[i][0]=i;d[0][i]=i;}
        for(int i=1;i<=n;i++)for(int j=1;j<=n;j++){
            int change=a[reverse?n-i:i-1].equals(b[reverse?n-j:j-1])?0:1;
            d[i][j]=Math.min(d[i-1][j-1]+change,Math.min(d[i-1][j],d[i][j-1])+1);
        }
        return d;
    }
    static String[] split(String text){
        return text.trim().isEmpty()?new String[0]:text.trim().split("\\s+");
    }
}
