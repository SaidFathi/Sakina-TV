package com.gathin.tvhome;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A full-bleed landscape, a complete poster with a colour-matched backdrop, or the network identity. */
final class FeaturedLandscape extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF();
    private EntertainmentFeed.Art art;
    private Shader side,base,glow;
    FeaturedLandscape(Context context){super(context);}
    void show(EntertainmentFeed.Art value){show(value,true);}
    void show(EntertainmentFeed.Art value,boolean fade){
        animate().cancel();
        art=value;
        glow=null;
        setAlpha(1f);
        if(value!=null && fade){
            setAlpha(0f);
            animate().alpha(1f).setDuration(320).start();
        }
        invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<1||h<1)return;
        glow=null;
        side=new LinearGradient(w*.31f,0,w*.56f,0,new int[]{0x00021e1b,0x24021e1b,0xa9021e1b,SakinaArt.INK},
                new float[]{0,.4f,.77f,1},Shader.TileMode.CLAMP);
        base=new LinearGradient(0,h*.72f,0,h,0x00021e1b,SakinaArt.INK,Shader.TileMode.CLAMP);
    }
    private void backdrop(Canvas c,Bitmap image,int w,int h){
        if(glow==null){
            int color=0xff236455;
            if(image!=null){
                int r=0,g=0,b=0;
                for(int i=1;i<=6;i++)for(int j=1;j<=6;j++){
                    int p=image.getPixel(image.getWidth()*i/7,image.getHeight()*j/7);
                    r+=Color.red(p);g+=Color.green(p);b+=Color.blue(p);
                }
                color=Color.rgb(25+r/48,44+g/48,47+b/48);
            }
            glow=new RadialGradient(w*.26f,h*.36f,w*.32f,color,SakinaArt.INK,Shader.TileMode.CLAMP);
        }
        paint.setShader(glow);c.drawRect(0,0,w,h,paint);paint.setShader(null);
    }
    private void channel(Canvas c,Bitmap icon,int w,int h){
        float cx=w*.253f,cy=h*.41f;
        if(icon!=null){
            float scale=Math.min(h*.49f/icon.getHeight(),w*.27f/icon.getWidth());
            float hw=icon.getWidth()*scale*.5f,hh=icon.getHeight()*scale*.5f;
            frame.set(cx-hw,cy-hh,cx+hw,cy+hh);
            paint.setColor(Color.WHITE);
            c.drawBitmap(icon,null,frame,paint);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setColor(0xfff2dfb5);
        paint.setTextSize(icon==null?h*.15f:h*.085f);
        float measured=paint.measureText(art.channel);
        if(measured>w*.39f)paint.setTextSize(paint.getTextSize()*w*.39f/measured);
        c.drawText(art.channel,cx,icon==null?h*.54f:h*.81f,paint);
    }
    @Override protected void onDraw(Canvas c){
        if(art==null)return;
        int w=getWidth(),h=getHeight();
        if(w==0||h==0)return;
        Bitmap image=art.bitmap;
        paint.setShader(null);paint.setColor(Color.WHITE);
        if(art.logo){backdrop(c,null,w,h);channel(c,image,w,h);return;}
        if(image==null)return;
        if(image.getWidth()<image.getHeight()*1.20f){
            backdrop(c,image,w,h);
            float width=h*(float)image.getWidth()/image.getHeight(),left=w*.25f-width*.5f;
            frame.set(left,0,left+width,h);
            paint.setColor(Color.WHITE);
            c.drawBitmap(image,null,frame,paint);
            return;
        }
        float width=Math.max(w*.561f,h*(float)image.getWidth()/image.getHeight()),height=width*image.getHeight()/image.getWidth();
        float top=Math.min(0,(h-height)*.35f);
        frame.set(0,top,width,top+height);
        c.drawColor(SakinaArt.INK);
        c.drawBitmap(image,null,frame,paint);
        paint.setShader(side);c.drawRect(0,0,w,h,paint);
        paint.setShader(base);c.drawRect(0,0,w,h,paint);
    }
}