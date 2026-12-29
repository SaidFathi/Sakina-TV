package com.gathin.tvhome;
import static org.junit.Assert.*;
import org.junit.Test;
import java.time.Instant;

public class DiscoverySourcesTest {
    @Test public void rejectUncertainOrMalformedScores(){
        assertTrue(ArtworkPolicy.passes(new float[]{.1f,0,.89f,.001f,.009f}));
        assertFalse(ArtworkPolicy.passes(new float[]{0,0,.87f,.01f,.12f}));
        assertFalse(ArtworkPolicy.passes(new float[]{0,.01f,.99f,0,0}));
        assertFalse(ArtworkPolicy.passes(new float[]{Float.NaN,0,1,0,0}));
        assertFalse(ArtworkPolicy.passes(new float[5]));
    }
    @Test public void onlyProviderImages(){
        assertTrue(ArtworkPolicy.trusted("https://media0110.elcinema.com/uploads/example.jpg"));
        assertTrue(ArtworkPolicy.trusted("https://dnm.nflximg.net/art.jpg"));
        assertFalse(ArtworkPolicy.trusted("https://dnm.nflximg.net@other.com/image"));
        assertFalse(ArtworkPolicy.trusted("http://media0110.elcinema.com/uploads/a.jpg"));
        assertFalse(ArtworkPolicy.trusted("https://untrusted.elcinema.com/uploads/a.jpg"));
    }
    @Test public void lateNightDohaSchedule(){
        String page="<input class=\"only-date no-margin\" value=\"2026-12-26 21:00\"><input name=\"only_date\" value=\"2026-12-26\">"
            +"<input name=\"only_time\" value=\"22:00\"><div class=\"tv-line\"><a href=\"/tvguide/22/\">قناة</a>"
            +"<div data-work-id=\"1234567\" data-category=\"16\"><ul><a href=\"/work/1234567/\">برنامج تجريبي</a>"
            +"<li>11:30  مساءً - 12:30  صباحًا</li></ul></div>";
        long now=Instant.parse("2026-12-26T19:47:00Z").toEpochMilli();
        ElCinema.Listing item=ElCinema.tv(page,now).get(0);
        assertEquals("برنامج",item.type);
        assertEquals(3600000L,item.end-item.start);
        assertTrue(ElCinema.timeText(item.start,item.end,now).contains("00:30"));
        assertTrue(ElCinema.tv(page,item.end).isEmpty());
    }
    @Test public void cinemaUsesQatarScreenings(){
        String block="<div class=\"row\" id=\"w123\"><h3><a href=\"/work/123/\">فيلم</a></h3>";
        assertEquals("https://elcinema.com/work/123/theater/qa",ElCinema.cinemas(block).get(0).url);
        assertTrue(ElCinema.cinemas(block+"<li>+18</li>").isEmpty());
    }
}