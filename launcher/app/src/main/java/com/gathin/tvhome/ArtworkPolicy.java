package com.gathin.tvhome;

import java.net.URI;
import java.util.Locale;

final class ArtworkPolicy {
    private ArtworkPolicy(){}
    // GantMan class order: drawings, hentai, neutral, porn, sexy.
    static boolean passes(float[] p){
        if(p==null||p.length!=5)return false;
        double sum=0;
        for(float v:p){
            if(!Float.isFinite(v)||v<0||v>1)return false;
            sum+=v;
        }
        return Math.abs(sum-1)<0.002 && p[0]+p[2]>=.955f && p[1]+p[3]<=.008f && p[4]<=.04f;
    }
    static boolean trusted(String url){
        if(url==null||url.length()>2400)return false;
        try{
            URI uri=URI.create(url);
            if(!"https".equals(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getHost()==null)return false;
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            return (host.matches("media[0-9]+\\.elcinema\\.com")&&uri.getPath().startsWith("/uploads/"))
                    ||(host.equals("images.plex.tv") && uri.getPath().equals("/photo") && uri.getQuery()!=null
                        && uri.getQuery().matches("size=large-[0-9]+&url=https://metadata-static\\.plex\\.tv/[^&]+"))
                    ||(host.equals("m.media-amazon.com")&&uri.getPath().startsWith("/images/M/"))
                    ||(host.equals("i.ytimg.com")&&uri.getPath().matches("/vi/[a-zA-Z0-9_-]{11}/mqdefault[.]jpg"))
                    ||host.equals("dnm.nflximg.net")||host.equals("d3mfc5qyv0pefp.cloudfront.net")
                    ||(host.equals("shahid.mbc.net")&&uri.getPath().startsWith("/mediaObject/"))
                    ||(host.matches("is[0-9]+-ssl\\.mzstatic\\.com")&&uri.getPath().startsWith("/image/"));
        }catch(IllegalArgumentException e){return false;}
    }
}