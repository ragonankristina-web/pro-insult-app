package ru.brainy.assistant;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;

final class StickerViews {
    interface Pick {void show(Stickers.Face face);}
    private static final android.util.LruCache<String,Bitmap> small=new android.util.LruCache<>(32);
    static int dp(Context c,int v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
    static Bitmap picture(Context context,Stickers.Face face,boolean full){
        Bitmap thumb=small.get(face.id);
        if(!full&&thumb!=null)return thumb;
        try(InputStream in=context.getAssets().open(face.asset())){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=full?1:4;
            Bitmap image=BitmapFactory.decodeStream(in,null,options);
            if(!full&&image!=null)small.put(face.id,image);
            return image;
        }catch(IOException e){return null;}
    }
    static void suggest(TextView button,Stickers.Face face,boolean compact,Pick pick,Runnable all){
        Context c=button.getContext();
        button.setCompoundDrawables(null,null,null,null);
        if(face==null){
            button.setText(compact?"Стикеры":"Все стикеры");
            button.setContentDescription("Выбрать стикер");
            button.setOnClickListener(v->all.run());return;
        }
        BitmapDrawable icon=new BitmapDrawable(c.getResources(),picture(c,face,false));
        int size=dp(c,compact?48:58);icon.setBounds(0,0,size,size);
        button.setCompoundDrawables(icon,null,null,null);
        button.setText(compact?"":face.label);
        button.setContentDescription("Предложен стикер «"+face.label+"». Посмотреть");
        button.setOnClickListener(v->pick.show(face));
    }
    static GridView gallery(Context context,int height,Pick pick){
        GridView grid=new GridView(context);grid.setNumColumns(3);
        grid.setVerticalScrollBarEnabled(true);grid.setScrollbarFadingEnabled(false);
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return Stickers.ALL.length;}
            public Stickers.Face getItem(int i){return Stickers.ALL[i];}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                ImageView image=recycled==null?new ImageView(context):(ImageView)recycled;
                image.setLayoutParams(new AbsListView.LayoutParams(-1,dp(context,height)));
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setImageBitmap(picture(context,getItem(i),false));
                image.setContentDescription(getItem(i).label);return image;
            }
        });
        grid.setOnItemClickListener((parent,v,i,id)->pick.show(Stickers.ALL[i]));
        return grid;
    }
    static ImageView preview(Context c,Stickers.Face face){
        ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(picture(c,face,true));image.setContentDescription(face.label);
        image.setAdjustViewBounds(true);image.setMaxHeight(dp(c,235));return image;
    }
    static Uri uri(Context context,Stickers.Face face)throws IOException{
        File file=new File(context.getCacheDir(),java.util.UUID.randomUUID()+".png");
        try(InputStream in=context.getAssets().open(face.asset());OutputStream out=new FileOutputStream(file)){
            byte[] buf=new byte[8192];
            int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
        return Outbox.uri(file);
    }
    static void share(Context context,Stickers.Face face){
        try{
            Uri item=uri(context,face);
            Intent send=new Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM,item).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newUri(context.getContentResolver(),face.label,item));
            Intent chooser=Intent.createChooser(send,"Поделиться стикером");
            if(!(context instanceof android.app.Activity))chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        }catch(IOException|RuntimeException e){
            Toast.makeText(context,"Не удалось открыть выбор приложения",Toast.LENGTH_LONG).show();
        }
    }
}
