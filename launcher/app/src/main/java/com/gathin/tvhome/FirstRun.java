package com.gathin.tvhome;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;

/** Seed only missing files on a fresh installation. Never overwrite a custom theme. */
final class FirstRun {
    private FirstRun(){}
    static void apply(Context context){
        File root=context.getExternalFilesDir(null);
        if(root==null||new File(root,"config.json").exists())return;
        try{
            for(String group:new String[]{"screensaver","wallpapers"}){
                File dest=new File(root,group);
                if(!dest.isDirectory()&&!dest.mkdirs())return;
                for(String name:context.getAssets().list("theme/"+group))
                    copy(context,root,group+"/"+name);
            }
            copy(context,root,"config.json");
        }catch(IOException e){android.util.Log.w("Sakina","Theme files unavailable");}
    }
    private static void copy(Context ctx,File root,String path)throws IOException{
        File dest=new File(root,path);
        if(dest.exists())return;
        File tmp=File.createTempFile("theme",".tmp",dest.getParentFile());
        try(InputStream stream=ctx.getAssets().open("theme/"+path)){
            Files.copy(stream,tmp.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if(!dest.exists())Files.move(tmp.toPath(),dest.toPath());
        }finally{tmp.delete();}
    }
}
