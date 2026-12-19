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
    private boolean openClient(Intent content,ChatApp app){
        for(String packageName:app.packages){
            Intent target=new Intent(content).setPackage(packageName);
            try{
                owner.startActivity(target);
                return true;
            }catch(ActivityNotFoundException|SecurityException ignored){
                // Try the second official client before offering the system chooser.
            }
        }
        return false;
    }
    void share(Intent content,ChatApp app){
        if(openClient(content,app)){
            owner.handedOff(app.label);
            return;
        }
        new AlertDialog.Builder(owner).setTitle("Не удалось открыть "+app.label)
            .setMessage("Приложение не установлено или не принимает такой формат. Выберите другой способ отправки.")
            .setPositiveButton("Выбрать приложение",(d,w)->launch(Intent.createChooser(content,"Поделиться")))
            .setNegativeButton("Отмена",null).show();
    }
    String telegramAddress(String name){
        return owner.getSharedPreferences("telegram-names",0).getString(name,"");
    }
    void telegramChat(String address,String text){
        Uri.Builder uri=new Uri.Builder().scheme("tg").authority("resolve");
        if(address.startsWith("+"))uri.appendQueryParameter("phone",address.substring(1));
        else uri.appendQueryParameter("domain",address.substring(1));
        Intent view=new Intent(Intent.ACTION_VIEW,uri.appendQueryParameter("text",text).build());
        if(openClient(view,ChatApp.TELEGRAM))owner.handedOff("Telegram");
        else owner.notice("Не удалось открыть Telegram. Выберите другой способ отправки.");
    }
    void addressDialog(String alias,Runnable refresh){
        LinearLayout form=new LinearLayout(owner);
        form.setOrientation(LinearLayout.VERTICAL);form.setPadding(42,8,42,8);
        EditText name=new EditText(owner),address=new EditText(owner);
        name.setHint("Как скажете, например «маме»");name.setText(alias);
        address.setHint("@имя или +номер с кодом страны");
        address.setText(telegramAddress(alias));
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        form.addView(name);form.addView(address);
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle("Адресат в Telegram").setView(form)
            .setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String key=Speech.normalize(name.getText().toString());
            String value=address.getText().toString().trim().replaceAll("[ ()-]","");
            if(key.isEmpty()){name.setError("Введите имя");return;}
            if(!value.matches("@[A-Za-z][A-Za-z0-9_]{3,31}|\\+[1-9][0-9]{6,14}")){
                address.setError("Укажите @username или номер в формате +7…");return;
            }
            owner.getSharedPreferences("telegram-names",0).edit().putString(key,value).apply();
            dialog.dismiss();refresh.run();
        });
    }
    void addresses(){
        SharedPreferences store=owner.getSharedPreferences("telegram-names",0);
        ArrayList<String> keys=new ArrayList<>(store.getAll().keySet());
        Collections.sort(keys);
        String[] options=new String[keys.size()+1];
        options[0]="Добавить адресата";
        for(int i=0;i<keys.size();i++)options[i+1]=keys.get(i)+" · "+telegramAddress(keys.get(i));
        new AlertDialog.Builder(owner).setTitle("Адресаты Telegram").setItems(options,(dialog,i)->{
            if(i==0){addressDialog("",this::addresses);return;}
            String key=keys.get(i-1);
            new AlertDialog.Builder(owner).setTitle(options[i])
                .setPositiveButton("Изменить",(d,w)->addressDialog(key,this::addresses))
                .setNeutralButton("Удалить",(d,w)->{store.edit().remove(key).apply();addresses();})
                .setNegativeButton("Отмена",null).show();
        }).show();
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
    void openChatApp(ChatApp app){
        for(String id:app.packages){
            Intent open=owner.getPackageManager().getLaunchIntentForPackage(id);
            if(open!=null){launch(open);return;}
        }
        owner.notice("Не удалось найти "+app.label+" на телефоне.");
    }
    void open(String target){
        String key=Speech.normalize(target).replaceFirst("^приложение ","");
        ChatApp chat=ChatApp.spoken(key);
        if(chat!=null){openChatApp(chat);return;}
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
