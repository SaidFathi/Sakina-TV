package com.gathin.tvhome;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

final class ElCinema {
    static final String HOST="https://elcinema.com";
    static final ZoneId DOHA=ZoneId.of("Asia/Qatar");
    static final DateTimeFormatter clock=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT).withZone(DOHA);
    static final class Listing {
        final String title,type,year,category,summary,url,photo,logo;
        final long start,end;
        Listing(String title,String type,String year,String category,String summary,String path,String photo,long start,long end){
            this(title,type,year,category,summary,path,photo,start,end,"");
        }
        Listing(String title,String type,String year,String category,String summary,String path,String photo,long start,long end,String logo){
            this.logo=logo;
            this.title=title;this.type=type;this.year=year;this.category=category;this.summary=summary;
            this.url=HOST+path;this.photo=photo;this.start=start;this.end=end;
        }
    }
    static String text(String s){
        return s.replaceAll("<[^>]*>"," ").replace("&amp;","&").replace("&nbsp;"," ")
            .replace("&#39;","'").replace("&#x27;","'").replace("&quot;","\"").replaceAll("\\s+"," ").trim();
    }
    private static String group(String row,String regex){
        Matcher m=Pattern.compile(regex,Pattern.DOTALL).matcher(row);
        return m.find()?text(m.group(1)):"";
    }
    static List<Listing> cinemas(String html){
        List<Listing> out=new ArrayList<>();
        for(String row:html.split("<div class=\"row\" id=\"w(?=\\d+\")")){
            if(!row.matches("(?s)^\\d+\".*")||row.contains(">رعب</a>")||row.contains(">+18</li>")||row.contains(">+16</li>"))continue;
            String path=group(row,"<h3><a href=\"(/work/\\d+/)\"");
            String name=group(row,"<h3><a [^>]*>([^<]+)</a>");
            String art=group(row,"data-src=\"(https://media\\d+\\.elcinema\\.com/uploads/[^\"]+)\"");
            String year=group(row,"/release_year/(\\d{4})/");
            String description=group(row,"<p>\\s*<p>(.*?)</p>");
            if(path.isEmpty()||name.isEmpty())continue;
            if(description.isEmpty())description="راجع دور العرض ومواعيد الحفلات في قطر على السينما.كوم.";
            if(description.length()>185)description=description.substring(0,182)+"…";
            out.add(new Listing(name,"فيلم",year,"سينمات قطر",description,path+"theater/qa",art,0,0));
        }
        return out;
    }
    private static final Pattern TIME=Pattern.compile("(\\d{1,2}):(\\d\\d)\\s*(صباح|مساء)");
    private static final Pattern SLOT=Pattern.compile("data-work-id=\"(\\d+)\" data-category=\"(1|3|16)\"([^>]*?)>(.*?)</ul>",Pattern.DOTALL);
    private static int minute(Matcher m){
        return (Integer.parseInt(m.group(1))%12+(m.group(3).equals("مساء")?12:0))*60+Integer.parseInt(m.group(2));
    }

    // TV guide identifiers distinguish MIX films from MIX One and MIX Arabic.
    static String channelName(String id,String title){
        if("1128".equals(id))return "MBC2";
        if("1355".equals(id))return "MIX";
        return title;
    }
    static int priority(String channel){
        String s=channel.trim().toLowerCase(Locale.ROOT).replaceAll("[أإآ]","ا").replaceAll("\\s+"," ");
        if(s.matches("mbc ?2|ام بي سي [2٢]|ميكس|ميكس هوليوود|ميكس هوليود|mix( hollywood)?"))return 2;
        if(s.contains("موفيز")||s.contains("movies")||s.matches("ام بي سي (ماكس|اكشن)|ستار اكشن|mbc (action|max)|star action"))return 1;
        return 0;
    }
    private static final List<String> MONTHS=Arrays.asList("يناير","فبراير","مارس","أبريل","مايو","يونيو","يوليو","أغسطس","سبتمبر","أكتوبر","نوفمبر","ديسمبر");
    static List<Listing> channel(String html,String id,long now){
        List<Listing> out=new ArrayList<>();
        ZoneId cairo=ZoneId.of("Africa/Cairo");
        LocalDate today=Instant.ofEpochMilli(now).atZone(cairo).toLocalDate();
        for(String day:html.split("<div class=\"\\s*dates\">")){
            int end=day.indexOf("</div>");
            if(end<0||end>120)continue;
            Matcher label=Pattern.compile("(\\d{1,2})\\s+([ء-ي]+)").matcher(text(day.substring(0,end)));
            if(!label.find())continue;
            int month=1+MONTHS.indexOf(label.group(2)),number=Integer.parseInt(label.group(1));
            LocalDate date=null;
            for(int offset=-1;offset<=1;offset++){
                LocalDate candidate=today.plusDays(offset);
                if(candidate.getMonthValue()==month&&candidate.getDayOfMonth()==number)date=candidate;
            }
            if(date==null)continue;
            for(String row:day.split("boxed-category-1 padded-half")){
                int cut=row.indexOf("stars-rating-lg");
                if(cut>0)row=row.substring(0,cut);
                Matcher time=TIME.matcher(row);
                String duration=group(row,"\\[(\\d+)\\s+دقيقة");
                String work=group(row,"href=\"(/work/\\d+/)\">");
                String title=group(row,"href=\"/work/\\d+/\">([^<]+)</a>");
                if(!time.find()||title.isEmpty()||work.isEmpty()||duration.isEmpty())continue;
                int minutes=minute(time);
                long a=date.atTime(minutes/60,minutes%60).atZone(cairo).toInstant().toEpochMilli();
                long b=a+Integer.parseInt(duration)*60000L;
                if(b<=now||a>now+24*3600000L)continue;
                out.add(new Listing(title,"فيلم",group(row,"\\((\\d{4})\\)"),channelName(id,""),"",
                    work+"tvguide","",a,b,PosterSearch.logoUrl(id)));
            }
        }
        return out;
    }
    static List<Listing> tv(String html,long now){
        Map<String,Listing> out=new LinkedHashMap<>();
        String selected=group(html,"only-date no-margin\" value=\"([0-9: -]+)\"");
        String date=group(html,"name=\"only_date\" value=\"([0-9-]+)\"");
        String hour=group(html,"name=\"only_time\" value=\"([0-9:]+)\"");
        if(date.isEmpty()||hour.isEmpty())return new ArrayList<>();
        // The guide's selected current hour provides the effective offset even on TVs with old Cairo DST data.
        ZoneId zone=ZoneId.of("Africa/Cairo");
        try{
            long ref=LocalDateTime.parse(selected.replace(' ','T')).toEpochSecond(ZoneOffset.UTC);
            long delta=Math.floorDiv(ref,3600)-Math.floorDiv(now,3600000);
            if(delta==2||delta==3)zone=ZoneOffset.ofHours((int)delta);
        }catch(DateTimeException ignored){}
        ZonedDateTime anchor=LocalDateTime.parse(date+"T"+hour).atZone(zone);
        if(Math.abs(now-anchor.toInstant().toEpochMilli())>4*3600000)return new ArrayList<>();
        Map<String,String> posters=new HashMap<>();
        Matcher pics=Pattern.compile("href=\"/work/(\\d+)/\"><img [^>]*data-src=\"(https://media\\d+\\.elcinema\\.com/uploads/[^\"]+)\"").matcher(html);
        while(pics.find())posters.put(pics.group(1),pics.group(2));
        for(String line:html.split("<div class=\"tv-line\">")){
            String channel=group(line,"title=\"([^\"]+)\" href=\"/tvguide/\\d+/\"><img");
            if(channel.isEmpty())channel=group(line,"href=\"/tvguide/\\d+/\">([^<]+)</a>");
            channel=channelName(group(line,"href=\"/tvguide/(\\d+)/\""),channel);
            if(channel.isEmpty())continue;
            String logo=group(line,"(?:data-)?src=\"(https://media\\d+\\.elcinema\\.com/tvguide/\\d+_[12]\\.png)\"");
            if(logo.isEmpty())logo=PosterSearch.logoUrl(group(line,"href=\"/tvguide/(\\d+)/\""));
            Matcher slots=SLOT.matcher(line);
            while(slots.find()){
                String row=slots.group(4),id=slots.group(1);
                String title=group(row,"href=\"/work/"+id+"/\">([^<]+)</a>");
                if(title.isEmpty())continue;
                String type=slots.group(2).equals("16")?"برنامج":slots.group(2).equals("3")?"مسلسل":"فيلم";
                Matcher times=TIME.matcher(row);
                if(!times.find())continue;
                int from=minute(times);
                if(!times.find())continue;
                int duration=Math.floorMod(minute(times)-from,1440);
                if(duration==0||duration>480)continue;
                ZonedDateTime start=anchor.toLocalDate().atTime(from/60,from%60).atZone(zone);
                if(start.isBefore(anchor.minusHours(10)))start=start.plusDays(1);
                if(start.isAfter(anchor.plusHours(10)))start=start.minusDays(1);
                long a=start.toInstant().toEpochMilli(),b=a+duration*60000L;
                if(b<=now||a>now+3*3600000L)continue;
                String year=group(row,"\\((\\d{4})\\)");
                String slotKey=id+"@"+channel+"@"+a;
                Listing old=out.get(slotKey);
                if(old!=null && old.start<=a)continue;
                String path="/work/"+id+"/";
                String photo=posters.getOrDefault(id,"");
                out.put(slotKey,new Listing(title,type,year,channel,"",path+"tvguide",photo,a,b,logo));
            }
        }
        List<Listing> result=new ArrayList<>(out.values());
        result.sort(Comparator.comparingInt((Listing v)->v.type.equals("فيلم")?-priority(v.category):0)
                .thenComparingLong(v->v.start));
        return result;
    }
    static String timeText(long start,long end,long now){
        if(now>=end)return "انتهى موعد العرض. افتح الدليل للمواعيد التالية.";
        String status=now>=start?"الآن":"اليوم";
        if(!Instant.ofEpochMilli(now).atZone(DOHA).toLocalDate().equals(Instant.ofEpochMilli(start).atZone(DOHA).toLocalDate())&&start>now)
            status="غدًا";
        return status+" · "+clock.format(Instant.ofEpochMilli(start))+" إلى "+clock.format(Instant.ofEpochMilli(end))+" بتوقيت الدوحة";
    }
}