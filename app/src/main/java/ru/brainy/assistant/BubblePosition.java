package ru.brainy.assistant;

final class BubblePosition {
    static int limit(int pixels,int range){return Math.max(0,Math.min(pixels,range));}
    static int restore(float fraction,int range){return limit(Math.round(fraction*range),range);}
    static float save(int pixels,int range){return range>0?(float)limit(pixels,range)/range:0;}
    static boolean drag(float x,float y,int slop){return x*x+y*y>slop*slop;}
}
