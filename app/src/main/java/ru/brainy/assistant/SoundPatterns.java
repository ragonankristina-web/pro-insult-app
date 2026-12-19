package ru.brainy.assistant;

import java.util.*;

/** Conservative consonant contrasts from confirmed Russian spellings.
 * Only nominates an existing acoustic hypothesis for human review. */
final class SoundPatterns {
    private static final String CONSONANTS="бвгджзйклмнпрстфхцчшщ";
    private static final String VOICED="бвгджз", DEVOICED="пфктшс";
    private static String phone(String word,int pos){
        char ch=word.charAt(pos);
        if(CONSONANTS.indexOf(ch)<0)return null;
        char next=pos+1<word.length()?word.charAt(pos+1):0;
        if(next!=0&&"аоуыэиеёюяь".indexOf(next)<0)return null;
        if(pos>0&&CONSONANTS.indexOf(word.charAt(pos-1))>=0)return null;
        if(next==0||next=='ь'&&pos==word.length()-2){
            int k=VOICED.indexOf(ch);
            if(k>=0)ch=DEVOICED.charAt(k);
        }
        boolean soft="йчщ".indexOf(ch)>=0||("жшц".indexOf(ch)<0&&"иеёюяь".indexOf(next)>=0);
        return String.valueOf(ch)+(soft?"’":"");
    }
    static String contrast(String heard,String wanted){
        if(heard.length()!=wanted.length()||heard.length()<3)return null;
        int pos=-1;
        for(int i=0;i<heard.length();i++)if(heard.charAt(i)!=wanted.charAt(i)){
            if(pos>=0)return null;
            pos=i;
        }
        if(pos<0)return null;
        String a=phone(heard,pos),b=phone(wanted,pos);
        return a==null||b==null||a.equals(b)?null:a+" → "+b;
    }

    private final Map<String,Set<String>> examples=new TreeMap<>();
    private final Set<String> seen=new HashSet<>();
    SoundPatterns(List<PersonalModel.Example> memory){
        // The latest explicit decision for a word overrides its previous contribution.
        for(int i=memory.size()-1;i>=0;i--){
            PersonalModel.Example e=memory.get(i);
            if(!seen.add(e.heard))continue;
            String key=contrast(e.heard,e.wanted);
            if(key!=null)examples.computeIfAbsent(key,k->new HashSet<>()).add(e.heard);
        }
        examples.entrySet().removeIf(entry->entry.getValue().size()<2);
    }
    Set<String> active(){return Collections.unmodifiableSet(examples.keySet());}
    PersonalModel.Match suggest(String heard,List<String> options,int context){
        if(examples.isEmpty()||seen.contains(heard)||(context&7)==5||!PersonalModel.eligible(heard))return null;
        String found=null;
        for(String candidate:options){
            if(!PersonalModel.eligible(candidate))continue;
            String key=contrast(heard,candidate);
            if(key==null||!examples.containsKey(key))continue;
            if(found!=null&&!candidate.equals(found))return null;
            found=candidate;
        }
        return found==null?null:new PersonalModel.Match(found,false,true);
    }
}
