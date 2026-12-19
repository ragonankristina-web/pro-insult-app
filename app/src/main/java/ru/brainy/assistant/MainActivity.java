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

public class MainActivity extends Activity {
    private static final int PLUM=0xff58368b, INK=0xff2a1c42, SOFT=0xffefe8fb, WHITE=0xffffffff;
    private static final int COMMAND=1, MESSAGE=2, VIDEO=3, SAMPLE=4;
    private static final String[] PROMPTS={"Доброе утро, как у тебя дела","Я хочу выпить стакан воды","Брэйни, открой камеру"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private EditText message;
    private TextView status;
    private Button record;
    private Phone phone;
    private Voice voice;
    private Listener listener;
    private SharedPreferences dictionary,profile;
    private int requesting,mode,sample;
    private RoundVideo camera;
    private File clip;
    private TextureView viewfinder;
    private boolean foreground,busy,ignoreResult;
    private String draft="";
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
        b.setGravity(Gravity.CENTER);b.setTextColor(primary?WHITE:PLUM);
        b.setMinimumHeight(dp(56));b.setPadding(dp(9),dp(10),dp(9),dp(10));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x338060bb),shape(primary?PLUM:SOFT,19),null));
        b.setOnClickListener(v->{if(!busy)action.run();});return b;
    }
    private void add(View v){body.addView(v,lp(-1,-2));}
    private void row(View first,View last){
        LinearLayout line=new LinearLayout(this);
        LinearLayout.LayoutParams p=lp(0,-1);p.weight=1;p.bottomMargin=0;p.setMarginEnd(dp(5));
        line.addView(first,p);p=new LinearLayout.LayoutParams(p);p.setMarginEnd(0);p.setMarginStart(dp(5));line.addView(last,p);add(line);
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
        add(button("Сказать команду",true,()->request(COMMAND)));
        add(label("«Брэйни, открой камеру»\n«Брэйни, позвони маме»",17,false));
        add(label("Сообщение",22,true));
        row(button("Диктовать",false,()->request(MESSAGE)),button("Кружок",false,()->request(VIDEO)));
        add(button(draft.isEmpty()?"Написать текст":"Продолжить сообщение",false,()->editor(true)));
        add(label("Телефон",22,true));
        row(button("Приложения",false,()->phone.open("")),button("Звонки",false,phone::contacts));
        add(button("Мой голос и словарь",false,this::settings));
        add(button("Добавить на главный экран",false,()->{
            AppWidgetManager manager=getSystemService(AppWidgetManager.class);
            if(!manager.isRequestPinAppWidgetSupported()||!manager.requestPinAppWidget(new ComponentName(this,HomeWidget.class),null,null))
                notice("Удерживайте пустое место на главном экране и выберите «Виджеты» → «Брэйни».");
        }));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        dictionary=getSharedPreferences("dictionary",0);profile=getSharedPreferences("voice",0);
        phone=new Phone(this);listener=new Listener(this);voice=new Voice(this);
        File[] old=getCacheDir().listFiles();
        if(old!=null)for(File f:old)if(f.isFile()&&f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
        if(state!=null)draft=state.getString("draft","");
        home();
        if(state==null)dispatch(getIntent());
    }
    private void dispatch(Intent intent){
        if(intent==null||busy||mode!=0)return;
        if(HomeWidget.TALK.equals(intent.getAction())||Intent.ACTION_ASSIST.equals(intent.getAction()))request(COMMAND);
        if(Intent.ACTION_SEND.equals(intent.getAction())&&"text/plain".equals(intent.getType())){
            CharSequence shared=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(shared!=null){discardVideo();draft=shared.subSequence(0,Math.min(1000,shared.length())).toString();editor(false);}
        }
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);dispatch(intent);}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("draft",current());}
    private String current(){return message==null?draft:message.getText().toString().trim();}
    @Override protected void onResume(){super.onResume();foreground=true;}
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
        if(requestCode==Phone.PICK&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null)phone.picked(data.getData());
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
        if(code!=11||results.length==0)return;
        for(int result:results)if(result!=PackageManager.PERMISSION_GRANTED){
            notice("Разрешение не получено. Можно написать сообщение вручную.");return;
        }
        begin(requesting);
    }
    private void begin(int kind){
        voice.stop();mode=kind;ignoreResult=false;
        page(kind==COMMAND?"Команда":kind==VIDEO?"Кружок":kind==SAMPLE?"Проба голоса":"Диктовка");
        if(kind==SAMPLE)add(label(PROMPTS[sample],24,true));
        if(kind==COMMAND)add(label("Например, «Брэйни, открой Telegram»",19,false));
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
        listener.start(kind==COMMAND,new Listener.Callback(){
            public void ready(){runOnUiThread(()->{
                if(ignoreResult||isDestroyed())return;
                if(camera!=null)camera.begin();
                record.setEnabled(true);notice("Говорите, я слушаю");
            });}
            public void partial(String text,int seconds){runOnUiThread(()->{
                if(ignoreResult||isDestroyed()||!record.isEnabled())return;
                status.setText((text.isEmpty()?"Слушаю…":text)+"\n"+seconds+" / "+(kind==COMMAND?15:60)+" с");
            });}
            public void done(String text,int hz,int seconds){runOnUiThread(()->{
                listening=false;
                if(kind==VIDEO)discardVideo();
                releaseCamera(true,()->{
                    if(isDestroyed())return;
                    if(ignoreResult){home();return;}
                    mode=0;
                    if(kind==SAMPLE){sampleResult(text,hz);return;}
                    if(kind==COMMAND){home();if(foreground)command(text);return;}
                    if(kind!=VIDEO)discardVideo();
                    draft=Speech.correct(text,dictionary.getAll());editor(false);
                    if(kind==VIDEO&&clip==null)notice("Не удалось записать видео. Можно отправить голосовое.");
                    else if(text.isEmpty())notice("Слова не распознаны. Введите текст для озвучки.");
                });
            });}
            public void failed(String reason){runOnUiThread(()->{
                listening=false;
                releaseCamera(false,()->{if(!isDestroyed()){home();if(!ignoreResult)notice(reason);}});
            });}
        });
    }
    private void command(String raw){
        String cmd=Speech.command(Speech.correct(raw,dictionary.getAll()));
        if(cmd.startsWith("открой ")||cmd.startsWith("запусти ")){phone.open(cmd.substring(cmd.indexOf(' ')+1));return;}
        if(cmd.startsWith("позвони ")||cmd.startsWith("набери ")){phone.dial(cmd.substring(cmd.indexOf(' ')+1));return;}
        if(cmd.matches("камера|камеру")){phone.open("камера");return;}
        if(cmd.matches("позвони|набери|телефон")){phone.contacts();return;}
        if(cmd.contains("кружок")||cmd.equals("видео")){request(VIDEO);return;}
        if(cmd.contains("сообщение")||cmd.contains("голосовое")){request(MESSAGE);return;}
        if(cmd.startsWith("скажи ")||cmd.startsWith("напиши ")){discardVideo();draft=cmd.substring(cmd.indexOf(' ')+1);editor(false);return;}
        notice(raw.isEmpty()?"Я не расслышал. Попробуйте ещё раз.":"Я услышал «"+raw+"». Выберите действие или добавьте замену в словарь.");
    }
    private void discardVideo(){if(clip!=null){clip.delete();clip=null;}}
    private void editor(boolean focus){
        mode=-1;page(clip==null?"Сообщение":"Кружок");
        add(label("Проверьте текст перед озвучкой",17,false));
        message=new EditText(this);message.setText(draft);message.setHint("Напишите здесь…");message.setMinLines(3);
        message.setGravity(Gravity.TOP);message.setTextColor(INK);message.setTextSize(22);
        message.setPadding(dp(14),dp(12),dp(14),dp(12));message.setBackground(shape(WHITE,16));
        message.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});add(message);
        row(button("Озвучить",true,()->voice.speak(current(),false,null)),button("Стоп",false,voice::stop));
        add(button(clip==null?"Создать голосовое":"Озвучить видео",true,()->voice.speak(current(),true,clip)));
        row(button("Отправить текст",false,()->{
            if(current().isEmpty()){notice("Введите сообщение");return;}
            phone.launch(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,current()),"Поделиться"));
        }),button("Скопировать",false,()->{
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Сообщение",current()));notice("Текст скопирован");
        }));
        add(button("Записать заново",false,()->request(clip==null?MESSAGE:VIDEO)));
        add(button("На главную",false,()->{draft=current();voice.stop();home();}));
        add(button("Очистить",false,()->{draft="";voice.stop();discardVideo();home();}));
        if(focus){message.requestFocus();message.post(()->getSystemService(InputMethodManager.class).showSoftInput(message,0));}
    }
    void preview(File out,boolean movie){
        busy=false;
        VideoView player=new VideoView(this);player.setVideoPath(out.getPath());
        player.setOnPreparedListener(mp->{if(foreground)player.start();});
        player.setOnErrorListener((mp,w,e)->{notice("Не удалось воспроизвести файл");return true;});
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        if(movie){
            int size=Math.min(dp(270),getResources().getDisplayMetrics().widthPixels-dp(110));
            LinearLayout.LayoutParams p=lp(size,size);p.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(player,p);
        }else panel.addView(player,1,1);
        panel.addView(button("Прослушать ещё раз",false,()->{player.seekTo(0);player.start();}));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(movie?"Видео с озвучкой":"Голосовое сообщение").setView(panel)
            .setPositiveButton("Поделиться",(d,w)->{
                Uri u=Outbox.uri(out);
                Intent intent=new Intent(Intent.ACTION_SEND).setType(movie?"video/mp4":"audio/mp4")
                    .putExtra(Intent.EXTRA_STREAM,u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("Брэйни",u));
                phone.launch(Intent.createChooser(intent,"Поделиться"));
            }).setNegativeButton("К тексту",(d,w)->out.delete()).create();
        dialog.setOnDismissListener(d->player.stopPlayback());dialog.show();
    }
    void missingVoice(){
        new AlertDialog.Builder(this).setTitle("Нужен русский голос")
            .setMessage("Установите русский голос для работы без интернета в настройках синтеза речи и снова откройте Брэйни.")
            .setPositiveButton("Настройки",(d,w)->phone.launch(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)))
            .setNegativeButton("Закрыть",null).show();
    }
    private void settings(){
        mode=-2;message=null;page("Мой голос");
        add(label("Прочитайте три фразы. По ним Брэйни оценит высоту голоса и покажет, какие слова он расслышал иначе.",17,false));
        add(button("Начать пробу голоса",true,()->{sample=0;measurements.clear();request(SAMPLE);}));
        if(profile.contains("hz"))add(label("Высота голоса в пробе — "+profile.getInt("hz",0)+" Гц",16,false));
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
    private final List<Integer> measurements=new ArrayList<>();
    private void sampleResult(String recognized,int hz){
        mode=-3;page("Проба "+(sample+1)+" из 3");
        String ref=PROMPTS[sample];
        add(label("Фраза для чтения",16,false));add(label(ref,21,true));
        add(label("Брэйни услышал",16,false));add(label(recognized.isEmpty()?"Не удалось разобрать слова":recognized,21,true));
        if(!recognized.isEmpty()){
            int errors=Speech.errors(ref,recognized);
            add(label("Расхождений в словах — "+errors+". Это проверка распознавания, а не диагноз.",16,false));
            if(errors>0)add(button("Настроить замену",false,()->rule(recognized,ref)));
        }
        add(button("Повторить пробу",false,()->request(SAMPLE)));
        add(button(sample==2?"Сохранить настройки":"Следующая фраза",true,()->{
            if(hz>0)measurements.add(hz);
            if(sample<2){sample++;request(SAMPLE);return;}
            if(!measurements.isEmpty()){
                Collections.sort(measurements);
                int pitch=measurements.get(measurements.size()/2);
                profile.edit().putInt("hz",pitch).apply();
                settings();voice.matchPitch(pitch);return;
            }
            settings();notice("Высота не определена. Настройте её вручную.");
        }));
        add(button("Вернуться к настройкам",false,this::settings));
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
