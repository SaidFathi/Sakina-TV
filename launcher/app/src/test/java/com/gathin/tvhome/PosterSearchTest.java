package com.gathin.tvhome;
import static org.junit.Assert.*;
import org.junit.Test;
import java.time.Instant;

public class PosterSearchTest {
    @Test public void exactWorkOnly(){
        assertTrue(PosterSearch.same("Spider-Man: Homecoming","2017","Spider Man Homecoming","2017"));
        assertFalse(PosterSearch.same("The Hangover","2009","The Hangover Part II","2009"));
        assertFalse(PosterSearch.same("Arthur","2011","Arthur","1981"));
        assertFalse(PosterSearch.same("Arthur","","Arthur",""));
        assertTrue(PosterSearch.same("Shark Tank S2","2009","Shark Tank","2009"));
    }
    @Test public void wideMatch(){
        String url="https://images.plex.tv/photo?size=large-1280&url=https%3A%2F%2Fmetadata-static.plex.tv%2F1%2Fposter.jpg";
        String page="<title>Where to Watch Hotel Transylvania (2012) - Plex</title><meta property=\"og:title\" content=\"Hotel Transylvania\"><meta property=\"og:image\" content=\""+url.replace("&","&amp;")+"\">";
        assertEquals(url,PosterSearch.plexImage(page,"Hotel Transylvania","2012"));
        assertEquals("",PosterSearch.plexImage(page,"Hotel Transylvania","2013"));
        assertTrue(ArtworkPolicy.trusted(url));
        assertFalse(ArtworkPolicy.trusted(url.replace("metadata-static.plex.tv","other.example")));
        assertEquals("https://watch.plex.tv/movie/hotel-transylvania-2012",PosterSearch.plexPath("Hotel Transylvania","2012",true));
        assertEquals("https://watch.plex.tv/show/shark-tank",PosterSearch.plexPath("Shark Tank","2009",false));
    }
    @Test public void logoIsOnlyANumberedChannelIcon(){
        assertTrue(PosterSearch.logo(PosterSearch.logoUrl("1128")));
        assertFalse(ArtworkPolicy.trusted(PosterSearch.logoUrl("1128")));
        assertFalse(PosterSearch.logo("https://media0110.elcinema.com/uploads/1128_1.png"));
        assertFalse(PosterSearch.logo("https://media0110.elcinema.com/tvguide/1128_1.png?url=foo"));
        assertFalse(PosterSearch.logo("https://example.org/tvguide/1128_1.png"));
    }
    @Test public void guideRetainsNetworkLogo(){
        String page="<input class=\"only-date no-margin\" value=\"2026-12-26 21:00\"><input name=\"only_date\" value=\"2026-12-26\">"
            +"<input name=\"only_time\" value=\"22:00\"><div class=\"tv-line\"><a title=\"إم بي سي 2\" href=\"/tvguide/1128/\"><img data-src=\"https://media0110.elcinema.com/tvguide/1128_2.png\"/></a>"
            +"<div data-work-id=\"1234567\" data-category=\"1\"><ul><a href=\"/work/1234567/\">Film</a>"
            +"<li>11:30  مساءً - 12:30  صباحًا</li></ul></div>";
        ElCinema.Listing item=ElCinema.tv(page,Instant.parse("2026-12-26T19:47:00Z").toEpochMilli()).get(0);
        assertEquals("MBC2",item.category);
        assertEquals("https://media0110.elcinema.com/tvguide/1128_2.png",item.logo);
    }
    @Test public void translatedTitle(){
        assertEquals("Sabah Al Sharqiya",PosterSearch.alternateTitle("<h1><span dir=\"rtl\">صباح الشرقية</span><span class=\"right\" dir=\"ltr\">Sabah Al Sharqiya</span></h1>"));
    }
}