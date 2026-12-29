package com.gathin.tvhome;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import org.tensorflow.lite.Interpreter;

/** Called only on the serial artwork worker. Nothing reaches an ImageView before all passes succeed. */
final class ArtworkReview {
    private static final int SIZE=224;
    private static Interpreter engine;
    private static final ByteBuffer input=ByteBuffer.allocateDirect(SIZE*SIZE*12).order(ByteOrder.nativeOrder());
    private static final int[] samples=new int[SIZE*SIZE];
    private static final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private static Bitmap sample;
    private static void init(Context app)throws Exception{
        if(engine!=null)return;
        try(AssetFileDescriptor asset=app.getAssets().openFd("modesty.tflite");
            FileInputStream in=new FileInputStream(asset.getFileDescriptor())){
            MappedByteBuffer model=in.getChannel().map(FileChannel.MapMode.READ_ONLY,asset.getStartOffset(),asset.getLength());
            Interpreter t=new Interpreter(model,new Interpreter.Options().setNumThreads(1));
            if(!Arrays.equals(t.getInputTensor(0).shape(),new int[]{1,SIZE,SIZE,3}) ||
               !Arrays.equals(t.getOutputTensor(0).shape(),new int[]{1,5})){
                t.close();throw new IOException("Incompatible safety model");
            }
            sample=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
            engine=t;
        }
    }
    static void release(){
        if(engine!=null){engine.close();engine=null;}
        if(sample!=null){sample.recycle();sample=null;}
    }
    static boolean approve(Context app,Bitmap b)throws Exception{
        long start=SystemClock.elapsedRealtime();
        init(app);
        int w=b.getWidth(),h=b.getHeight();
        // Test the whole poster and overlapping crops, including the edges of ensemble photos.
        boolean allowed=region(b,new Rect(0,0,w,h));
        if(h>w*1.20f){
            for(int y:new int[]{0,(h-w)/2,h-w}){
                if(!allowed)break;
                allowed=region(b,new Rect(0,y,w,y+w));
            }
        }
        if(w>h*1.25f){
            for(int x:new int[]{0,(w-h)/2,w-h}){
                if(!allowed)break;
                allowed=region(b,new Rect(x,0,x+h,h));
            }
        }
        Log.i("SakinaArtCheck",(allowed?"Accepted":"Fallback")+" ms="+(SystemClock.elapsedRealtime()-start));
        return allowed;
    }
    private static boolean region(Bitmap b,Rect src){
        Canvas canvas=new Canvas(sample);
        canvas.drawColor(Color.BLACK);
        canvas.drawBitmap(b,src,new Rect(0,0,SIZE,SIZE),paint);
        sample.getPixels(samples,0,SIZE,0,0,SIZE,SIZE);
        input.clear();
        for(int pixel:samples){
            input.putFloat(((pixel>>>16)&255)/255f);
            input.putFloat(((pixel>>>8)&255)/255f);
            input.putFloat((pixel&255)/255f);
        }
        input.rewind();
        float[][] prob=new float[1][5];
        engine.run(input,prob);
        return ArtworkPolicy.passes(prob[0]);
    }
}