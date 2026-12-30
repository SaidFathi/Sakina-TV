package com.gathin.tvhome;
import org.junit.Test;
import static org.junit.Assert.*;
public class CinaNamesTest {
    @Test public void originValidation(){
        assertNull(CinaNames.origin("http://example.org"));
        assertNull(CinaNames.origin("https://user@example.org/"));
        assertNull(CinaNames.origin("https://example.org/path"));
        assertEquals("https://example.org:8443/",CinaNames.origin("https://example.org:8443"));
        assertEquals(CinaNames.BASE+"videos.html?tv=1#abc",CinaNames.page("videos.html#abc"));
    }
    @Test public void pages(){
        String b=CinaNames.BASE;
        assertEquals(b+"?tv=1",CinaNames.page(b));
        assertEquals(b+"videos.html?tv=1",CinaNames.page("videos.html"));
        assertNull(CinaNames.page(b+"manage/tv-shelf"));
        assertNull(CinaNames.page(b+"manage/"));
        assertEquals(b+"?tv=1",CinaNames.page(b.substring(0,b.length()-1)));
        assertEquals(b+"iptv.html?tv=1#ch=mbc",CinaNames.page("/iptv#ch=mbc"));
        assertEquals(b+"?tv=1&q=%D9%81%26x",CinaNames.page("?tv=0&q=%D9%81%26x"));
        assertEquals(b+"?tv=1&watch=aa",CinaNames.page("?tv=1&watch=aa"));
    }
    @Test public void externalNavigation(){
        for(String url:new String[]{"//example.com","https://example.com","intent://app","javascript:alert(1)",
            CinaNames.BASE+"data/library.json",CinaNames.BASE.replace("https:","http:"),
            CinaNames.BASE.replace(".invalid/",".invalid:8443/"),CinaNames.BASE.replace("https://","https://other@")})
            assertNull(url,CinaNames.page(url));
    }
    @Test public void stations(){assertEquals("mbc-masr",CinaNames.station("إم بي سي مصر"));assertEquals("",CinaNames.station("MBC2"));assertEquals("",CinaNames.station("beIN Sports"));}
    @Test public void dedicatedPort(){
        assertTrue(CinaNames.usable("https://media2.streambrothers.com:1936/8122/8122/playlist.m3u8"));
        assertFalse(CinaNames.usable("https://example.com:1936/live.m3u8"));
    }
    @Test public void streams(){assertTrue(CinaNames.usable("https://example.org/live.m3u8?a=1"));assertFalse(CinaNames.usable("http://test.com/x.m3u8"));assertFalse(CinaNames.usable("https://user@test.com/v.m3u8"));assertFalse(CinaNames.usable("https://localhost/video.m3u8"));}
    @Test public void movie(){assertTrue(CinaNames.same("الأرض","فيلم الارض","فيلم","full_film"));assertFalse(CinaNames.same("الارض","الارض","فيلم","full_episode"));assertFalse(CinaNames.same("الارض","الارض 2","فيلم","full_film"));}
    @org.junit.Test public void hollywoodRouting(){
        org.junit.Assert.assertEquals(CinaNames.BASE+"hollywood.html?tv=1",CinaNames.page("hollywood.html"));
        String film="https://tv.apple.com/qa/movie/movie-name/umc.cmc.123456789";
        org.junit.Assert.assertTrue(CinaNames.appleMovie(film));
        org.junit.Assert.assertFalse(CinaNames.appleMovie(film+"?redirect=x"));
        org.junit.Assert.assertFalse(CinaNames.appleMovie(film.replace(".com/",".com.fake/")));
        org.junit.Assert.assertNull(CinaNames.page(film));
    }
}
