package com.gathin.tvhome;

import java.util.Locale;
import java.net.URI;

final class CinaNames {
    static volatile String BASE="https://cinamana.invalid/";
    static String origin(String raw){
        try{
            URI u=URI.create(raw);
            if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
               u.getQuery()!=null||u.getFragment()!=null||u.getPort()>65535||u.getPort()==0||
               !(u.getRawPath().isEmpty()||"/".equals(u.getRawPath())))return null;
            return "https://"+u.getRawAuthority()+"/";
        }catch(RuntimeException ex){return null;}
    }
    /** Restrict top-level navigation to our TV pages. Preserve encoded searches and channel fragments. */
    static String page(String input) {
        if (input==null || input.indexOf('\\')>=0 || input.startsWith("//")) return null;
        try {
            URI u=URI.create(input);
            if(!u.isAbsolute()) u=URI.create(BASE+(input.startsWith("/")?input.substring(1):input));
            if(!"https".equalsIgnoreCase(u.getScheme()) ||
                !URI.create(BASE).getRawAuthority().equalsIgnoreCase(u.getRawAuthority()))return null;
            String path=u.getRawPath();
            if(path.equals("/iptv")||path.equals("/iptv/"))path="/iptv.html";
            if(!(path.isEmpty()||path.equals("/")||path.equals("/iptv.html")||path.equals("/index.html")||path.equals("/videos.html")||path.equals("/hollywood.html")))return null;
            StringBuilder out=new StringBuilder(BASE);
            if(!path.isEmpty())out.append(path.substring(1));
            out.append("?tv=1");
            if(u.getRawQuery()!=null)for(String pair:u.getRawQuery().split("&")){
                if(!pair.isEmpty()&&!pair.equals("tv")&&!pair.startsWith("tv="))out.append('&').append(pair);
            }
            if(u.getRawFragment()!=null)out.append('#').append(u.getRawFragment());
            return out.toString();
        }catch(IllegalArgumentException e){return null;}
    }
    static boolean appleMovie(String url){
        return url!=null && url.matches("https://tv[.]apple[.]com/qa/movie/[a-zA-Z0-9%_-]{1,250}/umc[.]cmc[.][a-z0-9]{8,50}");
    }
    static String clean(String label) {
        return FootballFollows.normalize(label).replaceFirst("^(فيلم|مسلسل|مسرحيه) ","");
    }
    static boolean usable(String url) {
        try {
            URI u=URI.create(url);
            return "https".equals(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null
                    && (u.getPort()==-1 || u.getPort()==443 || (u.getPort()==1936 && "media2.streambrothers.com".equals(u.getHost())))
                    && u.getHost().contains(".") && !u.getHost().matches("[0-9.]+")
                    && u.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8");
        } catch(Exception e){return false;}
    }
    static boolean same(String title,String candidate,String type,String kind) {
        String key=clean(title);
        if(key.length()<3 || !key.equals(clean(candidate)))return false;
        if(type.contains("فيلم"))return "full_film".equals(kind);
        return type.contains("مسلسل") && "full_series".equals(kind);
    }
    static String station(String source) {
        switch(clean(source)){
            case "mbc1":case "ام بي سي":return "mbc1";
            case "mbc4":case "ام بي سي 4":return "mbc4";
            case "mbc5":case "ام بي سي 5":return "mbc5";
            case "ام بي سي مصر":case "mbc masr":return "mbc-masr";
            case "ام بي سي مصر 2":case "mbc masr 2":return "mbc-masr-2";
            case "ام بي سي دراما":case "mbc drama":return "mbc-drama";
            case "عمان الرياضيه":case "oman sports":return "oman-sports";
            case "العراقيه الرياضيه":case "iraqia sport":return "iraqia-sport";
            case "البحرين الرياضيه 1":case "bahrain sports 1":return "bahrain-sports-1";
            case "البحرين الرياضيه 2":case "bahrain sports 2":return "bahrain-sports-2";
            case "الاردن الرياضيه":case "jordan sport":return "jordan-sport";
            default:return "";
        }
    }
}
