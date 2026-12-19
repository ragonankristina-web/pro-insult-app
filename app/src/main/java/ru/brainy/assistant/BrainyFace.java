package ru.brainy.assistant;

import android.graphics.*;
import android.graphics.drawable.Drawable;

// Original, small-format illustrations. The index follows EmojiCatalog.FACES.
final class BrainyFace extends Drawable {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int face;
    private static final int PLUM=0xff552060,PINK=0xfffcabda,ROSE=0xffdb377d,BLUE=0xff358ced;
    BrainyFace(int face){this.face=face;}
    private void fill(int color){pen.setColor(color);pen.setStyle(Paint.Style.FILL);}
    private void stroke(int color,float width){
        pen.setStyle(Paint.Style.STROKE);pen.setColor(color);pen.setStrokeWidth(width);pen.setStrokeCap(Paint.Cap.ROUND);
    }
    private void heart(Canvas c,float x){
        Path h=new Path();h.moveTo(x,46);h.cubicTo(x-18,34,x-5,28,x,35);
        h.cubicTo(x+5,28,x+18,34,x,46);c.drawPath(h,pen);
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/80f,b.height()/80f);
        int color=face==11?0xffff817d:PINK;
        for(int pass=0;pass<2;pass++){
            fill(pass==0?PLUM:color);
            int pad=pass==0?3:0;
            c.drawRoundRect(7-pad,22-pad,73+pad,63+pad,19,19,pen);
            for(int i=0;i<4;i++)c.drawCircle(17+15*i,i==0||i==3?26:21,11+pad,pen);
        }
        stroke(0xffdf6dac,3);c.drawArc(26,12,41,28,-30,105,false,pen);
        c.drawArc(49,17,65,33,175,70,false,pen);
        fill(0xffffebf8);c.drawOval(14,19,22,23,pen);
        stroke(PLUM,3);c.drawLine(37,38,43,38,pen);
        for(int x:new int[]{23,57}){
            fill(face==7?PLUM:0xfffff9ff);c.drawCircle(x,38,14,pen);
            stroke(PLUM,3.8f);c.drawCircle(x,38,14,pen);
            if(face==3||face==4&&x==57){fill(ROSE);heart(c,x);}
            else if(face==7){stroke(Color.WHITE,2.4f);c.drawLine(x-7,37,x-1,31,pen);}
            else if(face==10||face==5||face==2&&x==57){
                stroke(PLUM,3.6f);c.drawArc(x-7,33,x+7,43,face==10?20:200,140,false,pen);
            }else{
                fill(PLUM);c.drawOval(x-4,32,x+4,44,pen);
                if(face==11){stroke(PLUM,3);int d=x<40?1:-1;c.drawLine(x-7,31-4*d,x+7,31+4*d,pen);}
            }
        }
        stroke(PLUM,3.4f);
        if(face==8||face==10)c.drawOval(36,51,44,60,pen);
        else if(face==1||face==5){
            fill(PLUM);c.drawArc(30,40,50,62,0,180,true,pen);
            fill(ROSE);c.drawOval(35,56,45,61,pen);
        }else if(face==4)c.drawArc(34,50,43,59,-90,180,false,pen);
        else c.drawArc(33,50,47,60,face>=9?200:20,140,false,pen);
        if(face==6){stroke(BLUE,4);c.drawOval(20,4,60,13,pen);}
        if(face==9||face==5){fill(BLUE);c.drawOval(13,48,21,62,pen);if(face==5)c.drawOval(59,48,67,62,pen);}
        if(face==10){fill(PLUM);pen.setTextSize(17);pen.setFakeBoldText(true);c.drawText("Z",61,18,pen);}
        c.restore();
    }
    @Override public int getIntrinsicWidth(){return 80;}
    @Override public int getIntrinsicHeight(){return 80;}
    @Override public void setAlpha(int alpha){pen.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){pen.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
