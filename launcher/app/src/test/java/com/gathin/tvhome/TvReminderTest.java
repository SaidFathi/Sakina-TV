package com.gathin.tvhome;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.time.Instant;

public class TvReminderTest {
    @Test public void exactFiveMinutes(){
        long start=Instant.parse("2027-01-01T00:01:00Z").toEpochMilli();
        assertEquals(Instant.parse("2026-12-31T23:56:00Z").toEpochMilli(),ReminderTime.due(start));
        assertTrue(ReminderTime.available(start,start-300001));
        assertFalse(ReminderTime.available(start,start-300000));
        assertFalse(ReminderTime.available(0,start));
        assertFalse(ReminderTime.available(start,start+1));
    }
    @Test public void channelIds(){
        assertEquals("MIX",ElCinema.channelName("1355","ميكس"));
        assertEquals("MBC2",ElCinema.channelName("1128","إم بي سي 2"));
        assertEquals(0,ElCinema.priority("ميكس بالعربي"));
        assertEquals(0,ElCinema.priority("ميكس وان"));
        for(String top:Arrays.asList("MIX Hollywood","ميكس","MBC2","إم بي سي 2"))assertEquals(2,ElCinema.priority(top));
        for(String other:Arrays.asList("إم بي سي ماكس","بي إن موفيز أكشن","أو إس إن موفيز هوليوود","ستار موفيز"))assertEquals(1,ElCinema.priority(other));
    }
    @Test public void firstChoiceAndHistory(){
        List<String> keys=Arrays.asList("a","b","c","d");
        List<String> providers=Arrays.asList("x","foreignTV","topTV","topTV");
        assertEquals(2,DiscoveryOrder.pick(keys,providers,Collections.singleton("a"),Collections.emptyList(),"",new Random(4),true));
        assertEquals(3,DiscoveryOrder.pick(keys,providers,Collections.emptySet(),Collections.singletonList("c"),"",new Random(4),false));
        assertEquals(1,DiscoveryOrder.pick(keys,providers,Collections.emptySet(),Arrays.asList("c","d"),"",new Random(4),false));
    }
    @Test public void dayRollover(){
        long now=Instant.parse("2026-12-31T21:40:00Z").toEpochMilli();
        String data="<div class=\" dates\"> الجمعة 1 يناير </div><div class=\"boxed-category-1 padded-half\">"
            +"<li>12:30 صباحًا</li><li>[120 دقيقة]</li><a href=\"/work/1112223/\">Film</a> فيلم (2025)</div>";
        ElCinema.Listing movie=ElCinema.channel(data,"1355",now).get(0);
        assertEquals("MIX",movie.category);
        assertEquals("01:30",ElCinema.clock.format(Instant.ofEpochMilli(movie.start)));
        assertTrue(ElCinema.channel(data,"1355",movie.end).isEmpty());
        assertTrue(ElCinema.channel("<div class=\"row tvgrid\"></div>","1355",now).isEmpty());
    }
}