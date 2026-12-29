package com.gathin.tvhome;

import java.util.List;

/** The first five menu rows filter the banner. Reminders open their own screen. */
final class GuideSections {
    private GuideSections() {}
    static final int ALL=6, CINEMA=7, FILMS=8, SERIES=9, PROGRAMS=10;
    static final String[] LABELS={"الكل","أفلام في سينمات قطر","أفلام التلفزيون","مسلسلات التلفزيون","برامج التلفزيون","تذكيراتي"};

    static int section(boolean cinema,long start,String type){
        if(cinema)return CINEMA;
        if(start<=0)return -1;
        switch(type){
            case "فيلم":return FILMS;
            case "مسلسل":return SERIES;
            case "برنامج":return PROGRAMS;
            default:return -1;
        }
    }
    static boolean matches(int filter,int section){
        return section>=CINEMA && section<=PROGRAMS && (filter==ALL || filter==section);
    }
    static int next(int previous,List<Integer> available){
        // Start with TV films, keeping the existing channel priorities within that section.
        int candidate=previous<CINEMA || previous>PROGRAMS ? CINEMA : previous;
        for(int i=CINEMA;i<=PROGRAMS;i++){
            candidate=candidate==PROGRAMS?CINEMA:candidate+1;
            if(available.contains(candidate))return candidate;
        }
        return -1;
    }
}
