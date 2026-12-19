package ru.brainy.delivery;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public final class DeliveryActivity extends Activity {
    private static final String ASSISTANT="ru.brainy.assistant";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Vault vault;
    private LinearLayout body;
    private TextView status;
    private boolean telegram,video,busy,sending;
    private String text,alias;
    private Uri media;
    private int requestId;
    private boolean setup;
    private long confirmedId;
    private int dp(int size){return Math.round(getResources().getDisplayMetrics().density*size);}
    private String network(){return telegram?"Telegram":"ВК";}
    private SharedPreferences contacts(){return getSharedPreferences("contacts."+network(),MODE_PRIVATE);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(!ASSISTANT.equals(getCallingPackage())||
            getPackageManager().checkSignatures(ASSISTANT,getPackageName())!=PackageManager.SIGNATURE_MATCH){
            finish();return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        vault=new Vault(this);
        Intent intent=getIntent();
        text=intent.getStringExtra(Intent.EXTRA_TEXT);
        alias=intent.getStringExtra("alias");
        media=intent.getParcelableExtra(Intent.EXTRA_STREAM);
        video="video/mp4".equals(intent.getType());
        if(media!=null && (!"content".equals(media.getScheme())||!"ru.brainy.assistant.files".equals(media.getAuthority())
            ||(!video&&!"audio/mp4".equals(intent.getType())))){finish();return;}
        setup=media==null&&(text==null||text.trim().isEmpty());
        telegram=media!=null||intent.getBooleanExtra("telegram",true);
        requestId=new java.security.SecureRandom().nextInt(Integer.MAX_VALUE-1)+1;
        if(state!=null&&state.getLong("confirmed",0)>0){
            telegram=state.getBoolean("network");
            confirmed(state.getLong("confirmed"),state.getString("peer",""));return;
        }
        if(state!=null&&state.getBoolean("pending")){
            page("Проверьте переписку");
            label("Окно закрылось во время отправки. Сервис мог принять сообщение. Уточните результат перед повтором.",18);
            button("Вернуться",this::finish);return;
        }
        if(!setup && intent.hasExtra("telegram") && vault.configured(network()))choose(telegram);
        else menu();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putBoolean("pending",sending);
        out.putLong("confirmed",confirmedId);out.putBoolean("network",telegram);
        out.putString("peer",confirmedPeer);
    }
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
    @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
    private void page(String title){
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xfffaf8fd);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(26),dp(20),dp(16));scroll.addView(body);setContentView(scroll);
        label(title,27);status=label("",16);status.setVisibility(View.GONE);
    }
    private void add(View v){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);body.addView(v,p);
    }
    private TextView label(String words,int size){
        TextView view=new TextView(this);view.setText(words);view.setTextColor(0xff302044);
        view.setTextSize(size);add(view);return view;
    }
    private void button(String title,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(17);
        b.setMinHeight(dp(56));b.setTextColor(0xffffffff);b.setPadding(dp(12),dp(10),dp(12),dp(10));
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff593888);bg.setCornerRadius(dp(18));b.setBackground(bg);
        b.setOnClickListener(v->{if(!busy)run.run();});add(b);
    }
    private void note(String message){
        status.setVisibility(View.VISIBLE);status.setText(message);status.announceForAccessibility(message);
        ((ScrollView)body.getParent()).scrollTo(0,0);
    }
    private <T> void perform(String progress,Callable<T> task,Consumer<T> success){
        busy=true;note(progress);
        for(int i=0;i<body.getChildCount();i++)body.getChildAt(i).setEnabled(false);
        worker.execute(()->{
            try{
                T result=task.call();
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;sending=false;success.accept(result);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;
                    boolean unknown=sending&&!(e instanceof Api.Rejected);
                    sending=false;
                    if(unknown){
                        page("Статус неизвестен");
                        label("Не получили подтверждение от "+network()+". Перед повтором проверьте чат. Автоматического повтора не будет.",18);
                        button("К черновику",this::finish);return;
                    }
                    for(int i=0;i<body.getChildCount();i++)body.getChildAt(i).setEnabled(true);
                    note(e instanceof Api.Rejected?e.getMessage():"Не удалось подключиться. Проверьте сеть и настройки.");
                });
            }
        });
    }
    private Api api()throws Exception{return new Api(vault.read(network()),Api::https);}
    private void menu(){
        page(setup?"Подключения":"Отправка с подтверждением");
        if(!setup){
            if(alias!=null&&!alias.isEmpty())label("Вы сказали «"+alias+"». Проверьте адресата перед отправкой.",17);
            label(media==null?text:video?"Видеокружок с озвучкой":"Голосовое сообщение",20);
        }
        label("Отправитель в Telegram — ваш бот. Получатель должен сначала написать этому боту.",17);
        button("Telegram",()->choose(true));
        if(media==null){
            label("ВКонтакте текст отправит ваше сообщество пользователю из его диалогов.",17);
            button("ВКонтакте",()->choose(false));
        }
        button(setup?"Закрыть":"К черновику",this::finish);
    }
    private void choose(boolean useTelegram){
        telegram=useTelegram;
        if(!vault.configured(network())){connect();return;}
        if(!setup){
            if(hasAlias()){
                long id=contacts().getLong("alias."+alias,0);
                String name=contacts().getString(Long.toString(id),null);
                if(id>0&&name!=null){confirm(new Api.Peer(id,name));return;}
            }
            pick();return;
        }
        page(network());
        label("Подключение настроено на этом телефоне.",18);
        button("Проверить подключение",()->perform("Проверяю…",()->api().verify(telegram),name->{choose(telegram);note("Подключено · "+name);}));
        button("Удалить подключение",()->new AlertDialog.Builder(this).setTitle("Отключить "+network()+"?")
            .setMessage("Ключ и адресаты этого подключения будут удалены с телефона.")
            .setPositiveButton("Отключить",(d,w)->{vault.clear(network());contacts().edit().clear().apply();menu();})
            .setNegativeButton("Отмена",null).show());
        button("Назад",this::menu);
    }
    private void connect(){
        page("Подключить "+network());
        label(telegram?"Создайте отдельного бота у @BotFather. Вставьте токен только здесь. Остановите другие программы, работающие с этим ботом.":
            "Вставьте ключ своего сообщества ВК с доступом к сообщениям. В сообществе должны быть включены сообщения.",17);
        EditText token=new EditText(this);
        token.setHint(telegram?"Токен бота":"Ключ сообщества");
        token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setSaveEnabled(false);token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        add(token);
        button("Проверить и сохранить",()->{
            String value=token.getText().toString().trim();
            if(value.isEmpty()){note("Введите ключ");return;}
            if(value.length()>1024||value.contains(" ")){note("Проверьте ключ");return;}
            token.setText("");
            perform("Проверяю доступ…",()->{
                String name=new Api(value,Api::https).verify(telegram);
                if(!contacts().edit().clear().commit())throw new IOException();
                vault.save(network(),value);
                return name;
            },name->{choose(telegram);note("Подключено · "+name);});
        });
        button("Назад",this::menu);
    }
    private boolean hasAlias(){
        return alias!=null && !alias.isEmpty() && getIntent().getBooleanExtra("telegram",true)==telegram;
    }
    private void pick(){
        page("Кому отправить в "+network()+"?");
        if(hasAlias())label("Вы сказали «"+alias+"».",18);
        label(telegram?"Попросите человека написать вашему боту, затем обновите список.":"Выберите собеседника из диалогов сообщества.",17);
        button("Обновить список",()->perform("Загружаю адресатов…",()->{
            Api client=api();
            List<Api.Peer> peers=client.recent(telegram,contacts().getLong("offset",0));
            SharedPreferences.Editor edit=contacts().edit();
            if(!telegram)for(String key:contacts().getAll().keySet()){
                if(!key.startsWith("alias."))edit.remove(key);
            }
            for(Api.Peer peer:peers)edit.putString(Long.toString(peer.id),peer.name);
            if(!edit.putLong("offset",client.nextOffset).commit())throw new IOException();
            return peers.size();
        },count->{
            pick();
            if(count==0)note("Новых диалогов пока нет.");
        }));
        button("Назад",this::menu);
        List<Api.Peer> known=new ArrayList<>();
        for(Map.Entry<String,?> entry:contacts().getAll().entrySet()){
            if(entry.getKey().matches("[0-9]+"))known.add(new Api.Peer(Long.parseLong(entry.getKey()),String.valueOf(entry.getValue())));
        }
        known.sort(Comparator.comparing(p->p.name,String.CASE_INSENSITIVE_ORDER));
        for(Api.Peer peer:known)button(peer.label(),()->confirm(peer));
    }
    private void confirm(Api.Peer peer){
        page("Проверьте сообщение");
        label(telegram?"От имени бота Telegram":"От имени сообщества ВК",17);
        label(peer.label(),22);
        label(media==null?text:video?"Видеокружок с озвучкой":"Голосовое сообщение",20);
        CheckBox remember=new CheckBox(this);
        if(hasAlias()){
            remember.setText("Запомнить этого получателя для команды «"+alias+"»");
            remember.setTextSize(17);remember.setMinHeight(dp(52));
            remember.setChecked(contacts().getLong("alias."+alias,0)==peer.id);
            add(remember);
        }
        button("Отправить",()->{
            sending=true;
            perform("Отправляю…",()->{
                byte[] content=null;
                if(media!=null){
                    try(InputStream input=getContentResolver().openInputStream(media)){
                        if(input==null)throw new IOException();
                        content=Api.read(input,20_000_000);
                    }catch(IOException|SecurityException ex){throw new Api.Rejected("Не удалось открыть файл. Создайте запись заново.");}
                }
                return api().send(telegram,peer.id,text,content,video,requestId);
            },id->{
                if(hasAlias()){
                    String key="alias."+alias;
                    if(remember.isChecked())contacts().edit().putLong(key,peer.id).apply();
                    else contacts().edit().remove(key).apply();
                }
                confirmed(id,peer.label());
            });
        });
        button("Изменить получателя",this::pick);
        button("К черновику",this::finish);
    }
    private String confirmedPeer="";
    private void confirmed(long id,String peer){
        confirmedId=id;confirmedPeer=peer;
        setResult(RESULT_OK,new Intent().putExtra("messageId",id).putExtra("service",network()));
        page("Сообщение отправлено");
        label(peer,21);label(network()+" подтвердил приём сообщения № "+id+".",17);
        button("Готово",this::finish);
    }
}
