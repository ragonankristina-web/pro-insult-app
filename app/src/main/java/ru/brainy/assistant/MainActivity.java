package ru.brainy.assistant;

import android.Manifest;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import static ru.brainy.assistant.Speech.PROMPTS;

public class MainActivity extends Activity {
    private static final int PLUM=0xff58368b, INK=0xff2a1c42, SOFT=0xffefe8fb, WHITE=0xffffffff;
    private static final int COMMAND=1, MESSAGE=2, VIDEO=3, SAMPLE=4, PRACTICE=5;
    private String practicePhrase="Передай привет бабушке";
    private static final String SETUP="pangrams_v2";
    private static final int READING=-4;
    private static final int DELIVERY=52;
    private static final int OLD_VOICE=53;
    private static final int OVERLAY=54,NOTIFICATIONS=55;
    private boolean returningFromOverlay;
    private static final String DELIVERY_PACKAGE="ru.brainy.delivery";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private EditText message;
    private TextView status;
    private Button record;
    private Phone phone;
    private Voice voice;
    private Listener listener;
    private Learning learning;
    private Utterance source;
    private NeuralAsr.Result comparison;
    private SharedPreferences dictionary,profile,typing;
    private int requesting,mode,sample;
    private RoundVideo camera;
    private File clip;
    private TextureView viewfinder;
    private boolean foreground,busy,ignoreResult;
    private String draft="";
    private MessageRoute route;
    private MessageRoute recordingRoute;
    private String pendingHandoff;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout.LayoutParams lp(int width,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,height);p.bottomMargin=dp(10);return p;
    }
    private TextView label(String words,int size,boolean bold){
        TextView t=new TextView(this);t.setText(words);t.setTextColor(INK);t.setTextSize(size);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    private Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(17);
        b.setGravity(hand()==KeyboardLayout.BOTH?Gravity.CENTER:Gravity.CENTER_VERTICAL|
            (hand()==KeyboardLayout.LEFT?Gravity.LEFT:Gravity.RIGHT));
        b.setPadding(dp(16),dp(10),dp(16),dp(10));b.setTextColor(primary?WHITE:PLUM);
        b.setMinimumHeight(dp(hand()==KeyboardLayout.BOTH?56:64));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x338060bb),shape(primary?PLUM:SOFT,19),null));
        b.setOnClickListener(v->{if(!busy)action.run();});return b;
    }
    private void add(View v){body.addView(v,lp(-1,-2));}
    private void row(View first,View last){
        LinearLayout line=new LinearLayout(this);
        LinearLayout.LayoutParams p=lp(0,-1);p.weight=1;p.bottomMargin=0;p.setMarginEnd(dp(5));
        boolean right=hand()==KeyboardLayout.RIGHT;
        line.addView(right?last:first,p);p=new LinearLayout.LayoutParams(p);p.setMarginEnd(0);p.setMarginStart(dp(5));line.addView(right?first:last,p);add(line);
    }
    private void page(String title){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;
        });
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(20),dp(20),dp(18));scroll.addView(body);setContentView(scroll);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView avatar=new ImageView(this);avatar.setImageResource(R.drawable.brainy);head.addView(avatar,dp(72),dp(80));
        TextView name=label(title,29,true);name.setPadding(dp(12),0,0,0);head.addView(name);add(head);
        status=label("",16,false);status.setTextColor(PLUM);status.setVisibility(View.GONE);add(status);
    }
    void notice(String text){status.setText(text);status.setVisibility(View.VISIBLE);status.announceForAccessibility(text);}
    void progress(boolean lock,String text){busy=lock;notice(text);}
    void timeout(String id){handler.postDelayed(()->voice.timeout(id),45000);}
    private void home(){
        mode=0;message=null;page("Брэйни");
        if(!profile.getBoolean(SETUP,false))
            add(button("Настроить мой голос",false,this::resumeSetup));
        add(button("Сказать команду",true,()->request(COMMAND)));
        add(label("«Брэйни, напиши маме в Макс»",17,false));
        add(button("Плавающий Брэйни",false,this::floatingOptions));
        add(label("Сообщение",22,true));
        row(button("Диктовать",false,()->newRecording(MESSAGE,null)),button("Кружок",false,()->newRecording(VIDEO,null)));
        add(button(draft.isEmpty()?"Написать текст":"Продолжить сообщение",false,()->editor(true)));
        add(button("Клавиатура · "+KeyboardLayout.HANDS[hand()],false,this::keyboardSettings));
        add(button("Открыть мессенджер",false,()->{
            ChatApp[] apps=ChatApp.values();
            String[] labels=new String[apps.length];
            for(int i=0;i<apps.length;i++)labels[i]=apps[i].label;
            new AlertDialog.Builder(this).setTitle("Открыть приложение").setItems(labels,(d,i)->phone.openChatApp(apps[i])).show();
        }));
        add(button("Адресаты Telegram",false,phone::addresses));
        add(button("Настроить отправку с подтверждением",false,()->openDelivery(new Intent())));
        add(label("Телефон",22,true));
        row(button("Приложения",false,()->phone.open("")),button("Звонки",false,phone::contacts));
        add(button("Мой голос и словарь",false,this::settings));
        add(button("Как Брэйни меня понимает",false,this::learningSettings));
        add(button("Обычный виджет на главный экран",false,()->{
            AppWidgetManager manager=getSystemService(AppWidgetManager.class);
            if(!manager.isRequestPinAppWidgetSupported()||!manager.requestPinAppWidget(new ComponentName(this,HomeWidget.class),null,null))
                notice("Удерживайте пустое место на главном экране и выберите «Виджеты» → «Брэйни».");
        }));
    }
    private void floatingOptions(){
        boolean on=FloatingBrainy.running()&&android.provider.Settings.canDrawOverlays(this);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Плавающий Брэйни")
            .setMessage("Перетащите персонажа в удобное место. Нажатие откроет помощника. Микрофон сам не включится.\n\n"+
                "Кнопка видна на главном экране и поверх других приложений, кроме тех, где Android запрещает показ. В самом Брэйни она скрыта.")
            .setNegativeButton("Закрыть",null);
        if(on)dialog.setPositiveButton("Убрать с экрана",(d,w)->{
            stopService(new Intent(this,FloatingBrainy.class));notice("Плавающий Брэйни выключен.");
        });
        else dialog.setPositiveButton("Включить",(d,w)->{
            if(android.provider.Settings.canDrawOverlays(this)){enableFloating();return;}
            try{
                returningFromOverlay=true;
                startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())),OVERLAY);
            }catch(RuntimeException unavailable){
                returningFromOverlay=false;
                notice("Разрешите показ поверх других приложений в настройках Android или добавьте обычный виджет.");
            }
        });
        dialog.show();
    }
    private void enableFloating(){
        if(!android.provider.Settings.canDrawOverlays(this)){
            notice("Нет разрешения. В разделе «Поверх других приложений» выберите Брэйни и разрешите показ.");return;
        }
        try{
            startForegroundService(new Intent(this,FloatingBrainy.class));
            notice("Вернитесь на главный экран телефона. Перетащите Брэйни в удобное место.");
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                &&!profile.getBoolean("askedNotifications",false)){
                profile.edit().putBoolean("askedNotifications",true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATIONS);
            }
        }catch(RuntimeException e){notice("Не удалось включить кнопку. Проверьте разрешение или используйте обычный виджет.");}
    }
    private void newRecording(int kind,MessageRoute requested){
        recordingRoute=requested;
        request(kind);
    }
    private int hand(){return KeyboardLayout.hand(typing.getInt(KeyboardLayout.HAND,0));}
    private void chooseHand(Runnable refresh){
        new AlertDialog.Builder(this).setTitle("Как удобнее управлять?")
            .setSingleChoiceItems(KeyboardLayout.HANDS,hand(),(d,i)->{
                typing.edit().putInt(KeyboardLayout.HAND,i).apply();d.dismiss();refresh.run();
            }).setNegativeButton("Отмена",null).show();
    }
    private void editPhrase(int i){
        String key="phrase."+i;
        EditText text=new EditText(this);
        text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        text.setSingleLine(true);text.setText(typing.getString(key,KeyboardLayout.PHRASES[i]));
        text.selectAll();
        new AlertDialog.Builder(this).setTitle("Быстрый ответ").setView(text)
            .setPositiveButton("Сохранить",(d,w)->{
                String phrase=text.getText().toString().trim();
                if(!phrase.isEmpty())typing.edit().putString(key,phrase).apply();
                phrases();
            }).setNeutralButton("Сбросить",(d,w)->{typing.edit().remove(key).apply();phrases();})
            .setNegativeButton("Отмена",null).show();
    }
    private void phrases(){
        String[] list=KeyboardLayout.PHRASES.clone();
        for(int i=0;i<list.length;i++)list[i]=typing.getString("phrase."+i,list[i]);
        new AlertDialog.Builder(this).setTitle("Выберите ответ для изменения")
            .setItems(list,(d,i)->editPhrase(i)).setNegativeButton("Готово",null).show();
    }
    private void keyboardSettings(){
        mode=-5;message=null;page("Клавиатура");
        add(button("Управление · "+KeyboardLayout.HANDS[hand()],true,()->chooseHand(this::keyboardSettings)));
        add(label("Для одной руки буквы расположены по алфавиту на двух страницах. Кнопка «Рука» на клавиатуре меняет сторону.",17,false));
        add(button("Изменить быстрые ответы",false,this::phrases));
        Switch stickers=new Switch(this);
        stickers.setText("Подсказывать стикеры");stickers.setTextColor(INK);stickers.setTextSize(17);
        stickers.setMinHeight(dp(56));stickers.setChecked(typing.getBoolean(Stickers.ENABLED,true));
        stickers.setOnCheckedChangeListener((v,on)->typing.edit().putBoolean(Stickers.ENABLED,on).apply());
        add(stickers);
        add(label("Подбор по последней фразе работает на телефоне. Нажмите на лицо для просмотра. Картинку можно передать в чат отдельно от текста.",16,false));
        add(button("Посмотреть все стикеры",false,this::allStickers));
        add(button("Смайлики и эмодзи",false,()->new AlertDialog.Builder(this).setTitle("Смайлики и эмодзи")
            .setMessage("На клавиатуре нажмите 😊. Выберите улыбку или откройте «Разделы». В чат вставится обычный эмодзи. Его вид зависит от приложения собеседника.\n\n"+
            "Рисунки Twemoji 17.0.3 — Twitter и участники проекта. CC BY 4.0, без изменений.\nhttps://github.com/jdecked/twemoji\nhttps://creativecommons.org/licenses/by/4.0/\n\nНазвания — Unicode CLDR 48.")
            .setPositiveButton("Понятно",null).show()));
        Switch fast=new Switch(this);fast.setText("Разрешить быструю отправку");fast.setTextSize(17);
        fast.setMinHeight(dp(58));fast.setTextColor(INK);fast.setChecked(typing.getBoolean(KeyboardLayout.FAST,false));
        fast.setOnCheckedChangeListener((v,on)->typing.edit().putBoolean(KeyboardLayout.FAST,on).apply());add(fast);
        add(label("С этой настройкой кнопка «Сразу отправить» доступна в пустом поле совместимого чата. Она пропускает проверку текста.",16,false));
        add(label("Включите «Брэйни» в списке клавиатур Android и выберите её для ввода.",17,false));
        add(button("1. Включить клавиатуру",true,()->phone.launch(new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))));
        add(button("2. Выбрать Брэйни",true,()->getSystemService(InputMethodManager.class).showInputMethodPicker()));
        add(label("Откройте чат в MAX, ВК или Telegram. Нажмите «Диктовать», затем «Готово». Проверьте слова, нажмите «Вставить» и отправьте сообщение в чате.",17,false));
        add(button("Попробовать ввод здесь",false,()->editor(true)));
        add(button("На главную",false,this::home));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        returningFromOverlay=state!=null&&state.getBoolean("returningFromOverlay");
        typing=getSharedPreferences(KeyboardLayout.STORE,0);
        learning=new Learning(this);
        dictionary=getSharedPreferences("dictionary",0);profile=getSharedPreferences("voice",0);
        phone=new Phone(this);listener=new Listener(this);voice=new Voice(this);
        File[] old=getCacheDir().listFiles();
        if(old!=null)for(File f:old)if(f.isFile()&&f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
        if(state!=null){
            draft=state.getString("draft","");
            pendingHandoff=state.getString("handoff");
            if(state.containsKey("recipient"))route=new MessageRoute(ChatApp.valueOf(state.getString("chatApp",state.getBoolean("telegram")?"TELEGRAM":"VK")),
                state.getString("recipient",""),state.getBoolean("movie"),state.getBoolean("audio"));
        }
        Intent launch=getIntent();
        boolean ordinary=launch==null||Intent.ACTION_MAIN.equals(launch.getAction());
        if(ordinary&&!returningFromOverlay&&!profile.getBoolean(SETUP,false))resumeSetup();
        else{
            home();
            if(state==null)dispatch(launch);
        }
    }
    private void dispatch(Intent intent){
        if(intent==null||busy||mode!=0)return;
        if(HomeWidget.TALK.equals(intent.getAction())||Intent.ACTION_ASSIST.equals(intent.getAction()))request(COMMAND);
        if(Intent.ACTION_SEND.equals(intent.getAction())&&"text/plain".equals(intent.getType())){
            CharSequence shared=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(shared!=null){comparison=null;source=null;route=null;discardVideo();draft=shared.subSequence(0,Math.min(1000,shared.length())).toString();editor(false);}
        }
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);dispatch(intent);}
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("returningFromOverlay",returningFromOverlay);
        super.onSaveInstanceState(out);out.putString("draft",current());out.putString("handoff",pendingHandoff);
        if(route!=null){
            out.putString("recipient",route.name);out.putString("chatApp",route.app.name());
            out.putBoolean("movie",route.video);out.putBoolean("audio",route.audio);
        }
    }
    private String current(){return message==null?draft:message.getText().toString().trim();}
    void handedOff(String app){pendingHandoff=app;}
    @Override protected void onStart(){super.onStart();FloatingBrainy.inApp(true);}
    @Override protected void onStop(){FloatingBrainy.inApp(false);super.onStop();}
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(returningFromOverlay){
            returningFromOverlay=false;
            enableFloating();
        }
        if(pendingHandoff==null)return;
        String app=pendingHandoff;pendingHandoff=null;
        new AlertDialog.Builder(this).setTitle("Открыт "+app)
            .setMessage("Проверьте отправку в переписке. Брэйни сохранил черновик до вашего решения.")
            .setPositiveButton("На главную",(d,w)->{draft=current();home();})
            .setNegativeButton("К черновику",(d,w)->{draft=current();editor(false);})
            .setNeutralButton("Очистить",(d,w)->{comparison=null;source=null;draft="";route=null;discardVideo();home();}).show();
    }
    @Override protected void onPause(){
        foreground=false;
        if(mode>0&&!busy)cancelRecording();
        super.onPause();
    }
    @Override protected void onDestroy(){
        listener.close();voice.close();handler.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override public void onBackPressed(){
        if(busy)return;
        if(mode>0){cancelRecording();return;}
        if(mode<0){draft=current();voice.stop();home();return;}
        super.onBackPressed();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==OLD_VOICE&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){
            settings();
            readRecording(data.getData());return;
        }
        if(requestCode==Phone.PICK&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null)phone.picked(data.getData());
        if(requestCode==DELIVERY&&resultCode==RESULT_OK&&data!=null&&data.getLongExtra("messageId",0)>0){
            comparison=null;source=null;draft="";route=null;discardVideo();home();
            notice("Сообщение отправлено · "+data.getStringExtra("service"));
        }
    }
    private boolean openDelivery(Intent intent){
        if(getPackageManager().checkSignatures(getPackageName(),DELIVERY_PACKAGE)!=PackageManager.SIGNATURE_MATCH){
            new AlertDialog.Builder(this).setTitle("Нужен модуль «Брэйни · Отправка»")
                .setMessage("Установите второй APK из комплекта Брэйни. Затем подключите собственного бота Telegram или сообщество ВК.")
                .setPositiveButton("Понятно",null).show();
            return false;
        }
        Intent request=new Intent(intent).setClassName(DELIVERY_PACKAGE,DELIVERY_PACKAGE+".DeliveryActivity");
        if(route!=null&&route.app!=ChatApp.MAX)request.putExtra("alias",route.name).putExtra("telegram",route.app==ChatApp.TELEGRAM);
        try{
            voice.stop();
            startActivityForResult(request,DELIVERY);return true;
        }catch(ActivityNotFoundException|SecurityException e){notice("Обновите модуль отправки.");return false;}
    }
    private void request(int kind){
        if(mode>0||busy)return;
        draft=current();
        List<String> needed=new ArrayList<>();
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.RECORD_AUDIO);
        if(kind==VIDEO&&checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.CAMERA);
        if(!needed.isEmpty()){
            requesting=kind;requestPermissions(needed.toArray(new String[0]),11);return;
        }
        begin(kind);
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        super.onRequestPermissionsResult(code,perms,results);
        if(code==NOTIFICATIONS)return;
        if(code!=11||results.length==0)return;
        for(int result:results)if(result!=PackageManager.PERMISSION_GRANTED){
            notice("Разрешение не получено. Можно написать сообщение вручную.");return;
        }
        begin(requesting);
    }
    private void begin(int kind){
        voice.stop();mode=kind;ignoreResult=false;
        page(kind==COMMAND?"Команда":kind==VIDEO?"Кружок":kind==SAMPLE?"Проба голоса":kind==PRACTICE?"Моя фраза":"Диктовка");
        if(kind==PRACTICE)add(label(practicePhrase,24,true));
        if(kind==SAMPLE)add(label(PROMPTS[sample],24,true));
        if(kind==COMMAND)add(label("Например, «Брэйни, напиши маме в Макс»",19,false));
        if(recordingRoute!=null&&(kind==VIDEO||kind==MESSAGE))add(label(recordingRoute.title(),19,true));
        if(kind==VIDEO){
            viewfinder=new TextureView(this);
            int size=Math.min(dp(280),getResources().getDisplayMetrics().widthPixels-dp(56));
            LinearLayout.LayoutParams params=lp(size,size);params.gravity=Gravity.CENTER_HORIZONTAL;
            viewfinder.setOutlineProvider(new ViewOutlineProvider(){
                public void getOutline(View view,Outline outline){outline.setOval(0,0,view.getWidth(),view.getHeight());}
            });viewfinder.setClipToOutline(true);body.addView(viewfinder,params);
        }
        record=button("Готово",true,()->{listener.finish();record.setEnabled(false);notice("Обрабатываю запись…");});
        record.setEnabled(false);add(record);
        add(button("Отменить",false,this::cancelRecording));
        notice("Подготовка микрофона…");
        if(kind==VIDEO){
            viewfinder.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
                public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){
                    if(mode!=VIDEO||ignoreResult)return;
                    camera=new RoundVideo(new File(getCacheDir(),UUID.randomUUID()+".silent"));
                    try{camera.open(viewfinder);listen(kind);}catch(Exception e){releaseCamera(false,()->{home();notice("Камера недоступна. Закройте другие приложения камеры и повторите.");});}
                }
                public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){}
                public boolean onSurfaceTextureDestroyed(SurfaceTexture s){return true;}
                public void onSurfaceTextureUpdated(SurfaceTexture s){}
            });
        }else listen(kind);
    }
    private boolean listening;
    private void cancelRecording(){
        if(ignoreResult)return;
        ignoreResult=true;
        if(listening){listener.cancel();record.setEnabled(false);notice("Останавливаю запись…");}
        else releaseCamera(false,this::home);
    }
    private void releaseCamera(boolean keep,Runnable next){
        RoundVideo active=camera;camera=null;
        if(active==null){next.run();return;}
        busy=true;
        active.finish(ok->runOnUiThread(()->{
            busy=false;
            if(ok&&keep&&!ignoreResult)clip=active.output;else active.output.delete();
            if(!isDestroyed())next.run();
        }));
    }
    private void listen(int kind){
        listening=true;
        listener.start(kind==COMMAND,kind==MESSAGE||kind==VIDEO||kind==PRACTICE,true,new Listener.Callback(){
            public void ready(){runOnUiThread(()->{
                if(ignoreResult||isDestroyed())return;
                if(camera!=null)camera.begin();
                record.setEnabled(true);notice("Говорите, я слушаю");
            });}
            public void partial(String text,int seconds){runOnUiThread(()->{
                if(ignoreResult||isDestroyed()||!record.isEnabled())return;
                if(kind==SAMPLE){
                    status.setText("Слушаю · "+seconds+" из 60 с");
                }else status.setText((text.isEmpty()?"Слушаю…":text)+"\n"+seconds+" / "+(kind==COMMAND?15:60)+" с");
            });}
            public void processing(String label){runOnUiThread(()->{
                if(isDestroyed()||ignoreResult)return;
                if(camera!=null)camera.stopCapture();
                record.setEnabled(false);notice(label);
            });}
            public void done(String text,int hz,int seconds,Utterance speech,NeuralAsr.Result check){runOnUiThread(()->{
                listening=false;
                if(kind==VIDEO&&!ignoreResult)discardVideo();
                releaseCamera(!ignoreResult,()->{
                    if(isDestroyed())return;
                    if(ignoreResult){if(kind==SAMPLE)reading();else if(kind==PRACTICE)learningSettings();else home();return;}
                    mode=0;
                    if(kind==PRACTICE){practiceResult(text,speech,check);return;}
                    if(kind==SAMPLE){sampleResult(text,hz);return;}
                    if(kind==COMMAND){home();if(foreground)command(text);return;}
                    if(kind!=VIDEO)discardVideo();
                    route=recordingRoute;recordingRoute=null;
                    source=learning.enabled()?speech:null;
                    comparison=check;
                    draft=Speech.correct(text,dictionary.getAll());
                    if(source!=null)draft=source.prepare(draft,learning.automatic());
                    editor(false);
                    if(kind==VIDEO&&clip==null)notice("Не удалось записать видео. Можно отправить голосовое.");
                    else if(text.isEmpty())notice("Слова не распознаны. Введите текст для озвучки.");
                });
            });}
            public void failed(String reason){runOnUiThread(()->{
                listening=false;
                releaseCamera(false,()->{
                    if(isDestroyed())return;
                    if(kind==SAMPLE)reading();else if(kind==PRACTICE)learningSettings();else home();
                    if(!ignoreResult)notice(reason);
                });
            });}
        });
    }
    private void command(String raw){
        String cmd=Speech.command(Speech.correct(raw,dictionary.getAll()));
        if(MessageRoute.uncertain(cmd)&&!cmd.startsWith("скажи ")&&!cmd.startsWith("напиши ")){
            notice("Я услышал «"+cmd+"». Действие не выполнено. Повторите команду или выберите мессенджер вручную.");return;
        }
        MessageRoute requested=MessageRoute.parse(cmd);
        if(requested!=null){
            openRoute(requested);return;
        }
        if(cmd.startsWith("открой ")||cmd.startsWith("запусти ")){phone.open(cmd.substring(cmd.indexOf(' ')+1));return;}
        if(cmd.startsWith("позвони ")||cmd.startsWith("набери ")){phone.dial(cmd.substring(cmd.indexOf(' ')+1));return;}
        if(cmd.matches("камера|камеру")){phone.open("камера");return;}
        if(cmd.matches("позвони|набери|телефон")){phone.contacts();return;}
        if(cmd.contains("кружок")||cmd.equals("видео")){newRecording(VIDEO,null);return;}
        if(cmd.contains("сообщение")||cmd.contains("голосовое")){newRecording(MESSAGE,null);return;}
        if(cmd.startsWith("скажи ")||cmd.startsWith("напиши ")){comparison=null;source=null;route=null;discardVideo();draft=cmd.substring(cmd.indexOf(' ')+1);editor(false);return;}
        notice(raw.isEmpty()?"Я не расслышал. Попробуйте ещё раз.":"Я услышал «"+raw+"». Выберите действие или добавьте замену в словарь.");
    }
    private void openRoute(MessageRoute requested){
        String address=requested.app==ChatApp.TELEGRAM?phone.telegramAddress(requested.name):"";
        String detail=address.isEmpty()||requested.video||requested.audio?
            "Получателя выберите в приложении "+requested.service()+".":"Черновик откроется в чате "+address+".";
        if(!draft.isEmpty()||clip!=null)detail+="\nНовая запись заменит текущий черновик.";
        AlertDialog.Builder window=new AlertDialog.Builder(this).setTitle(requested.title()).setMessage(detail)
            .setPositiveButton(requested.video?"Записать видео":"Диктовать",(d,w)->{
                newRecording(requested.video?VIDEO:MESSAGE,requested);
            }).setNegativeButton("Отмена",null);
        if(requested.app==ChatApp.TELEGRAM&&!requested.name.isEmpty()&&address.isEmpty()&&!requested.video&&!requested.audio)
            window.setNeutralButton("Связать с чатом",(d,w)->phone.addressDialog(requested.name,()->openRoute(requested)));
        window.show();
    }
    private void reviewRoute(){
        if(route==null||current().isEmpty()){notice("Введите текст");return;}
        String address=route.app==ChatApp.TELEGRAM?phone.telegramAddress(route.name):"";
        String detail=address.isEmpty()?"Выберите получателя в мессенджере.":"Чат "+address;
        new AlertDialog.Builder(this).setTitle(route.title()).setMessage(detail+"\n\n"+current())
            .setPositiveButton(address.isEmpty()?"Выбрать чат":"Открыть чат",(d,w)->{
                if(address.isEmpty())shareText(route.app);
                else phone.telegramChat(address,current());
            }).setNegativeButton("Исправить",null).show();
    }
    private void discardVideo(){if(clip!=null){clip.delete();clip=null;}}
    private void allStickers(){
        AlertDialog gallery=new AlertDialog.Builder(this).setTitle("Стикеры")
            .setNegativeButton("Закрыть",null).create();
        GridView grid=StickerViews.gallery(this,85,face->{gallery.dismiss();previewSticker(face);});
        gallery.setView(grid);gallery.show();
    }
    private void previewSticker(Stickers.Face face){
        new AlertDialog.Builder(this).setTitle(face.label)
            .setView(StickerViews.preview(this,face))
            .setMessage("В выбранный чат передаётся только картинка. Текст останется в Брэйни.")
            .setPositiveButton("Поделиться",(d,w)->StickerViews.share(this,face))
            .setNegativeButton("Отмена",null)
            .setNeutralButton("Все",(d,w)->allStickers()).show();
    }
    private void stickerSuggestions(EditText input){
        Button suggested=button("Все стикеры",false,this::allStickers);
        suggested.setCompoundDrawablePadding(dp(12));
        suggested.setPadding(dp(12),0,dp(12),0);
        add(suggested);
        Runnable refresh=()->{
            if(message!=input)return;
            Stickers.Face face=typing.getBoolean(Stickers.ENABLED,true)?Stickers.suggest(input.getText()):null;
            StickerViews.suggest(suggested,face,false,this::previewSticker,this::allStickers);
        };
        refresh.run();
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                handler.removeCallbacks(refresh);handler.postDelayed(refresh,180);
            }
        });
    }
    private void editor(boolean focus){
        mode=-1;page(clip==null?"Сообщение":"Кружок");
        if(route!=null)add(label(route.title(),19,true));
        add(label("Проверьте текст перед озвучкой",17,false));
        message=new EditText(this);message.setText(draft);message.setHint("Напишите здесь…");message.setMinLines(3);
        message.setGravity(Gravity.TOP);message.setTextColor(INK);message.setTextSize(22);
        message.setPadding(dp(14),dp(12),dp(14),dp(12));message.setBackground(shape(WHITE,16));
        message.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});add(message);
        if(comparison!=null){
            if(comparison.alternative.isEmpty())add(label(comparison.status,16,false));
            else add(button("Сравнить с Whisper",false,()->{
                voice.stop();
                String other=comparison.alternative;
                new AlertDialog.Builder(this).setTitle("Как вы хотели сказать?")
                    .setMessage("Ваш черновик\n"+message.getText()+"\n\nWhisper\n"+other+
                        "\n\nПроверьте имена, числа и частицу «не». Выбор заменит весь текст.")
                    .setPositiveButton("Взять Whisper",(d,w)->{
                        draft=other;comparison=null;
                        if(source!=null&&!source.samePositions(other))source=null;
                        editor(false);
                    }).setNegativeButton("Оставить свой",null).show();
            }));
        }
        if(clip==null)stickerSuggestions(message);
        if(source!=null&&source.usable()&&learning.enabled()){
            if(source.firstMatch()>=0){
                add(label("Есть персональные подсказки. Проверьте варианты перед отправкой.",16,false));
                add(button("Проверить подсказки",true,()->wordOptions(true)));
            }
            add(button("Запомнить исправление",false,()->wordOptions(false)));
            if(source.firstMatch()<0)add(label("Исправьте слово в тексте и сохраните пример, чтобы Брэйни узнал его в следующий раз.",16,false));
        }
        if(route!=null&&clip==null&&!route.audio)
            add(button("Проверить и открыть "+route.service(),true,this::reviewRoute));
        row(button("Озвучить",true,()->voice.speak(current(),false,null)),button("Стоп",false,voice::stop));
        add(button(clip==null?"Создать голосовое":"Озвучить видео",true,()->voice.speak(current(),true,clip)));
        add(label("Отправить текст",18,true));
        for(ChatApp app:ChatApp.values())add(button(app.label,route!=null&&route.app==app,()->shareText(app)));
        if(route==null||route.app!=ChatApp.MAX)add(button("Через бота Telegram или сообщество ВК",false,()->{
            if(current().isEmpty()){notice("Введите сообщение");return;}
            openDelivery(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,current()));
        }));
        row(button("Другие приложения",false,()->shareText(null)),button("Скопировать",false,()->{
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Сообщение",current()));notice("Текст скопирован");
        }));
        add(button("Записать заново",false,()->newRecording(clip==null?MESSAGE:VIDEO,route)));
        add(button("На главную",false,()->{draft=current();voice.stop();home();}));
        add(button("Очистить",false,()->{comparison=null;source=null;draft="";route=null;voice.stop();discardVideo();home();}));
        if(focus){message.requestFocus();message.post(()->getSystemService(InputMethodManager.class).showSoftInput(message,0));}
    }
    private void shareText(ChatApp destination){
        if(current().isEmpty()){notice("Введите сообщение");return;}
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,current());
        if(destination==null)phone.launch(Intent.createChooser(send,"Поделиться"));
        else phone.share(send,destination);
    }
    void preview(File out,boolean movie){
        busy=false;
        VideoView player=new VideoView(this);player.setVideoPath(out.getPath());
        player.setOnPreparedListener(mp->{if(foreground)player.start();});
        player.setOnErrorListener((mp,w,e)->{notice("Не удалось воспроизвести файл");return true;});
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        if(route!=null)panel.addView(label(route.title()+" · выберите чат вручную",17,true),lp(-1,-2));
        if(movie){
            int size=Math.min(dp(270),getResources().getDisplayMetrics().widthPixels-dp(110));
            LinearLayout.LayoutParams p=lp(size,size);p.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(player,p);
        }else panel.addView(player,1,1);
        panel.addView(button("Прослушать ещё раз",false,()->{player.seekTo(0);player.start();}),lp(-1,-2));
        panel.addView(label(movie?"Видео MP4 с новой озвучкой. Мессенджер может показать его как обычное видео.":"Аудиофайл M4A. Выберите чат и подтвердите отправку.",16,false),lp(-1,-2));
        Uri u=Outbox.uri(out);
        Intent intent=new Intent(Intent.ACTION_SEND).setType(movie?"video/mp4":"audio/mp4")
            .putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Брэйни",u));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(movie?"Видео с озвучкой":"Голосовое сообщение").setView(scroll)
            .setPositiveButton("Ещё",(d,w)->phone.launch(Intent.createChooser(intent,"Поделиться")))
            .setNegativeButton("К тексту",(d,w)->out.delete()).create();
        for(ChatApp app:ChatApp.values()){
            panel.addView(button(app.label,route!=null&&route.app==app,()->{
                dialog.dismiss();phone.share(intent,app);
            }),lp(-1,-2));
        }
        if(route==null||route.app==ChatApp.TELEGRAM)
            panel.addView(button("Через бота Telegram с подтверждением",false,()->{if(openDelivery(intent))dialog.dismiss();}),lp(-1,-2));
        dialog.setOnDismissListener(d->player.stopPlayback());dialog.show();
    }
    void missingVoice(){
        new AlertDialog.Builder(this).setTitle("Нужен русский голос")
            .setMessage("Установите русский голос для работы без интернета в настройках синтеза речи и снова откройте Брэйни.")
            .setPositiveButton("Настройки",(d,w)->phone.launch(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)))
            .setNegativeButton("Закрыть",null).show();
    }
    private void wordOptions(boolean suggest){
        if(source==null||!learning.enabled())return;
        voice.stop();
        String original=message.getText().toString();
        String[] parts=Utterance.split(original);
        boolean[] aligned=source.aligned(parts);
        List<String> options=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        java.util.regex.Matcher tokens=java.util.regex.Pattern.compile("\\S+").matcher(original);
        for(int i=0;i<aligned.length&&tokens.find();i++){
            if(!aligned[i])continue;
            Utterance.Word word=source.at(i);
            String value=parts[i],current=PersonalModel.token(value);
            if(suggest){
                if(word.match==null||(!current.equals(word.heard)&&!current.equals(word.match.word)))continue;
                String other=current.equals(word.heard)?word.match.word:word.heard;
                int start=tokens.start()+value.toLowerCase(Locale.ROOT).indexOf(current),end=start+current.length();
                if(start<tokens.start()||end>tokens.end())continue;
                options.add((i+1)+". "+current+" → "+other+(word.match.phonetic?" · по звуку":""));
                actions.add(()->{
                    if(!original.contentEquals(message.getText()))return;
                    message.getText().replace(start,end,other);
                    message.setSelection(Math.min(message.length(),start+other.length()));
                    notice("Проверьте текст. Чтобы обучить Брэйни, нажмите «Запомнить исправление».");
                });
            }else if(word.canLearn(value)){
                options.add((i+1)+". "+word.label(value));
                actions.add(()->new AlertDialog.Builder(this).setTitle(word.label(value))
                    .setMessage("Сохранить этот пример? На телефоне останутся слова и признаки произношения. Целиком запись и сообщение в профиль не попадут.")
                    .setPositiveButton("Запомнить",(d,w)->notice(learning.remember(word,value)))
                    .setNegativeButton("Отмена",null).show());
            }
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(this)
            .setTitle(suggest?"Выберите замену":"Чему научить Брэйни?");
        if(options.isEmpty()){
            dialog.setMessage(suggest?"Для изменённого текста нет подходящих подсказок.":
                "Исправьте одно слово в поле выше. Если менялось число слов, запишите фразу снова. Короткие слова, некоторые числа и отрицания пропускаются.")
                .setPositiveButton("Понятно",null);
        }else dialog.setItems(options.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("Отмена",null);
        dialog.show();
    }
    private void choosePractice(){
        EditText phrase=new EditText(this);
        phrase.setText(practicePhrase);phrase.selectAll();phrase.setTextSize(20);
        phrase.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Что вы хотите сказать?")
            .setMessage("Оставьте пример или введите свою короткую фразу. Эта проба не попадёт в переписку.")
            .setView(phrase).setPositiveButton("Произнести",null).setNegativeButton("Отмена",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=phrase.getText().toString().trim();
            if(!value.matches("[а-яА-ЯёЁ .,!?…-]+")||Speech.normalize(value).isEmpty()||
                Utterance.split(Speech.normalize(value)).length>12){
                phrase.setError("Введите от 1 до 12 слов по-русски. Числа пишите словами.");return;
            }
            practicePhrase=value;dialog.dismiss();request(PRACTICE);
        });
    }
    private String measure(String reference,String recognized){
        int count=Utterance.split(reference).length;
        int errors=Speech.compare(reference,recognized).errors();
        return "Ошибок · "+errors+"   Слов в образце · "+count+"   WER · "+Math.round(100f*errors/count)+" %";
    }
    private void practiceResult(String raw,Utterance speech,NeuralAsr.Result check){
        mode=-7;message=null;page("Проверка фразы");
        add(label("Ваша фраза",17,true));add(label(practicePhrase,21,false));
        if(raw.isEmpty()||speech==null){
            add(label(raw.isEmpty()?"Не удалось расслышать слова. Попробуйте ещё раз.":"Обучение сейчас недоступно.",18,false));
        }else{
            String ref=Speech.normalize(practicePhrase);
            String[] wanted=Utterance.split(practicePhrase.toLowerCase(Locale.ROOT).replaceAll("[^а-яё]+"," "));
            String preview=speech.prepare(raw,true);
            add(label(check==null?"Распознавание":check.status,17,true));
            add(label(raw,21,false));add(label(measure(ref,raw),16,false));
            if(check!=null&&!check.alternative.isEmpty()){
                add(label("Вариант Whisper",17,true));add(label(check.alternative,21,false));
                add(label(measure(ref,check.alternative),16,false));
            }
            add(label("С персональной подстановкой",17,true));add(label(preview,21,false));add(label(measure(ref,preview),16,false));
            for(Utterance.Word word:speech.words){
                if(word!=null&&word.match!=null&&word.match.phonetic)
                    add(label("Возможный вариант по звучанию · "+word.heard+" → "+word.match.word,17,true));
            }
            add(label("Проба показывает подстановки даже при выключенной автозамене. Словарь здесь не применяется. Одна фраза не определяет общую точность.",16,false));
            boolean[] aligned=speech.aligned(wanted);
            int offers=0;
            for(int i=0;i<aligned.length;i++){
                if(!aligned[i])continue;
                Utterance.Word w=speech.at(i);
                String value=wanted[i];
                if(!w.canLearn(value))continue;
                if(offers++==0)add(label("Если вы произнесли фразу как в образце, выберите пример для обучения.",18,true));
                Button save=button("Запомнить · "+w.label(value),false,()->{});
                save.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(w.label(value))
                    .setMessage("Сохранить слова и признаки произношения на этом телефоне? Звук и полная фраза в профиль не попадут.")
                    .setNegativeButton("Отмена",null)
                    .setPositiveButton("Запомнить",(dialog,which)->{
                        String result=learning.remember(w,value);
                        save.setText(result);save.setEnabled(!w.saved);
                        save.announceForAccessibility(result);
                    }).show());
                add(save);
            }
            if(offers==0){
                add(label(Speech.compare(ref,raw).errors()==0?"Брэйни расслышал фразу верно.":
                    "Для обучения не удалось точно сопоставить слова. Попробуйте более короткую фразу.",17,false));
            }
        }
        add(button("Повторить пробу",true,()->request(PRACTICE)));
        add(button("Другая фраза",false,this::choosePractice));
        add(button("К моей речи",false,this::learningSettings));
    }
    private void learningSettings(){
        mode=-6;message=null;page("Моя речь");
        add(label("Распознавание на телефоне",19,true));
        add(button(OfflineDictation.MODES[OfflineDictation.mode(this)],false,()->
            new AlertDialog.Builder(this).setTitle("Как распознавать речь")
                .setSingleChoiceItems(OfflineDictation.MODES,OfflineDictation.mode(this),(d,i)->{
                    OfflineDictation.select(this,i);d.dismiss();learningSettings();
                }).setNegativeButton("Закрыть",null).show()));
        add(label("Нажмите «Готово» для сверки. Первый запуск занимает больше времени. Если памяти мало, Брэйни перейдёт в быстрый режим. Команды и быстрая отправка всегда используют Vosk.",16,false));
        PersonalModel model=learning.read();
        if(model!=null)add(label("Сохранено примеров · "+model.examples.size()+" из "+PersonalModel.LIMIT,20,true));
        else add(label("Профиль не читается. Можно очистить его и начать заново.",17,false));
        add(label("Исправьте слово после диктовки и выберите «Запомнить». При похожем звучании Брэйни предложит ваш вариант. Примеры хранятся на телефоне.",17,false));
        add(button(learning.enabled()?"Отключить обучение и подсказки":"Включить обучение и подсказки",false,()->{
            learning.enable(!learning.enabled());source=null;learningSettings();
        }));
        if(learning.enabled()){
            if(model!=null)add(button("Проверить свою фразу",true,this::choosePractice));
            if(model!=null){
                Set<String> sounds=new SoundPatterns(model.examples).active();
                if(!sounds.isEmpty()){
                    add(label("Подсказки по звукам",19,true));
                    add(label(String.join("     ",sounds),20,true));
                    add(label("В разных словах повторялись похожие исправления. В новых словах Брэйни только предлагает вариант. Это не оценка вашего произношения.",16,false));
                }
            }
            Switch auto=new Switch(this);
            auto.setText("Подставлять в черновик");auto.setTextColor(INK);auto.setTextSize(17);
            auto.setMinHeight(dp(58));auto.setChecked(learning.automatic());
            auto.setOnCheckedChangeListener((v,on)->learning.autoPreview(on));add(auto);
            add(label("После двух похожих примеров Брэйни сможет подставить слово до проверки. Это не отправляет сообщение. Проверьте текст и при необходимости верните исходное слово.",16,false));
        }
        if(model!=null&&!model.examples.isEmpty()){
            add(button("Посмотреть или удалить пример",false,()->{
                List<PersonalModel.Example> recent=new ArrayList<>(model.examples);
                Collections.reverse(recent);
                String[] items=new String[recent.size()];
                for(int i=0;i<items.length;i++)items[i]="№ "+(items.length-i)+" · "+recent.get(i).label();
                new AlertDialog.Builder(this).setTitle("Сначала новые примеры")
                    .setItems(items,(d,i)->new AlertDialog.Builder(this).setTitle(items[i])
                        .setMessage("Удалить этот пример произношения?")
                        .setPositiveButton("Удалить",(a,b)->{
                            boolean ok=learning.forget(recent.get(i));source=null;learningSettings();
                            if(!ok)notice("Не удалось удалить пример.");
                        })
                        .setNegativeButton("Отмена",null).show()).setNegativeButton("Закрыть",null).show();
            }));
        }
        if(model==null||!model.examples.isEmpty())
            add(button("Очистить персональную модель",false,()->new AlertDialog.Builder(this)
                .setTitle("Удалить все примеры?")
                .setMessage("Словарь, настройки голоса и быстрые ответы сохранятся.")
                .setPositiveButton("Удалить все",(d,w)->{learning.clear();practicePhrase="Передай привет бабушке";source=null;learningSettings();})
                .setNegativeButton("Отмена",null).show()));
        add(button("На главную",false,this::home));
    }
    private void chooseRecording(){
        voice.stop();
        new AlertDialog.Builder(this).setTitle("Моя прежняя запись")
            .setMessage("Выберите свою запись с одним голосом без музыки. Брэйни оценит высоту и темп по первым 20 секундам на телефоне. Копия файла не сохраняется. Тембр останется у выбранного синтезатора.")
            .setPositiveButton("Выбрать файл",(d,w)->{
                Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"})
                    .putExtra(Intent.EXTRA_LOCAL_ONLY,true);
                try{startActivityForResult(picker,OLD_VOICE);}
                catch(ActivityNotFoundException|SecurityException ex){notice("Не удалось открыть выбор записи.");}
            }).setNegativeButton("Отмена",null).show();
    }
    private void readRecording(Uri uri){
        progress(true,"Слушаю образец на телефоне…");
        new Thread(()->{
            try{
                VoiceSample measured=new RecordingReader().read(getApplicationContext(),uri);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;
                    if(measured==null){notice("Нужна более длинная и чёткая запись. Попробуйте 10–20 секунд речи.");return;}
                    if(voice.names().length==0){notice("Дождитесь загрузки русского голоса или установите его.");return;}
                    voice.matchRecording(measured);
                });
            }catch(Exception e){
                runOnUiThread(()->{if(!isDestroyed())progress(false,"Не удалось прочитать звук. Попробуйте другой файл с голосом.");});
            }
        },"recording-analysis").start();
    }
    void offerVoice(int pitch,int speed,boolean measuredSpeed){
        progress(false,"Проверьте звучание. Настройки изменятся только после сохранения.");
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18),dp(8),dp(18),dp(6));
        form.addView(label("Высота · "+pitch+" %\nТемп · "+speed+" %"+
            (measuredSpeed?"":"\nТемп оставлен прежним. Для его оценки не хватило речи."),17,false),lp(-1,-2));
        form.addView(button("Послушать новый вариант",true,()->voice.listenWith(pitch,speed)),lp(-1,-2));
        form.addView(button("Сравнить с текущим",false,()->voice.listenWith(voice.pitch(),voice.tempo())),lp(-1,-2));
        new AlertDialog.Builder(this).setTitle("Настройка по записи").setView(form)
            .setPositiveButton("Сохранить",(d,w)->{
                profile.edit().putInt("previousPitch",voice.pitch()).putInt("previousTempo",voice.tempo()).apply();
                voice.tune(pitch,speed);settings();notice("Настройки сохранены. Вы можете вернуть прежнее звучание.");
            }).setNegativeButton("Отмена",null).setOnDismissListener(d->voice.stop()).show();
    }
    private void settings(){
        mode=-2;message=null;page("Мой голос");
        add(button("Как Брэйни меня понимает",false,this::learningSettings));
        add(button("Подстроить голос по моей записи",true,this::chooseRecording));
        if(profile.contains("previousPitch"))add(button("Вернуть прежнюю высоту и темп",false,()->{
            voice.stop();voice.tune(profile.getInt("previousPitch",100),profile.getInt("previousTempo",95));
            profile.edit().remove("previousPitch").remove("previousTempo").apply();settings();
        }));
        add(label("Прочитайте три фразы. По ним Брэйни оценит высоту голоса и покажет, какие слова он расслышал иначе.",17,false));
        add(button(profile.getInt("reading.index",0)>0?"Продолжить пробу":"Начать пробу голоса",true,this::resumeSetup));
        if(profile.contains("hz"))add(label("Высота голоса в пробе — "+profile.getInt("hz",0)+" Гц",16,false));
        if(profile.contains("report"))add(label(profile.getString("report",""),17,false));
        if(profile.contains("hz"))add(button("Подстроить выбранный голос",false,()->voice.matchPitch(profile.getInt("hz",0))));
        String[] names=voice.names();
        if(names.length>0){
            Spinner voices=new Spinner(this);
            voices.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
            voices.setSelection(voice.selected());voices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onItemSelected(AdapterView<?> v,View row,int pos,long id){voice.select(pos);}
                public void onNothingSelected(AdapterView<?> v){}
            });add(voices);
        }else add(button("Установить русский голос",false,this::missingVoice));
        slider("Высота",true,70,135,voice.pitch());slider("Скорость",false,65,125,voice.tempo());
        add(button("Прослушать пример",false,()->voice.speak(PROMPTS[0],false,null)));
        add(button("Мой словарь",false,this::words));
        add(button("На главную",false,()->{voice.stop();home();}));
    }
    private void slider(String name,boolean pitch,int low,int high,int initial){
        TextView text=label(name+" · "+initial+" %",17,true);add(text);
        SeekBar bar=new SeekBar(this);bar.setMin(low);bar.setMax(high);bar.setProgress(initial);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){
                if(user){text.setText(name+" · "+n+" %");voice.tune(pitch?n:voice.pitch(),pitch?voice.tempo():n);}
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });add(bar);
    }
    private void resumeSetup(){
        sample=profile.getInt("reading.index",0);
        if(sample<0||sample>=PROMPTS.length)sample=0;
        reading();
    }
    private void reading(){
        mode=READING;
        page("Мой голос");
        add(label("Фраза "+(sample+1)+" из "+PROMPTS.length,18,true));
        if(sample==0)add(button("Управление · "+KeyboardLayout.HANDS[hand()],false,()->chooseHand(this::reading)));
        if(sample==0)add(label("Прочитайте три фразы в своём темпе. Брэйни подберёт высоту озвучки и покажет, где он мог ошибиться.",17,false));
        TextView line=label(PROMPTS[sample],24,true);
        line.setLineSpacing(dp(5),1);line.setBackground(shape(WHITE,18));line.setPadding(dp(16),dp(15),dp(16),dp(15));add(line);
        add(button("Прослушать фразу",false,()->voice.speak(PROMPTS[sample],false,null)));
        add(button("Начать запись",true,()->request(SAMPLE)));
        add(label("После записи нажмите «Готово». Голос обрабатывается на телефоне.",16,false));
        add(button("Продолжить позже",false,()->{voice.stop();home();}));
    }
    private void acceptSample(Speech.Comparison result,int hz){
        SharedPreferences.Editor edit=profile.edit();
        String prefix="reading."+sample+".";
        edit.putInt(prefix+"hz",hz).putInt(prefix+"errors",result.errors())
            .putString(prefix+"missed",String.join(", ",result.missed)).apply();
        if(sample+1<PROMPTS.length){
            profile.edit().putInt("reading.index",++sample).apply();
            reading();return;
        }
        List<Integer> pitches=new ArrayList<>();
        List<String> missed=new ArrayList<>();
        int errors=0,total=0;
        SharedPreferences.Editor saved=profile.edit();
        for(int i=0;i<PROMPTS.length;i++){
            String key="reading."+i+".";
            int pitch=profile.getInt(key+"hz",0);
            if(pitch>0)pitches.add(pitch);
            String words=profile.getString(key+"missed","");
            if(!words.isEmpty())missed.add(words);
            errors+=profile.getInt(key+"errors",0);
            total+=Speech.normalize(PROMPTS[i]).split(" ").length;
            saved.remove(key+"hz").remove(key+"errors").remove(key+"missed");
        }
        String report="Ошибки распознавания за три пробы (WER) — "+Math.round(100f*errors/total)+" %.";
        if(!missed.isEmpty())report+="\nСтоит перепроверить слова «"+String.join(", ",missed)+"».";
        saved.putString("report",report).putBoolean(SETUP,true).remove("reading.index");
        if(pitches.isEmpty()){
            saved.apply();settings();notice("Не удалось измерить высоту. Подберите её вручную.");return;
        }
        Collections.sort(pitches);
        int middle=pitches.size()/2;
        int hzMedian=(pitches.get((pitches.size()-1)/2)+pitches.get(middle))/2;
        saved.putInt("hz",hzMedian).apply();
        settings();voice.matchPitch(hzMedian);
    }
    private void sampleResult(String recognized,int hz){
        mode=-3;page("Проба "+(sample+1)+" из "+PROMPTS.length);
        String ref=PROMPTS[sample];
        add(label("Фраза для чтения",16,false));add(label(ref,21,true));
        add(label("Брэйни услышал",16,false));add(label(recognized.isEmpty()?"Не удалось разобрать слова":recognized,21,true));
        if(!recognized.isEmpty()){
            Speech.Comparison result=Speech.compare(ref,recognized);
            add(label("Заменено слов — "+result.substitutions+". Пропущено — "+result.deletions+". Лишних — "+result.insertions+".",17,false));
            if(!result.missed.isEmpty())add(label("Проверьте слова «"+String.join(", ",result.missed)+"».",18,true));
            add(label("Результат показывает, как Брэйни понял фразу. На него могут влиять шум и ошибки распознавания.",16,false));
            add(button(sample==PROMPTS.length-1?"Сохранить настройки":"Следующая фраза",true,()->acceptSample(result,hz)));
            if(!result.suggestions.isEmpty())add(button("Выбрать замену для словаря",false,()->{
                List<String> keys=new ArrayList<>(result.suggestions.keySet());
                String[] choices=new String[keys.size()];
                for(int i=0;i<keys.size();i++)choices[i]=keys.get(i)+" → "+result.suggestions.get(keys.get(i));
                new AlertDialog.Builder(this).setTitle("Что запомнить?").setItems(choices,(d,i)->{
                    String heard=keys.get(i);rule(heard,result.suggestions.get(heard));
                }).show();
            }));
        }
        add(button("Повторить пробу",false,()->request(SAMPLE)));
        add(button("Продолжить позже",false,this::home));
    }
    void calibrated(){
        busy=false;settings();notice("Высота подобрана по вашей пробе. Прослушайте пример.");
    }
    private void words(){
        List<String> list=new ArrayList<>(dictionary.getAll().keySet());Collections.sort(list);
        String[] items=new String[list.size()+1];items[0]="Добавить замену";
        for(int i=0;i<list.size();i++)items[i+1]=list.get(i)+" → "+dictionary.getString(list.get(i),"");
        new AlertDialog.Builder(this).setTitle("Мой словарь").setItems(items,(d,i)->{
            if(i==0)rule("","");
            else{
                String key=list.get(i-1);
                new AlertDialog.Builder(this).setTitle(items[i]).setPositiveButton("Удалить",(a,b)->dictionary.edit().remove(key).apply())
                    .setNegativeButton("Отмена",null).show();
            }
        }).show();
    }
    private void rule(String from,String to){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),0,dp(18),0);
        EditText first=new EditText(this),last=new EditText(this);
        first.setText(from);first.setHint("Как слышит Брэйни");last.setText(to);last.setHint("Что я хочу сказать");
        box.addView(first);box.addView(last);
        new AlertDialog.Builder(this).setTitle("Замена при распознавании").setView(box).setPositiveButton("Запомнить",(d,w)->{
            String key=first.getText().toString().trim().toLowerCase(Locale.ROOT);
            String value=last.getText().toString().trim();
            if(key.isEmpty()||value.isEmpty()){notice("Заполните оба поля");return;}
            dictionary.edit().putString(key,value).apply();notice("Замена сохранена");
        }).setNegativeButton("Отмена",null).show();
    }
}
