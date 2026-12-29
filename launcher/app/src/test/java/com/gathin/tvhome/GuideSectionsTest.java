package com.gathin.tvhome;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.gathin.tvhome.GuideSections.*;

public class GuideSectionsTest {
    @Test public void menuMapsToFiltersAndReminders(){
        assertEquals("الكل",LABELS[0]);
        assertEquals("تذكيراتي",LABELS[LABELS.length-1]);
        assertEquals(PROGRAMS,ALL+LABELS.length-2);
        int[] groups={section(true,0,"فيلم"),section(false,1,"فيلم"),
                      section(false,1,"مسلسل"),section(false,1,"برنامج")};
        for(int n=0;n<groups.length;n++){
            assertTrue(matches(ALL,groups[n]));
            for(int i=0;i<groups.length;i++)assertEquals(i==n,matches(ALL+1+i,groups[n]));
        }
        assertFalse(matches(ALL,section(false,0,"فيلم")));
        assertFalse(matches(ALL,section(false,0,"مسلسل")));
    }
    @Test public void manyMoviesDoNotHideOtherCategories(){
        int previous=-1;
        for(int expected:new int[]{FILMS,SERIES,PROGRAMS,CINEMA,FILMS}){
            previous=next(previous,Arrays.asList(CINEMA,SERIES,PROGRAMS,FILMS,FILMS,FILMS,FILMS));
            assertEquals(expected,previous);
        }
    }
    @Test public void unavailableCategoriesAreSkipped(){
        assertEquals(CINEMA,next(FILMS,Arrays.asList(FILMS,CINEMA)));
        assertEquals(SERIES,next(SERIES,Collections.singletonList(SERIES)));
        assertEquals(-1,next(-1,Collections.emptyList()));
    }
}
