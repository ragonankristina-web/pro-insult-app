package ru.brainy.assistant;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.*;
import android.widget.*;
import java.util.*;

final class Phone {
    static final int PICK=20;
    private final MainActivity owner;
    private final SharedPreferences numbers;
    Phone(MainActivity owner){
        this.owner=owner;
        numbers=owner.getSharedPreferences("quick-dial",0);
    }
    void launch(Intent intent){
        try{owner.startActivity(intent);}catch(ActivityNotFoundException|SecurityException e){
            owner.notice("Телефон не может выполнить это действие. Проверьте приложение и разрешения.");
        }
    }
    void share(Intent content,boolean telegram){
        String[] clients=telegram
            ?new String[]{"org.telegram.messenger","org.telegram.messenger.web"}
            :new String[]{"com.vk.im","com.vkontakte.android"};
        for(String packageName:clients){
            Intent target=new Intent(content).setPackage(packageName);
            try{
                owner.startActivity(target);
                return;
            }catch(ActivityNotFoundException|SecurityException ignored){
                // Try the second official client before offering the system chooser.
            }
        }
        new AlertDialog.Builder(owner).setTitle(telegram?"Telegram недоступен":"ВК недоступен")
            .setMessage("Приложение не установлено или не принимает такой формат. Выберите другой способ отправки.")
            .setPositiveButton("Выбрать приложение",(d,w)->launch(Intent.createChooser(content,"Поделиться")))
            .setNegativeButton("Отмена",null).show();
    }
    void contact(){
        try{
            owner.startActivityForResult(new Intent(Intent.ACTION_PICK,ContactsContract.CommonDataKinds.Phone.CONTENT_URI),PICK);
        }catch(Exception e){nameNumber("","");}
    }
    void picked(Uri uri){
        try(Cursor c=owner.getContentResolver().query(uri,new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null)){
            if(c!=null&&c.moveToFirst()){nameNumber(c.getString(0),c.getString(1));return;}
        }catch(Exception ignored){}
        nameNumber("","");
    }
    void nameNumber(String name,String number){
        LinearLayout fields=new LinearLayout(owner);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(42,8,42,8);
        EditText label=new EditText(owner),phone=new EditText(owner);
        label.setHint("Как скажете, например «маме»");label.setText(name);
        phone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);phone.setHint("Номер телефона");phone.setText(number);
        fields.addView(label);fields.addView(phone);
        new AlertDialog.Builder(owner).setTitle("Брэйни, позвони…").setView(fields)
            .setPositiveButton("Сохранить",(d,w)->{
                String key=Speech.normalize(label.getText().toString());
                String value=phone.getText().toString().replaceAll("[ ()-]","");
                if(key.isEmpty()||!value.matches("\\+?[0-9]{3,15}")){owner.notice("Введите имя и номер");return;}
                numbers.edit().putString(key,value).apply();
                owner.notice("Теперь скажите «Брэйни, позвони "+key+"»");
            }).setNegativeButton("Отмена",null).show();
    }
    void contacts(){
        List<String> names=new ArrayList<>(numbers.getAll().keySet());
        Collections.sort(names);
        names.add("Добавить из контактов");names.add("Ввести номер");
        new AlertDialog.Builder(owner).setTitle("Быстрые звонки").setItems(names.toArray(new String[0]),(d,i)->{
            if(i==names.size()-2)contact();
            else if(i==names.size()-1)nameNumber("","");
            else{
                String name=names.get(i);
                new AlertDialog.Builder(owner).setTitle(name).setMessage(numbers.getString(name,""))
                    .setPositiveButton("Набрать",(a,b)->dial(name)).setNeutralButton("Удалить",(a,b)->numbers.edit().remove(name).apply())
                    .setNegativeButton("Отмена",null).show();
            }
        }).show();
    }
    void dial(String target){
        String n=numbers.getString(target,null);
        if(n==null&&target.replace(" ","").matches("\\+?[0-9]{3,15}"))n=target.replace(" ","");
        if(n==null&&!target.isEmpty()){contacts();return;}
        launch(new Intent(Intent.ACTION_DIAL,n==null?null:Uri.fromParts("tel",n,null)));
    }
    void open(String target){
        String key=Speech.normalize(target).replaceFirst("^приложение ","");
        if(key.matches("камеру|камера|фотокамеру")){launch(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));return;}
        if(key.matches("настройки|настройка")){launch(new Intent(Settings.ACTION_SETTINGS));return;}
        if(key.matches("телефон|звонки")){dial("");return;}
        if(key.matches("контакты|контакт")){launch(new Intent(Intent.ACTION_VIEW,ContactsContract.Contacts.CONTENT_URI));return;}
        if(key.matches("фото|галерею|галерея")){launch(new Intent(Intent.ACTION_VIEW,MediaStore.Images.Media.EXTERNAL_CONTENT_URI));return;}
        if(key.matches("телеграмм?|телегу|телеграмму"))key="telegram";
        if(key.matches("вотсап|вацап|ватсап|ватс апп|ватс ап"))key="whatsapp";
        if(key.equals("ютуб"))key="youtube";
        if(key.equals("в контакте")||key.equals("вк"))key="вконтакте";
        PackageManager pm=owner.getPackageManager();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        TreeMap<String,Intent> apps=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<Intent> exact=new ArrayList<>();
        for(ResolveInfo info:pm.queryIntentActivities(launcher,0)){
            ActivityInfo a=info.activityInfo;
            if(!a.exported||a.packageName.equals(owner.getPackageName()))continue;
            String name=info.loadLabel(pm).toString();
            Intent intent=new Intent(launcher).setClassName(a.packageName,a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(Speech.normalize(name).equals(key))exact.add(intent);
            apps.put(apps.containsKey(name)?name+" · "+a.packageName:name,intent);
        }
        if(exact.size()==1){launch(exact.get(0));return;}
        String[] names=apps.keySet().toArray(new String[0]);
        new AlertDialog.Builder(owner).setTitle("Выберите приложение").setItems(names,(d,i)->launch(apps.get(names[i]))).show();
    }
}
