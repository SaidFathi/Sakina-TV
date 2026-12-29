package com.gathin.tvhome;
final class ReminderTime {
    static final long LEAD=5*60_000L;
    static long due(long start){return start-LEAD;}
    static boolean available(long start,long now){return start>0&&due(start)>now;}
}