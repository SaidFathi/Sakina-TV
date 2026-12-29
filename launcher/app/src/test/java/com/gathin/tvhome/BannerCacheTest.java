package com.gathin.tvhome;
import java.io.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
public class BannerCacheTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    @Test public void expiredAndOldestGoFirst()throws Exception{
        long now=System.currentTimeMillis();
        File other=folder.newFile("notes");
        File oldest=folder.newFile("expired.img");
        oldest.setLastModified(now-BannerCache.TTL-5000);
        for(int i=0;i<8;i++){
            File f=folder.newFile(i+".img");
            try(RandomAccessFile file=new RandomAccessFile(f,"rw")){file.setLength(1024*1024);}
            f.setLastModified(now-100000+i*1000);
        }
        BannerCache.prune(folder.getRoot(),now,100);
        assertFalse(oldest.exists());
        assertFalse(new File(folder.getRoot(),"0.img").exists());
        assertTrue(new File(folder.getRoot(),"1.img").exists());
        assertTrue(other.exists());
    }
}
