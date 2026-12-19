package ru.brainy.assistant;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static ru.brainy.assistant.BubblePosition.*;

public final class FloatingBrainy extends Service {
    private static final String CHANNEL="floating_brainy", STOP="ru.brainy.assistant.HIDE";
    private static FloatingBrainy active;
    private static boolean inside;
    private ImageButton button;
    private WindowManager windows;
    private WindowManager.LayoutParams layout;
    private SharedPreferences prefs;
    private int maxX,maxY,downX,downY,slop;
    private float startX,startY;
    private boolean moving,observing;
    private final BroadcastReceiver lock=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))hide();
            else refresh();
        }
    };
    static boolean running(){return active!=null;}
    static void inApp(boolean visible){
        inside=visible;
        if(active!=null)active.refresh();
    }
    private int dp(int size){return Math.round(size*getResources().getDisplayMetrics().density);}
    @Override public android.os.IBinder onBind(Intent intent){return null;}

    private Notification notification(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Плавающий Брэйни",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);manager.createNotificationChannel(channel);
        PendingIntent stop=PendingIntent.getService(this,12,new Intent(this,FloatingBrainy.class)
            .setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent show=PendingIntent.getActivity(this,13,open(),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.notice_brainy)
            .setContentTitle("Плавающий Брэйни").setContentText("Коснитесь персонажа, чтобы открыть помощника")
            .setContentIntent(show).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Убрать",stop).build())
            .build();
    }
    private Intent open(){
        return new Intent(this,MainActivity.class).setAction("ru.brainy.assistant.OPEN")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&STOP.equals(intent.getAction())){
            stopSelf();return START_NOT_STICKY;
        }
        try{
            startForeground(81,notification());
            if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
            if(button==null){
                prefs=getSharedPreferences("floating",MODE_PRIVATE);
                Context windowContext=this;
                if(Build.VERSION.SDK_INT>=30){
                    Display display=getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                    windowContext=createDisplayContext(display).createWindowContext(
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
                }
                windows=windowContext.getSystemService(WindowManager.class);
                slop=ViewConfiguration.get(this).getScaledTouchSlop();
                setup(windowContext);
                IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
                filter.addAction(Intent.ACTION_USER_PRESENT);filter.addAction(Intent.ACTION_SCREEN_ON);
                if(Build.VERSION.SDK_INT>=33)registerReceiver(lock,filter,Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(lock,filter);
                observing=true;
            }
            active=this;refresh();
        }catch(RuntimeException failure){fail();}
        return START_NOT_STICKY;
    }
    private void setup(Context windowContext){
        button=new ImageButton(windowContext);
        button.setContentDescription("Открыть Брэйни");
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setImageResource(R.drawable.brainy);
        button.setPadding(dp(6),dp(4),dp(6),dp(4));
        GradientDrawable bg=new GradientDrawable();bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xfff5eaff);bg.setStroke(dp(2),0xff8555b0);button.setBackground(bg);
        button.setOnClickListener(v->{
            if(getSystemService(KeyguardManager.class).isKeyguardLocked())return;
            try{startActivity(open());}
            catch(RuntimeException e){Toast.makeText(this,"Откройте Брэйни из списка приложений",Toast.LENGTH_SHORT).show();}
        });
        button.setOnTouchListener((v,event)->gesture(event));
        layout=new WindowManager.LayoutParams(dp(68),dp(68),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        layout.gravity=Gravity.TOP|Gravity.LEFT;
        layout.setTitle("Плавающий Брэйни");
        layout.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
        position();
    }
    private void position(){
        android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
        int width=metrics.widthPixels,height=metrics.heightPixels;
        if(Build.VERSION.SDK_INT>=30){
            WindowMetrics bounds=windows.getCurrentWindowMetrics();
            android.graphics.Insets insets=bounds.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            width=bounds.getBounds().width()-insets.left-insets.right;
            height=bounds.getBounds().height()-insets.top-insets.bottom;
        }
        maxX=Math.max(0,width-layout.width);maxY=Math.max(0,height-layout.height);
        int hand=getSharedPreferences(KeyboardLayout.STORE,0).getInt(KeyboardLayout.HAND,0);
        layout.x=restore(prefs.getFloat("x",hand==KeyboardLayout.LEFT?0.03f:0.97f),maxX);
        layout.y=restore(prefs.getFloat("y",0.57f),maxY);
    }
    private boolean gesture(MotionEvent e){
        float dx=e.getRawX()-startX,dy=e.getRawY()-startY;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                startX=e.getRawX();startY=e.getRawY();downX=layout.x;downY=layout.y;
                moving=false;button.setPressed(true);return true;
            case MotionEvent.ACTION_MOVE:
                moving|=drag(dx,dy,slop);
                if(moving){
                    button.setPressed(false);
                    layout.x=limit(downX+Math.round(dx),maxX);
                    layout.y=limit(downY+Math.round(dy),maxY);
                    update();
                }
                return true;
            case MotionEvent.ACTION_UP:
                button.setPressed(false);
                if(moving)prefs.edit().putFloat("x",save(layout.x,maxX)).putFloat("y",save(layout.y,maxY)).apply();
                else if(!drag(dx,dy,slop))button.performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                button.setPressed(false);position();update();return true;
            default:return true;
        }
    }
    private void refresh(){
        if(!Settings.canDrawOverlays(this)){hide();stopSelf();return;}
        if(inside||getSystemService(KeyguardManager.class).isKeyguardLocked()||
            !getSystemService(android.os.PowerManager.class).isInteractive()){hide();return;}
        if(button.getParent()==null){
            try{position();windows.addView(button,layout);}
            catch(RuntimeException e){fail();}
        }
    }
    private void update(){
        if(button.getParent()!=null)try{windows.updateViewLayout(button,layout);}
        catch(RuntimeException e){fail();}
    }
    private void hide(){
        if(button!=null&&button.getParent()!=null)try{windows.removeViewImmediate(button);}
        catch(IllegalArgumentException ignored){}
    }
    private void fail(){
        Toast.makeText(this,"Не удалось показать Брэйни. Проверьте разрешение поверх окон.",Toast.LENGTH_LONG).show();
        hide();stopSelf();
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(layout!=null){position();update();}
    }
    @Override public void onDestroy(){
        if(active==this)active=null;
        if(observing)unregisterReceiver(lock);
        hide();stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
