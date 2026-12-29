package com.gathin.tvhome;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

final class BannerCache {
    static final long LIMIT=8L*1024*1024, TTL=48L*3600*1000;
    static boolean usable(File file,long now){
        long age=now-file.lastModified();
        return file.isFile() && file.getName().endsWith(".img") && file.length()>0 && file.length()<=1800000 && age>=0 && age<TTL;
    }
    // Called on the single artwork worker, only inside our own reviewed_v2 directory.
    static void prune(File dir,long now,long incoming){
        File[] files=dir.listFiles();
        if(files==null)return;
        long used=incoming;
        for(File f:files){
            if(!f.isFile()||!f.getName().endsWith(".img"))continue;
            if(!usable(f,now)&&f.delete())continue;
            used+=f.length();
        }
        if(used<=LIMIT)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        for(File f:files){
            if(used<=LIMIT)break;
            if(!f.isFile()||!f.getName().endsWith(".img"))continue;
            long size=f.length();
            if(f.delete())used-=size;
        }
    }
}
