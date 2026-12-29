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
import static ru.brainy.assistant.KeyboardLayout.*;

public final class BrainyKeyboard extends InputMethodService {
    private android.content.SharedPreferences typing;
    private android.speech.tts.TextToSpeech speaker;
    private boolean playRequest,speakerReady,choosing,ready;
    private int hand,page;
    private Dictation review;
    private Learning learning;
    private Utterance source;
    private NeuralAsr.Result comparison;
    private boolean comparing;
    private boolean confirmLearning;
    private String spelling;
    private InputConnection reviewInput;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView hint;
    private Listener listener;
    private boolean latin,numbers,shift,recording,secure,compact;
    private int generation;
    private EditorInfo editor;
    private boolean sending,finishing;
    private EmojiCatalog emojis;
    private boolean emojiOpen,loadingEmoji,allTones,showCategories,closed;
    private String category=EmojiCatalog.BRAINY;
    private boolean stickerPanel;
    private Stickers.Face selectedSticker;
    private TextView suggestion;
    private final Runnable suggestLater=this::updateSticker;
    private final android.util.LruCache<String,android.graphics.Bitmap> icons=new android.util.LruCache<>(64);
    private static final int PLUM=0xff593888,SOFT=0xffe7dcf6,WHITE=0xffffffff;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

    @Override public void onCreate(){
        super.onCreate();
        typing=getSharedPreferences(STORE,0);
        learning=new Learning(this);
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
        compact=false;shift=false;choosing=false;page=0;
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
    @Override public void onDestroy(){closed=true;cancel();listener.close();if(speaker!=null){speaker.shutdown();speaker=null;}super.onDestroy();}
    private void cancel(){
        ui.removeCallbacks(suggestLater);
        suggestion=null;stickerPanel=false;selectedSticker=null;
        stopRecording();review=null;reviewInput=null;stopPlayback();choosing=false;
        comparison=null;comparing=false;
        source=null;spelling=null;confirmLearning=false;emojiOpen=false;
    }
    private void stopRecording(){
        ready=false;
        generation++;
        if(listener!=null)listener.cancel();
        recording=false;sending=false;finishing=false;
        if(hint!=null)hint.setText("");
    }
    private boolean small(){return getResources().getConfiguration().screenHeightDp<480;}
    private LinearLayout line(int height){
        if(small())height=Math.max(29,Math.min(36,getResources().getConfiguration().screenHeightDp/10));
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(row,new LinearLayout.LayoutParams(-1,dp(height)));
        return row;
    }
    private Button action(LinearLayout row,String title,float weight,int background,Runnable task){
        Button b=key(row,title,weight,background,task);
        if(hand==RIGHT){row.removeView(b);row.addView(b,0);}
        return b;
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
        return editor!=null&&!secure&&(editor.imeOptions&EditorInfo.IME_FLAG_NO_ENTER_ACTION)==0&&
            (editor.imeOptions&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEND;
    }
    private boolean emptyField(InputConnection input){
        CharSequence before=input.getTextBeforeCursor(1,0),after=input.getTextAfterCursor(1,0);
        return before!=null&&after!=null&&before.length()==0&&after.length()==0&&TextUtils.isEmpty(input.getSelectedText(0));
    }
    private void render(){
        if(root==null)return;
        ui.removeCallbacks(suggestLater);suggestion=null;
        hand=KeyboardLayout.hand(typing.getInt(HAND,BOTH));
        root.removeAllViews();
        int width=root.getWidth()>0?Math.round(root.getWidth()/getResources().getDisplayMetrics().density):
            getResources().getConfiguration().screenWidthDp;
        int inset=dp(KeyboardLayout.inset(width,hand));
        root.setPadding(dp(3)+(hand==RIGHT?inset:0),dp(3),dp(3)+(hand==LEFT?inset:0),dp(3));
        if(stickerPanel&&allowStickers()){renderStickers();return;}
        if(emojiOpen&&!secure){emojiPanel(width-inset-6);return;}
        LinearLayout header=line(50);
        hint=new TextView(this);hint.setTextSize(15);hint.setTextColor(PLUM);hint.setMaxLines(2);
        hint.setGravity(Gravity.CENTER_VERTICAL);hint.setEllipsize(TextUtils.TruncateAt.END);
        ChatApp app=editor==null?null:ChatApp.installedClient(editor.packageName);
        hint.setText(secure?"Защищённое поле":recording?"Говорите…":review!=null?"Проверьте текст":
            app!=null?app.label:"Брэйни");
        if(spelling!=null){
            header.addView(hint,new LinearLayout.LayoutParams(0,-1,1));
            hint.setText(spelling.isEmpty()?"Введите одно слово":spelling);
            LinearLayout actions=line(51);
            action(actions,"Заменить",1,PLUM,()->{
                if(spelling.isEmpty()){hint.setText("Введите слово");return;}
                review.replace(spelling);spelling=null;shift=false;render();
            });
            action(actions,"Отмена",1,SOFT,()->{spelling=null;shift=false;render();});
            letters();
            return;
        }
        if(recording||review!=null){
            header.addView(hint,new LinearLayout.LayoutParams(0,-1,1));
            if(recording){
                LinearLayout actions=line(60);
                action(actions,"Готово",1,PLUM,()->finishVoice(false)).setEnabled(ready&&!finishing);
                action(actions,"Отмена",1,SOFT,()->{stopRecording();render();});
                if(review==null&&canSend()&&typing.getBoolean(FAST,false)&&
                        getCurrentInputConnection()!=null&&emptyField(getCurrentInputConnection()))
                    key(line(52),"Сразу отправить",1,SOFT,()->finishVoice(true)).setEnabled(ready&&!finishing);
                return;
            }
            if(comparing&&comparison!=null){compareReview();return;}
            if(confirmLearning)confirmExample();else{
                if(comparison!=null&&!comparison.alternative.isEmpty())
                    action(header,"Сверить",0.65f,SOFT,()->{stopPlayback();comparing=true;render();});
                showReview();
            }
            return;
        }
        action(header,"Рука",0.76f,hand==BOTH?SOFT:PLUM,()->{choosing=!choosing;render();})
            .setContentDescription("Выбрать руку. Сейчас "+HANDS[hand]);
        header.addView(hint,hand==RIGHT?0:1,new LinearLayout.LayoutParams(0,-1,1.15f));
        action(header,"Сменить",0.9f,SOFT,this::picker).setContentDescription("Сменить клавиатуру");
        action(header,"⌄",0.54f,SOFT,()->requestHideSelf(0)).setContentDescription("Скрыть клавиатуру");
        if(choosing){
            for(int i=0;i<HANDS.length;i++){
                int choice=i;
                key(line(55),HANDS[i],1,hand==i?PLUM:WHITE,()->{
                    typing.edit().putInt(HAND,choice).apply();choosing=false;page=0;render();
                });
            }
            return;
        }
        if(!secure){
            if(allowStickers()){
                suggestion=hint;
                suggestion.setGravity(Gravity.CENTER);
                suggestion.setBackgroundColor(WHITE);
                suggestion.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,TypedValue.COMPLEX_UNIT_SP);
                StickerViews.suggest(suggestion,null,true,this::showSticker,()->showSticker(null));
                scheduleSticker();
            }
            LinearLayout actions=line(54);
            action(actions,"Диктовать",1.4f,PLUM,this::dictate);
            action(actions,compact?"Буквы":"Фразы",1,SOFT,()->{compact=!compact;render();});
            Button emojiButton=action(actions,"😊",0.84f,SOFT,this::openEmoji);
            emojiButton.setContentDescription("Смайлики и эмодзи");
            emojiButton.setAutoSizeTextTypeUniformWithConfiguration(15,26,1,TypedValue.COMPLEX_UNIT_SP);
            if(canSend())action(actions,"Отправить",1.3f,SOFT,this::send);
        }
        letters();
    }
    private boolean allowStickers(){
        if(editor==null||secure||getPackageName().equals(editor.packageName)||
            (editor.inputType&InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT)return false;
        int v=editor.inputType&InputType.TYPE_MASK_VARIATION;
        return v==InputType.TYPE_TEXT_VARIATION_NORMAL||v==InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE||
            v==InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE||v==InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT;
    }
    private void scheduleSticker(){
        ui.removeCallbacks(suggestLater);
        if(suggestion!=null&&allowStickers()&&typing.getBoolean(Stickers.ENABLED,true)&&
            (editor.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0&&
            (editor.inputType&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0)ui.postDelayed(suggestLater,180);
    }
    @Override public void onUpdateSelection(int a,int b,int start,int end,int from,int to){
        super.onUpdateSelection(a,b,start,end,from,to);
        scheduleSticker();
    }
    private void updateSticker(){
        InputConnection input=getCurrentInputConnection();
        if(!allowStickers()||input==null||suggestion==null||!isInputViewShown())return;
        CharSequence text=input.getTextBeforeCursor(Stickers.LIMIT,0);
        Stickers.Face face=Stickers.suggest(text);
        if(input!=getCurrentInputConnection()||suggestion==null)return;
        StickerViews.suggest(suggestion,face,true,this::showSticker,()->showSticker(null));
        suggestion.setGravity(Gravity.CENTER);
        int pad=face==null?0:Math.max(0,(suggestion.getWidth()-dp(48))/2);
        suggestion.setPadding(pad,0,0,0);
    }
    private void showSticker(Stickers.Face face){
        if(!allowStickers()||review!=null||recording)return;
        stickerPanel=true;selectedSticker=face;emojiOpen=false;render();
    }
    private void closeStickers(){
        selectedSticker=null;stickerPanel=false;render();
    }
    private boolean acceptsSticker(){
        if(!allowStickers()||editor.contentMimeTypes==null)return false;
        for(String mime:editor.contentMimeTypes)
            if(mime!=null&&android.content.ClipDescription.compareMimeTypes("image/png",mime))return true;
        return false;
    }
    private void renderStickers(){
        LinearLayout tools=line(51);
        action(tools,"К буквам",1,PLUM,this::closeStickers);
        action(tools,"Все стикеры",1.3f,SOFT,()->showSticker(null));
        if(selectedSticker==null){
            int height=small()?53:82;
            root.addView(StickerViews.gallery(this,height,this::showSticker),new LinearLayout.LayoutParams(-1,dp(height*3)));
            return;
        }
        Stickers.Face face=selectedSticker;
        InputConnection target=getCurrentInputConnection();
        boolean direct=acceptsSticker()&&target!=null;
        TextView title=new TextView(this);title.setGravity(Gravity.CENTER);
        title.setTextColor(PLUM);title.setTextSize(15);
        title.setText(face.label+(direct?" · Чат может сразу отправить картинку":" · Выберите чат вручную"));
        root.addView(title);
        root.addView(StickerViews.preview(this,face),new LinearLayout.LayoutParams(-1,dp(small()?85:145)));
        LinearLayout buttons=line(56);
        if(direct)action(buttons,"Передать в чат",1.4f,PLUM,()->{
            if(!isInputViewShown()||!acceptsSticker()||target!=getCurrentInputConnection()||face!=selectedSticker)return;
            try{
                android.net.Uri uri=StickerViews.uri(this,face);
                android.content.ClipDescription desc=new android.content.ClipDescription(face.label,new String[]{"image/png"});
                android.view.inputmethod.InputContentInfo content=new android.view.inputmethod.InputContentInfo(uri,desc,null);
                if(target.commitContent(content,InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,null)){
                    closeStickers();return;
                }
            }catch(java.io.IOException|RuntimeException ignored){}
            title.setText("Не удалось передать. Нажмите «Поделиться».");
        });
        action(buttons,"Поделиться",1.15f,direct?SOFT:PLUM,()->{
            if(allowStickers()&&face==selectedSticker&&isInputViewShown())StickerViews.share(this,face);
        });
    }
    private void openEmoji(){
        if(secure||editor==null||recording||review!=null)return;
        emojiOpen=true;compact=false;showCategories=false;allTones=false;
        category=EmojiCatalog.BRAINY;
        if(emojis==null&&!loadingEmoji){
            loadingEmoji=true;
            new Thread(()->{
                try(java.io.InputStream index=getAssets().open("emoji.tsv");
                    java.io.InputStream data=getAssets().open("emoji.bin")){
                    EmojiCatalog loaded=new EmojiCatalog(index,data);
                    ui.post(()->{if(!closed){loadingEmoji=false;emojis=loaded;if(emojiOpen)render();}});
                }catch(java.io.IOException|RuntimeException failure){
                    ui.post(()->{
                        if(closed)return;
                        loadingEmoji=false;
                        if(emojiOpen){emojiOpen=false;render();hint.setText("Смайлики недоступны");}
                    });
                }
            },"emoji").start();
        }
        render();
    }
    private void selectGroup(String name){
        category=name;allTones=false;showCategories=false;render();
    }
    private void emojiPanel(int width){
        LinearLayout tools=line(52);
        action(tools,"АБВ",1,PLUM,()->{emojiOpen=false;numbers=false;latin=false;page=0;render();})
            .setContentDescription("Вернуться к буквам");
        action(tools,showCategories?"Назад":"Разделы",1.7f,SOFT,()->{showCategories=!showCategories;render();});
        action(tools,"⌫",1,SOFT,this::delete).setContentDescription("Удалить символ");
        hint=new TextView(this);hint.setTextSize(15);hint.setTextColor(PLUM);hint.setGravity(Gravity.CENTER);
        if(emojis==null){hint.setText("Загружаю смайлики…");line(55).addView(hint,-1,-1);return;}
        java.util.List<String> sections=new java.util.ArrayList<>(emojis.groups.keySet());
        if(showCategories){
            LinearLayout row=null;
            for(int i=0;i<sections.size();i++){
                if(i%4==0)row=line(54);
                String name=sections.get(i);
                key(row,name.equals(EmojiCatalog.BRAINY)?"Улыбки":name,1,name.equals(category)?PLUM:WHITE,()->selectGroup(name));
            }
            return;
        }
        int i=sections.indexOf(category),n=sections.size();
        LinearLayout top=line(50);
        key(top,"‹",0.75f,SOFT,()->selectGroup(sections.get((i+n-1)%n))).setContentDescription("Предыдущий раздел");
        hint.setText(category.equals(EmojiCatalog.BRAINY)?"Улыбки":category);top.addView(hint,new LinearLayout.LayoutParams(0,-1,2.1f));
        boolean hasTones=false;
        java.util.List<EmojiCatalog.Item> visible=new java.util.ArrayList<>();
        boolean privateField=editor==null||(editor.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0;
        for(EmojiCatalog.Item item:emojis.groups.get(category)){
            if(privateField&&category.equals(EmojiCatalog.RECENT))break;
            hasTones|=item.tone;
            if(!item.tone||allTones||category.equals(EmojiCatalog.RECENT))visible.add(item);
        }
        if(hasTones&&!category.equals(EmojiCatalog.RECENT))
            key(top,"Все тона",1.5f,allTones?PLUM:SOFT,()->{allTones=!allTones;render();}).setSelected(allTones);
        key(top,"›",0.75f,SOFT,()->selectGroup(sections.get((i+1)%n))).setContentDescription("Следующий раздел");
        if(visible.isEmpty()){
            TextView empty=new TextView(this);empty.setText(privateField?"Недавние скрыты в этом поле":"Здесь появятся выбранные смайлики");
            empty.setTextColor(PLUM);empty.setGravity(Gravity.CENTER);line(54).addView(empty,-1,-1);return;
        }
        boolean faces=category.equals(EmojiCatalog.BRAINY);
        int height=small()?Math.max(32,Math.min(43,getResources().getConfiguration().screenHeightDp/8)):55;
        GridView grid=new GridView(this);
        grid.setNumColumns(faces?4:Math.max(3,Math.min(9,width/50)));
        grid.setVerticalScrollBarEnabled(true);grid.setScrollbarFadingEnabled(false);
        grid.setSelector(android.R.drawable.list_selector_background);
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return visible.size();}
            public EmojiCatalog.Item getItem(int position){return visible.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int position,View recycled,android.view.ViewGroup parent){
                ImageView view=recycled==null?new ImageView(BrainyKeyboard.this):(ImageView)recycled;
                view.setLayoutParams(new AbsListView.LayoutParams(-1,dp(height)));
                view.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int pad=dp(faces?1:6);view.setPadding(pad,pad,pad,pad);
                EmojiCatalog.Item item=getItem(position);
                {
                    android.graphics.Bitmap image=icons.get(item.text);
                    if(image==null){
                        image=android.graphics.BitmapFactory.decodeByteArray(emojis.images,item.offset,item.size);
                        if(image!=null)icons.put(item.text,image);
                    }
                    view.setImageBitmap(image);
                }
                view.setContentDescription(item.label);
                return view;
            }
        });
        grid.setOnItemClickListener((parent,v,position,id)->{
            InputConnection input=getCurrentInputConnection();
            if(secure||!emojiOpen||input==null||!isInputViewShown()||!grid.isAttachedToWindow())return;
            EmojiCatalog.Item item=visible.get(position);
            if(input.commitText(item.text,1)){
                if(!privateField)emojis.remember(item);
                hint.announceForAccessibility(item.label);
            }else hint.setText("Не вставлено");
        });
        root.addView(grid,new LinearLayout.LayoutParams(-1,dp(height*3)));
    }
    private void letters(){
        int mode=numbers?2:latin?1:0;
        if(compact){
            ScrollView scroll=new ScrollView(this);
            LinearLayout phrases=new LinearLayout(this);
            phrases.setOrientation(LinearLayout.VERTICAL);scroll.addView(phrases);
            root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(small()?102:174)));
            for(int i=0;i<PHRASES.length;i++){
                String phrase=typing.getString("phrase."+i,PHRASES[i]);
                LinearLayout row=new LinearLayout(this);phrases.addView(row,new LinearLayout.LayoutParams(-1,dp(56)));
                Button reply=key(row,phrase,1,WHITE,()->insertSpaced(phrase));
                reply.setSingleLine(false);reply.setMaxLines(2);
            }
        }else{
            if(hand!=BOTH){
                LinearLayout pages=line(51);
                for(int i=0;i<2;i++){
                    int next=i;
                    key(pages,PAGES[mode][i],1,page==i?PLUM:SOFT,()->{page=next;render();}).setSelected(i==page);
                }
                if(spelling==null){
                    key(pages,",",0.55f,WHITE,()->insert(","));
                    key(pages,".",0.55f,WHITE,()->insert("."));
                }
            }
            for(String letters:KeyboardLayout.keys(hand,mode,page)){
                LinearLayout row=line(hand==BOTH?48:53);
                for(char ch:letters.toCharArray()){
                    if(spelling!=null&&!Character.isLetter(ch))continue;
                    String c=String.valueOf(ch);
                    String text=shift?c.toUpperCase(Locale.ROOT):c;
                    key(row,text,1,WHITE,()->{insert(text);if(shift){shift=false;render();}});
                }
            }
        }
        LinearLayout bar=line(53);
        if(spelling!=null){
            action(bar,"⌫",1,SOFT,this::delete).setContentDescription("Удалить букву");
            action(bar,"⇧",1,shift?PLUM:SOFT,()->{shift=!shift;render();}).setContentDescription("Заглавные буквы");
            return;
        }
        if(!compact){
            key(bar,"⇧",1,shift?PLUM:SOFT,()->{shift=!shift;render();}).setContentDescription("Заглавные буквы");
            key(bar,numbers?"АБВ":"123",1.1f,SOFT,()->{numbers=!numbers;page=0;render();});
            key(bar,latin?"РУ":"EN",1,SOFT,()->{latin=!latin;numbers=false;page=0;render();});
        }
        if(hand==BOTH||compact)key(bar,",",0.8f,WHITE,()->insert(","));
        key(bar,"Пробел",hand==BOTH?2.4f:1.55f,WHITE,()->insert(" "));
        if(hand==BOTH||compact)key(bar,".",0.8f,WHITE,()->insert("."));
        Button remove=key(bar,"⌫",1.15f,SOFT,this::delete);
        remove.setContentDescription("Удалить символ");
        if(hand==LEFT){bar.removeView(remove);bar.addView(remove,0);}
        key(bar,canSend()?"➤":"↵",1,SOFT,this::enter).setContentDescription(canSend()?"Отправить":"Ввод");
    }
    private Utterance.Word selectedWord(){
        return source==null||review==null||!learning.enabled()?null:source.at(review.original());
    }
    private void confirmExample(){
        Utterance.Word word=selectedWord();
        if(word==null||!word.canLearn(review.current())){
            confirmLearning=false;showReview();return;
        }
        hint.setText(word.label(review.current()));
        TextView info=new TextView(this);
        info.setText("Сохранить слово и признаки его звучания на этом телефоне? Запись целиком не сохраняется.");
        info.setTextSize(17);info.setTextColor(0xff312344);
        info.setPadding(dp(8),dp(10),dp(8),dp(10));root.addView(info);
        key(line(55),"Запомнить пример",1,PLUM,()->{
            String result=learning.remember(word,review.current());
            confirmLearning=false;render();hint.setText(result);hint.announceForAccessibility(result);
        });
        key(line(52),"Не сохранять",1,SOFT,()->{confirmLearning=false;render();});
    }
    private void compareReview(){
        hint.setText("Проверьте имена, числа и частицу «не»");
        ScrollView scroll=new ScrollView(this);
        TextView both=new TextView(this);
        both.setTextSize(20);both.setTextColor(PLUM);both.setBackgroundColor(WHITE);
        both.setPadding(dp(12),dp(10),dp(12),dp(10));
        both.setText("Ваш черновик\n"+review.text()+"\n\nWhisper\n"+comparison.alternative);
        scroll.addView(both);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(small()?110:180)));
        LinearLayout row=line(58);
        action(row,"Оставить свой",1,SOFT,()->{comparing=false;render();});
        action(row,"Взять Whisper",1,PLUM,()->{
            String other=comparison.alternative;
            if(source!=null&&!source.samePositions(other))source=null;
            review=new Dictation(other);comparison=null;comparing=false;render();
        });
    }
    private void showReview(){
        Dictation d=review;
        ScrollView scroll=new ScrollView(this);
        TextView sentence=new TextView(this);sentence.setTextSize(21);
        sentence.setTextColor(0xff312344);sentence.setPadding(dp(12),dp(10),dp(12),dp(10));
        sentence.setBackgroundColor(WHITE);
        android.text.SpannableString words=new android.text.SpannableString(d.text());
        int from=d.offset();
        if(source!=null&&learning.enabled()){
            int pos=0;
            for(int i=0;i<d.size();i++){
                Utterance.Word w=source.at(d.originAt(i));
                if(w!=null&&w.match!=null)words.setSpan(new android.text.style.UnderlineSpan(),pos,
                    pos+d.wordAt(i).length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                pos+=d.wordAt(i).length()+1;
            }
        }
        words.setSpan(new android.text.style.BackgroundColorSpan(0xffe3ceff),from,
            from+d.current().length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sentence.setText(words);
        sentence.setContentDescription("Текст сообщения. "+d.text()+". Выбрано слово "+d.current());
        sentence.setOnClickListener(v->hint.announceForAccessibility(hint.getText()));
        sentence.setOnTouchListener((v,e)->{
            if(e.getAction()==android.view.MotionEvent.ACTION_UP){
                int pos=sentence.getOffsetForPosition(e.getX(),e.getY());
                if(pos>=0){
                    int index=0;
                    for(int i=0;i<pos&&i<words.length();i++)if(words.charAt(i)==' ')index++;
                    d.select(index);render();
                }
                v.performClick();
            }
            return true;
        });
        scroll.addView(sentence);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(small()?55:93)));
        sentence.post(()->{
            android.text.Layout layout=sentence.getLayout();
            if(layout!=null)scroll.scrollTo(0,Math.max(0,layout.getLineTop(layout.getLineForOffset(from))-dp(12)));
        });
        hint.setText("Слово "+(d.index()+1)+" из "+d.size()+" · "+d.current());
        if(comparison!=null&&comparison.alternative.isEmpty())
            hint.setText(comparison.status+"\n"+hint.getText());
        LinearLayout replace=line(55);
        key(replace,"‹",0.65f,SOFT,()->{d.select(d.index()-1);render();}).setContentDescription("Предыдущее слово");
        key(replace,"Повторить слово",2.4f,PLUM,this::dictate);
        key(replace,"›",0.65f,SOFT,()->{d.select(d.index()+1);render();}).setContentDescription("Следующее слово");
        LinearLayout learn=line(52);
        action(learn,"Ввести слово",1.3f,SOFT,()->{
            stopPlayback();spelling="";latin=false;numbers=false;shift=false;page=0;compact=false;render();
        });
        Utterance.Word word=selectedWord();
        if(word!=null){
            if(word.match!=null){
                if(word.match.phonetic)hint.setText("Варианты · "+word.heard+" / "+word.match.word);
                String other=word.heard.equals(d.current())?word.match.word:word.heard;
                Button suggestion=action(learn,"«"+other+"»",1.5f,SOFT,()->{
                    stopPlayback();d.replace(other);render();
                });
                suggestion.setContentDescription("Заменить на "+other);
            }
            if(word.canLearn(d.current()))action(learn,word.heard.equals(d.current())?"Так верно":"Запомнить",1.25f,PLUM,()->{
                stopPlayback();confirmLearning=true;render();
            });
        }
        LinearLayout edits=line(54);
        action(edits,"Послушать",1.3f,SOFT,this::listenBack);
        if(d.size()>1)action(edits,"Удалить",1,SOFT,()->{stopPlayback();d.replace("");render();});
        if(d.canUndo())action(edits,"Вернуть",1,SOFT,()->{stopPlayback();d.undo();render();});
        LinearLayout actions=line(58);
        action(actions,"Вставить",1.25f,PLUM,()->commitReview(false));
        action(actions,"Отмена",1,SOFT,()->{cancel();render();});
    }
    private void stopPlayback(){
        playRequest=false;
        if(speaker!=null)speaker.stop();
    }
    private void listenBack(){
        if(review==null||secure||recording)return;
        if(speaker==null){
            hint.setText("Готовлю голос…");playRequest=true;
            speaker=new android.speech.tts.TextToSpeech(this,status->ui.post(()->{
                if(speaker==null)return;
                speakerReady=status==android.speech.tts.TextToSpeech.SUCCESS;
                if(playRequest&&speakerReady)listenBack();
                else if(playRequest)hint.setText("Голос недоступен");
            }));
            return;
        }
        if(!speakerReady){hint.setText("Голос пока недоступен");return;}
        playRequest=false;
        android.content.SharedPreferences prefs=getSharedPreferences("voice",0);
        java.util.Set<android.speech.tts.Voice> voices=speaker.getVoices();
        android.speech.tts.Voice chosen=null;
        if(voices!=null)for(android.speech.tts.Voice v:voices){
            if(!"ru".equals(v.getLocale().getLanguage())||v.isNetworkConnectionRequired()||
                (v.getFeatures()!=null&&v.getFeatures().contains(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))continue;
            chosen=v;
            if(v.getName().equals(prefs.getString("name","")))break;
        }
        if(chosen==null||speaker.setVoice(chosen)!=android.speech.tts.TextToSpeech.SUCCESS){
            hint.setText("Нужен русский голос офлайн");return;
        }
        speaker.setPitch(prefs.getInt("pitch",100)/100f);speaker.setSpeechRate(prefs.getInt("tempo",95)/100f);
        if(speaker.speak(review.text(),android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"review")<0)
            hint.setText("Не удалось озвучить");
        else hint.setText("Проверьте текст");
    }
    private boolean insertSpaced(String text){
        InputConnection input=getCurrentInputConnection();
        boolean committed=input!=null&&input.commitText(Dictation.spaced(text,input.getTextBeforeCursor(1,0),
            input.getTextAfterCursor(1,0)),1);
        if(committed)scheduleSticker();
        return committed;
    }
    private void commitReview(boolean sendNow){
        InputConnection input=getCurrentInputConnection();
        if(review==null||secure||input==null||input!=reviewInput||!isInputViewShown()){
            cancel();render();return;
        }
        if(sendNow&&(!canSend()||!emptyField(input))){
            render();hint.setText("Поле изменилось. Проверьте текст");return;
        }
        String text=review.text();
        if(!insertSpaced(text)){render();hint.setText("Не удалось вставить текст");return;}
        cancel();render();
        if(sendNow){
            if(input==getCurrentInputConnection()&&TextUtils.equals(text,input.getTextBeforeCursor(text.length()+1,0))&&
                TextUtils.equals("",input.getTextAfterCursor(1,0)))send();
            else hint.setText("Проверьте текст в чате");
        }else hint.setText("Вставлено");
    }
    private void insert(String text){
        if(spelling!=null){
            if(spelling.length()<30&&text.matches("[А-Яа-яЁё]")){
                spelling+=text;hint.setText(spelling);
            }
            return;
        }
        InputConnection input=getCurrentInputConnection();
        if(input!=null&&input.commitText(text,1))scheduleSticker();
    }
    private void delete(){
        if(spelling!=null){
            if(!spelling.isEmpty())spelling=spelling.substring(0,spelling.length()-1);
            hint.setText(spelling.isEmpty()?"Введите одно слово":spelling);
            return;
        }
        InputConnection input=getCurrentInputConnection();
        if(input==null)return;
        if(!TextUtils.isEmpty(input.getSelectedText(0)))input.commitText("",1);
        else input.deleteSurroundingTextInCodePoints(secure?1:EmojiCatalog.deleteCount(input.getTextBeforeCursor(48,0)),0);
        scheduleSticker();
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
        if(!recording||!ready||finishing)return;
        InputConnection input=getCurrentInputConnection();
        if(sendAfter&&(input==null||!canSend()||!emptyField(input))){
            hint.setText("В поле есть текст. Выберите «Готово»");return;
        }
        sending=sendAfter;finishing=true;
        if(sendAfter)listener.finishFast();else listener.finish();
        hint.setText("Обрабатываю…");
    }
    private void dictate(){
        if(editor==null||secure||recording)return;
        stopPlayback();
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            startActivity(new Intent(this,MicrophoneAccess.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        final int id=++generation;
        final InputConnection input=getCurrentInputConnection();
        if(input==null)return;
        ready=false;recording=true;render();hint.setText("Готовлю микрофон…");
        boolean allowLearning=(editor.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0;
        listener.start(false,review==null,allowLearning,new Listener.Callback(){
            private void display(String words){
                ui.post(()->{if(id==generation&&recording&&!finishing)hint.setText(words);});
            }
            public void ready(){ui.post(()->{if(id==generation&&recording){ready=true;render();
                hint.setText(review==null?"Говорите…":"Произнесите замену");}});}
            public void partial(String words,int seconds){display(words.isEmpty()?"Слушаю · "+seconds+" с":words);}
            public void failed(String reason){
                ui.post(()->{if(id==generation){stopRecording();render();hint.setText(reason);}});
            }
            public void processing(String label){
                ui.post(()->{if(id==generation&&recording){
                    finishing=true;ready=false;render();hint.setText(label);
                }});
            }
            public void done(String words,int pitch,int seconds,Utterance speech,NeuralAsr.Result check){
                ui.post(()->{
                    if(id!=generation)return;
                    boolean sendNow=sending;
                    stopRecording();
                    if(secure||!isInputViewShown()||input!=getCurrentInputConnection()){cancel();render();return;}
                    String text=Speech.correct(words,getSharedPreferences("dictionary",0).getAll());
                    if(text.isEmpty()){render();hint.setText("Не расслышал. Повторите");return;}
                    if(review==null){
                        source=sendNow||!learning.enabled()?null:speech;
                        comparison=sendNow?null:check;
                        if(source!=null)text=source.prepare(text,learning.automatic());
                        review=new Dictation(text);reviewInput=input;
                        if(source!=null&&source.firstMatch()>=0)review.select(source.firstMatch());
                    }else review.replace(text);
                    if(sendNow)commitReview(true);
                    else render();
                });
            }
        });
    }
}
