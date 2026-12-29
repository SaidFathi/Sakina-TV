package com.gathin.tvhome;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;

/** Reuse one decoded texture for the panorama and the four independent card backgrounds. */
final class SakinaArt extends Drawable {
    static final int INK = 0xff021e1b;
    private static Bitmap atlas;
    private final Rect source;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int index;
    private final float unit;
    private final boolean focus;
    SakinaArt(Context context, int index, boolean focus) {
        if (atlas == null) atlas = BitmapFactory.decodeResource(context.getResources(), R.drawable.sakina_art);
        this.index = index;
        this.focus = focus;
        unit = context.getResources().getDisplayMetrics().density;
        int w = atlas.getWidth(), h = atlas.getHeight();
        source = index < 0 ? new Rect(0, h*11/100, w, h*59/100)
                : new Rect(index*w/4+2,h*665/1000,(index+1)*w/4-2,h-2);
    }
    @Override public void draw(Canvas c) {
        Rect b=getBounds();
        float w=b.width(),h=b.height(), radius=8*unit;
        c.save();
        c.translate(b.left,b.top);
        RectF r=new RectF(0,0,w,h);
        if (index>=0) {
            Path shape=new Path();
            shape.addRoundRect(r,radius,radius,Path.Direction.CW);
            c.clipPath(shape);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        if (index==1 || index==3) {
            c.drawColor(INK);
            c.drawBitmap(atlas,source,new RectF(0,0,h*1.4f,h),paint);
        } else c.drawBitmap(atlas,source,r,paint);
        if (index<0) {
            paint.setShader(new LinearGradient(w*.28f,0,w*.94f,0,new int[]{0x00071b19,0xa3021a17,0xfb001612},new float[]{0,.57f,1},Shader.TileMode.CLAMP));
            c.drawRect(r,paint);
            paint.setShader(new LinearGradient(0,h*.73f,0,h,0x00021e1b,INK,Shader.TileMode.CLAMP));
            c.drawRect(r,paint);
        } else {
            if(index==1||index==3) {
                paint.setShader(new LinearGradient(w*.11f,0,w*.58f,0,0x00021e1b,INK,Shader.TileMode.CLAMP));
                c.drawRect(r,paint);
            } else c.drawColor(index==2 ? 0x77001616 : 0x5500142d);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((focus?5:1)*unit);
            paint.setColor(focus?0xffffda8d:0xa8ecd5a6);
            c.drawRoundRect(r,radius,radius,paint);
        }
        c.restore();
    }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
