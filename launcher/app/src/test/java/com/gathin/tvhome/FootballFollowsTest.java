package com.gathin.tvhome;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class FootballFollowsTest {
    @Test public void allKeysUnique(){
        Set<String> ids=new HashSet<>();
        for(String[][] group:FootballFollows.GROUPS)for(String[] row:group)assertTrue(ids.add(row[0]));
    }
    @Test public void followsByLeagueTeamAndProvider(){
        FootballFollows f=new FootballFollows(new HashSet<>(Arrays.asList("eng","ahly","45843")),"A-League Men","الريان، Braga",Collections.singletonMap("45843","Inter Miami CF"));
        assertEquals("الأهلي",f.reason("","","Al Ahly SC","Test","",""));
        assertEquals("الدوري الإنجليزي",f.reason("الدوري الإنجليزي","","A","B","",""));
        assertEquals("فريق ليونيل ميسي",f.reason("","","Test","Inter Miami CF","",""));
        assertFalse(f.reason("","A-League Men","A","B","","").isEmpty());
        assertFalse(f.reason("","","Test","Braga","","").isEmpty());
        assertFalse(f.reason("","","Test","Al Rayyan","","الريّان").isEmpty());
        assertEquals("",f.reason("","","Test","Braga B","",""));
    }
    @Test public void deselectionClearsPlayerFollow(){
        FootballFollows f=new FootballFollows(Collections.emptySet(),"","",Collections.singletonMap("45843","Inter Miami CF"));
        assertEquals("",f.reason("","","Test","Inter Miami CF","",""));
    }
    @Test public void radioHasMatchingFallbackAndDistinctLabels(){
        Set<String> labels=new HashSet<>();
        assertEquals(27,QuranRadio.size());
        for(int i=0;i<QuranRadio.size();i++){
            assertTrue(labels.add(QuranRadio.name(i)));
            assertTrue(QuranRadio.url(i,0).startsWith("https://backup.qurango.net/radio/"));
            assertTrue(QuranRadio.url(i,1).endsWith("/001.mp3"));
            assertTrue(QuranRadio.url(i,114).endsWith("/114.mp3"));
        }
    }
}
