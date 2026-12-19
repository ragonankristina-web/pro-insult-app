package ru.brainy.assistant;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.Locale;

public final class BrainyKeyboard extends InputMethodService {
    private static final String[] RU={"йцукенгшщзхъ","фывапролджэ","ячсмитьбюё"};
    private static final String[] EN={"qwertyuiop","asdfghjkl","zxcvbnm"};
    private static final String[] NUM={"1234567890","-/:;()₽@&\"","!?+*=#_%'"};
    private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView hint;
    private Listener listener;
    private boolean latin,numbers,shift,recording,secure,compact;
    private int generation;
    private EditorInfo editor;
    private boolean sending,finishing;
    private static final int PLUM=0xff593888,SOFT=0xffe7dcf6,WHITE=0xffffffff;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

    @Override public void onCreate(){
        super.onCreate();
        listener=new Listener(this);
    }
    @Override public boolean onEvaluateFullscreenMode(){return false;}
    @Override public View onCreateInputView(){
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfff5f0fb);
        root.setPadding(dp(3),dp(4),dp(3),dp(4));
        render();
        return root;
    }
    @Override public void onStartInput(EditorInfo info,boolean restarting){
        super.onStartInput(info,restarting);
        cancel();
        editor=info;
        int kind=info.inputType&InputType.TYPE_MASK_CLASS;
        int variation=info.inputType&InputType.TYPE_MASK_VARIATION;
        secure=kind==InputType.TYPE_CLASS_NUMBER&&variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            kind==InputType.TYPE_CLASS_TEXT&&(variation==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD);
        numbers=kind==InputType.TYPE_CLASS_NUMBER||kind==InputType.TYPE_CLASS_PHONE||kind==InputType.TYPE_CLASS_DATETIME;
        latin=secure||variation==InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS||variation==InputType.TYPE_TEXT_VARIATION_URI;
        compact=false;shift=false;
        render();
    }
    @Override public void onStartInputView(EditorInfo info,boolean restarting){
        super.onStartInputView(info,restarting);render();
    }
    @Override public void onFinishInputView(boolean finishing){
        cancel();super.onFinishInputView(finishing);
    }
    @Override public void onFinishInput(){cancel();editor=null;super.onFinishInput();}
    @Override public void onWindowHidden(){cancel();super.onWindowHidden();}
    @Override public void onDestroy(){cancel();listener.close();super.onDestroy();}
    private void cancel(){
        generation++;
        if(listener!=null)listener.cancel();
        recording=false;sending=false;finishing=false;
        if(hint!=null)hint.setText("");
    }
    private LinearLayout line(int height){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(row,new LinearLayout.LayoutParams(-1,dp(height)));
        return row;
    }
    private Button key(LinearLayout row,String title,float weight,int background,Runnable action){
        Button b=new Button(this);
        b.setAllCaps(false);b.setText(title);b.setSingleLine(true);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinimumHeight(0);b.setMinHeight(0);b.setPadding(0,0,0,0);
        b.setTextColor(background==PLUM?WHITE:0xff312344);
        b.setAutoSizeTextTypeUniformWithConfiguration(11,title.length()==1?22:17,1,TypedValue.COMPLEX_UNIT_SP);
        GradientDrawable shape=new GradientDrawable();shape.setColor(background);shape.setCornerRadius(dp(10));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x447256ac),shape,null));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,weight);
        params.setMargins(dp(1),dp(2),dp(1),dp(2));row.addView(b,params);
        b.setOnClickListener(v->action.run());return b;
    }
    private void picker(){getSystemService(InputMethodManager.class).showInputMethodPicker();}
    private boolean canSend(){
        return editor!=null&&!secure&&(editor.imeOptions&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEND;
    }
    private boolean emptyField(InputConnection input){
        CharSequence before=input.getTextBeforeCursor(1,0),after=input.getTextAfterCursor(1,0);
        return before!=null&&after!=null&&before.length()==0&&after.length()==0&&TextUtils.isEmpty(input.getSelectedText(0));
    }
    private void render(){
        if(root==null)return;
        root.removeAllViews();
        LinearLayout header=line(40);
        ImageView avatar=new ImageView(this);avatar.setImageResource(R.drawable.brainy);
        header.addView(avatar,dp(38),dp(36));
        hint=new TextView(this);hint.setTextSize(15);hint.setTextColor(PLUM);hint.setMaxLines(2);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setText(secure?"Защищённое поле":recording?"Говорите…":"Брэйни");
        header.addView(hint,new LinearLayout.LayoutParams(0,-2,1));
        if(!recording){
            key(header,"Сменить",0.48f,SOFT,this::picker).setContentDescription("Сменить клавиатуру");
            key(header,"⌄",0.24f,SOFT,()->requestHideSelf(0)).setContentDescription("Скрыть клавиатуру");
        }
        if(recording){
            LinearLayout actions=line(58);
            key(actions,"Готово",1,PLUM,()->finishVoice(false));
            if(canSend())key(actions,"И отправить",1.35f,PLUM,()->finishVoice(true));
            key(actions,"Отмена",1,SOFT,()->{cancel();render();});
            return;
        }
        if(!secure){
            LinearLayout actions=line(51);
            key(actions,"Диктовать",1.45f,PLUM,this::dictate);
            key(actions,compact?"Буквы":"Фразы",1,SOFT,()->{compact=!compact;render();});
            if(canSend())key(actions,"Отправить",1.35f,PLUM,this::send);
        }
        if(compact){
            String[] phrases={"Да","Нет","Спасибо!","Мне нужно время","Повторите, пожалуйста","Я перезвоню"};
            for(int i=0;i<phrases.length;i+=2){
                LinearLayout row=line(55);
                for(int k=i;k<i+2;k++){
                    String phrase=phrases[k];
                    key(row,phrase,1,WHITE,()->insert(phrase));
                }
            }
        }else{
            int h=getResources().getConfiguration().screenHeightDp<480?36:48;
            for(String letters:numbers?NUM:latin?EN:RU){
                LinearLayout row=line(h);
                for(char ch:letters.toCharArray()){
                    String c=String.valueOf(ch);
                    String text=shift?c.toUpperCase(Locale.ROOT):c;
                    key(row,text,1,WHITE,()->{insert(text);if(shift){shift=false;render();}});
                }
            }
        }
        LinearLayout bar=line(50);
        if(!compact){
            key(bar,"⇧",1,shift?PLUM:SOFT,()->{shift=!shift;render();}).setContentDescription("Заглавные буквы");
            key(bar,numbers?"АБВ":"123",1.3f,SOFT,()->{numbers=!numbers;render();});
            key(bar,latin?"РУ":"EN",1,SOFT,()->{latin=!latin;numbers=false;render();});
        }
        key(bar,",",0.8f,WHITE,()->insert(","));
        key(bar,"Пробел",2.4f,WHITE,()->insert(" "));
        key(bar,".",0.8f,WHITE,()->insert("."));
        key(bar,"⌫",1.25f,SOFT,this::delete).setContentDescription("Удалить символ");
        key(bar,"↵",1,SOFT,this::enter).setContentDescription("Ввод");
    }
    private void insert(String text){
        InputConnection input=getCurrentInputConnection();
        if(input!=null)input.commitText(text,1);
    }
    private void delete(){
        InputConnection input=getCurrentInputConnection();
        if(input==null)return;
        if(!TextUtils.isEmpty(input.getSelectedText(0)))input.commitText("",1);
        else input.deleteSurroundingTextInCodePoints(1,0);
    }
    private void enter(){
        if(editor==null)return;
        int action=editor.imeOptions&EditorInfo.IME_MASK_ACTION;
        if(canSend()){send();return;}
        if(action==EditorInfo.IME_ACTION_NONE||action==EditorInfo.IME_ACTION_UNSPECIFIED||
                (editor.imeOptions&EditorInfo.IME_FLAG_NO_ENTER_ACTION)!=0)sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        else sendDefaultEditorAction(true);
    }
    private void send(){
        InputConnection input=getCurrentInputConnection();
        if(!canSend()||input==null)return;
        if(emptyField(input)){hint.setText("Сначала введите сообщение");return;}
        boolean accepted=input.performEditorAction(EditorInfo.IME_ACTION_SEND);
        hint.setText(accepted?"Проверьте отправку в чате":"Нажмите отправку в чате");
    }
    private void finishVoice(boolean sendAfter){
        if(!recording||finishing)return;
        InputConnection input=getCurrentInputConnection();
        if(sendAfter&&(input==null||!canSend()||!emptyField(input))){
            hint.setText("В поле есть текст. Выберите «Готово»");return;
        }
        sending=sendAfter;finishing=true;
        listener.finish();
        hint.setText("Обрабатываю…");
    }
    private void dictate(){
        if(editor==null||secure||recording)return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            startActivity(new Intent(this,MicrophoneAccess.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        final int id=++generation;
        final InputConnection input=getCurrentInputConnection();
        if(input==null)return;
        recording=true;render();hint.setText("Готовлю микрофон…");
        listener.start(false,new Listener.Callback(){
            private void display(String words){
                ui.post(()->{if(id==generation&&recording&&!finishing)hint.setText(words);});
            }
            public void ready(){display("Говорите…");}
            public void partial(String words,int seconds){display(words.isEmpty()?"Слушаю · "+seconds+" с":words);}
            public void failed(String reason){
                ui.post(()->{if(id==generation){cancel();render();hint.setText(reason);}});
            }
            public void done(String words,int pitch,int seconds){
                ui.post(()->{
                    if(id!=generation)return;
                    boolean sendNow=sending;
                    cancel();render();
                    if(secure||!isInputViewShown()||input!=getCurrentInputConnection())return;
                    String text=Speech.correct(words,getSharedPreferences("dictionary",0).getAll());
                    if(text.isEmpty()){hint.setText("Повторите фразу");return;}
                    if(sendNow&&(!canSend()||!emptyField(input))){
                        hint.setText("Поле изменилось. Повторите запись");return;
                    }
                    CharSequence previous=input.getTextBeforeCursor(1,0);
                    if(!TextUtils.isEmpty(previous)&&!Character.isWhitespace(previous.charAt(0)))text=" "+text;
                    if(!input.commitText(text,1)){hint.setText("Не удалось вставить текст");return;}
                    hint.setText("Текст вставлен. Проверьте чат");
                    if(sendNow)send();
                });
            }
        });
    }
}
