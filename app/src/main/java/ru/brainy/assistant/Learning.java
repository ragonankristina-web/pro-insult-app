package ru.brainy.assistant;

import android.content.Context;
import android.content.SharedPreferences;

/** Both the keyboard and main activity live in the app process. */
final class Learning {
    private final SharedPreferences data;
    private static final String KEY="words.v1";
    Learning(Context context){data=context.getSharedPreferences("personal-speech",Context.MODE_PRIVATE);}
    boolean enabled(){return data.getBoolean("enabled",true);}
    boolean automatic(){return enabled()&&data.getBoolean("automatic",false);}
    void enable(boolean on){data.edit().putBoolean("enabled",on).apply();}
    void autoPreview(boolean on){data.edit().putBoolean("automatic",on).apply();}
    PersonalModel read(){
        String encoded=data.getString(KEY,null);
        if(encoded==null)return new PersonalModel();
        try{return PersonalModel.decode(ProfileStorage.open(encoded));}
        catch(Exception ex){return null;}
    }
    private boolean save(PersonalModel model){
        try{
            data.edit().putString(KEY,ProfileStorage.seal(model.encode())).apply();
            return true;
        }catch(Exception ex){return false;}
    }
    String remember(Utterance.Word word,String value){
        synchronized(Learning.class){
            if(!enabled())return "Обучение выключено";
            if(word==null||!word.canLearn(value))return "Этот пример нельзя запомнить";
            PersonalModel model=read();
            if(model==null)return "Не удалось открыть профиль";
            boolean added=model.learn(word.heard,value,word.features,word.context,word.posterior);
            if(added&&!save(model))return "Не удалось сохранить пример";
            word.saved=true;
            return added?"Пример сохранён на телефоне":"Этот пример уже сохранён";
        }
    }
    boolean forget(PersonalModel.Example sample){
        synchronized(Learning.class){
            PersonalModel model=read();
            if(model==null)return false;
            model.examples.removeIf(e->e.heard.equals(sample.heard)&&e.wanted.equals(sample.wanted)
                &&java.util.Arrays.equals(e.features,sample.features));
            return save(model);
        }
    }
    void clear(){
        synchronized(Learning.class){data.edit().remove(KEY).remove("automatic").apply();}
    }
}
