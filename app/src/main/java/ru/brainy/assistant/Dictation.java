package ru.brainy.assistant;

import java.util.*;

final class Dictation {
    private final List<String> words=new ArrayList<>();
    private List<String> previous;
    private final List<Integer> source=new ArrayList<>();
    private List<Integer> oldSource;
    private int index,oldIndex;
    Dictation(String input){
        words.addAll(split(input));
        for(int i=0;i<words.size();i++)source.add(i);
    }
    int original(){return source.get(index);}
    int originAt(int i){return source.get(i);}
    String wordAt(int i){return words.get(i);}
    private static List<String> split(String text){
        return text.trim().isEmpty()?Collections.emptyList():Arrays.asList(text.trim().split("\\s+"));
    }
    String text(){return String.join(" ",words);}
    int size(){return words.size();}
    int index(){return index;}
    int offset(){
        int offset=0;
        for(int i=0;i<index;i++)offset+=words.get(i).length()+1;
        return offset;
    }
    String current(){return words.get(index);}
    void select(int i){if(i>=0&&i<size())index=i;}
    void replace(String value){
        List<String> replacement=split(value);
        if(replacement.isEmpty()&&size()==1)return;
        previous=new ArrayList<>(words);oldIndex=index;oldSource=new ArrayList<>(source);
        int origin=source.remove(index);
        for(int i=0;i<replacement.size();i++)source.add(index+i,replacement.size()==1?origin:-1);
        words.remove(index);words.addAll(index,replacement);
        index=Math.min(size()-1,index);
    }
    boolean canUndo(){return previous!=null;}
    void undo(){
        if(previous==null)return;
        words.clear();words.addAll(previous);index=oldIndex;previous=null;
        source.clear();source.addAll(oldSource);oldSource=null;
    }
    static String spaced(String text,CharSequence before,CharSequence after){
        if(before!=null&&before.length()>0){
            char last=before.charAt(before.length()-1);
            if(!Character.isWhitespace(last)&&"([«".indexOf(last)<0)text=" "+text;
        }
        if(after!=null&&after.length()>0&&Character.isLetterOrDigit(after.charAt(0)))text+=" ";
        return text;
    }
}
