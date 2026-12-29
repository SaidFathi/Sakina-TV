package com.gathin.tvhome;

import java.nio.ByteBuffer;
import java.util.regex.*;

/** Compact local lookup. Missing votes are never treated as the lowest severity. */
final class FamilyGuide {
    private FamilyGuide(){}
    static int rating(ByteBuffer data,String id){
        if(data==null||id==null||!id.matches("tt[0-9]{7,8}"))return -1;
        int value=Integer.parseInt(id.substring(2));
        int lo=0,hi=data.limit()/4-1;
        while(lo<=hi){
            int mid=(lo+hi)>>>1, record=data.getInt(mid*4);
            if((record>>>3)==value)return record&7;
            if((record>>>3)<value)lo=mid+1;else hi=mid-1;
        }
        return -1;
    }
    static String label(int code){
        if(code<0||code>7)return "غير متاح";
        return new String[]{"لا يوجد","خفيف","متوسط","شديد"}[code&3];
    }
    static String edition(int code){
        return code<0?"":code>=4?"نوفمبر ٢٠٢٦":"مارس ٢٠٢٣";
    }
    static String imdb(String html){
        Matcher link=Pattern.compile("href=[\"']https://(?:www\\.)?imdb\\.com/title/(tt[0-9]{7,8})(?:[/?\"'#])").matcher(html);
        return link.find()?link.group(1):"";
    }
    static String plot(String html){
        Matcher m=Pattern.compile("ملخص القصة\\s*:?\\s*</strong>\\s*<p[^>]*>(.{1,2500}?)</p>",Pattern.DOTALL).matcher(html);
        if(!m.find())return "";
        return brief(m.group(1).replaceAll("(?is)<a[^>]*read-more[^>]*>.*?</a>"," ").replaceAll("<[^>]*>"," ").replace("&nbsp;"," ").replace("&amp;","&")
                .replace("&quot;","\"").replace("&#39;","'"),260);
    }
    static String brief(String s,int length){
        if(s==null)return "";
        s=s.replaceAll("\\s+"," ").trim();
        if(s.equals("null"))return "";
        if(s.length()<=length)return s;
        int at=s.lastIndexOf(' ',length-1);
        if(at<length/2)at=length-1;
        if(Character.isHighSurrogate(s.charAt(at-1)))at--;
        String part=s.substring(0,at).trim();
        return part.endsWith(".")||part.endsWith("…")?part:part+"…";
    }
}
