package com.gathin.tvhome;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DiscoveryOrderTest {
    @Test public void sameSeriesAcrossCharts(){
        assertEquals(DiscoveryOrder.key("مسلسل","Ghosts, Season 4"),DiscoveryOrder.key("مسلسل أجنبي","Ghosts: Season 5"));
        assertEquals(DiscoveryOrder.key("فيلم","احمد و احمد"), DiscoveryOrder.key("فيلم عربي","أحمد وأحمد"));
        assertNotEquals(DiscoveryOrder.key("فيلم","A"),DiscoveryOrder.key("مسلسل","A"));
    }
    @Test public void rotatesAcrossProvidersAndPreservesHistory(){
        List<String> titles=new ArrayList<>(),providers=new ArrayList<>(),history=new ArrayList<>();
        Set<String> wide=new HashSet<>();
        for(int i=0;i<55;i++){titles.add("t"+i);providers.add("p"+(i%4));if(i%3==0)wide.add("t"+i);}
        Random r=new Random(70);
        String last="";
        for(int n=0;n<140;n++){
            int index=DiscoveryOrder.pick(titles,providers,wide,history,last,r,n%2==0);
            String key=titles.get(index);
            assertFalse(history.subList(Math.max(0,history.size()-26),history.size()).contains(key));
            history.remove(key);history.add(key);last=providers.get(index);
        }
        assertEquals(55,history.size());
    }
    @Test public void newArrivalsWithoutArtCanSurface(){
        List<String> names=Arrays.asList("a","b","c","new");
        assertEquals(3,DiscoveryOrder.pick(names,names,new HashSet<>(names.subList(0,3)),
             names.subList(0,3),"a",new Random(9),true));
    }
    @Test public void tinyCatalogueStillWorks(){
        List<String> names=Collections.singletonList("a");
        assertEquals(0,DiscoveryOrder.pick(names,names,Collections.emptySet(),names,"a",new Random(1),true));
        assertEquals(-1,DiscoveryOrder.pick(Collections.emptyList(),names,Collections.emptySet(),names,"a",new Random(1),true));
    }
}