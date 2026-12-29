package com.gathin.tvhome;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PosterSearch {
    private PosterSearch(){}
    static String normalize(String title){
        return Normalizer.normalize(title,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
                .replace("&"," and ").replaceAll("\\p{M}+","").replaceAll("['’]","")
                .replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    static String query(String title){
        return title.replaceFirst("(?i)\\s+(?:S|Season\\s+|الموسم\\s+)\\d+$","").trim();
    }
    static boolean same(String requested,String year,String found,String foundYear){
        String key=normalize(query(requested));
        return !key.isEmpty() && key.equals(normalize(query(found))) && year.matches("(?:19|20)\\d\\d") && year.equals(foundYear);
    }
    static String plexPath(String title,String year,boolean movie){
        String slug=normalize(query(title)).replace(" ","-");
        if(!slug.matches("[a-z0-9-]{1,100}")||!year.matches("(?:19|20)\\d\\d"))return "";
        return "https://watch.plex.tv/"+(movie?"movie/"+slug+"-"+year:"show/"+slug);
    }
    static String plexImage(String page,String title,String year){
        String heading=part(page,"<title>([^<]+)</title>");
        String alternate=part(page,"property=\"og:title\" content=\"([^\"]+)\"");
        if(!heading.contains("("+year+")")||!same(title,year,alternate,year))return "";
        return part(page,"property=\"og:image\" content=\"([^\"]+)\"");
    }
    static String alternateTitle(String html){
        String heading=part(html,"<h1[^>]*>(.*?)</h1>");
        return part(heading,"<span[^>]*dir=\"ltr\"[^>]*>([^<]+)</span>").trim();
    }
    private static String part(String text,String pattern){
        Matcher m=Pattern.compile(pattern,Pattern.DOTALL).matcher(text);
        return m.find()?m.group(1).replace("&amp;","&").replace("&#39;","'").replace("&#x27;","'").replace("&quot;","\""):"";
    }
    static boolean logo(String url){
        return url!=null&&url.matches("https://media[0-9]+\\.elcinema\\.com/tvguide/\\d{2,8}_[12]\\.png");
    }
    static String logoUrl(String channelId){
        return channelId.matches("\\d{2,8}")?"https://media0110.elcinema.com/tvguide/"+channelId+"_1.png":"";
    }
}