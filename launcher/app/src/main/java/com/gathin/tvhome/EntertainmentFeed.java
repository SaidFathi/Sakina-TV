package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.*;

final class EntertainmentFeed {
    private static final String TAG="TvHomeFeatured", PREFS="entertainment_live_v4";
    private static final long HOUR=3600000L;
    private static final ExecutorService IO=Executors.newFixedThreadPool(2);
    private static final ExecutorService ART=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    // Close the model between rotations once the current and next images are both done.
    private static final Runnable unloadReview=()->ART.execute(ArtworkReview::release);
    private static final Set<String> running=new HashSet<>();
    private static final String[] feeds={"mbc2","mix","tvGuide3","cinemas","trending","appleQA","movies","series","netMovies","netShows",
            "shahidFilms","shahidSeries","watchMovies","watchTV"};
    // Additional landscape sources. All images, including these, require local classification.
    private static volatile JSONObject images;
    static void loadImages(Context context){
        if(images!=null)return;
        try(InputStream in=context.getAssets().open("reviewed-landscapes.json")){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] b=new byte[4096]; int count;
            while((count=in.read(b))!=-1)out.write(b,0,count);
            images=new JSONObject(out.toString("UTF-8"));
        }catch(Exception e){Log.w(TAG,"No artwork index",e);}
    }
    static String artKey(String url){
        String base=url.split("\\?",2)[0], last=base.substring(base.lastIndexOf('/')+1);
        if(base.matches("https://elcinema\\.com/work/\\d+/(tvguide|theater/qa)"))return "ec"+base.split("/")[4];
        if(base.startsWith("https://itunes.apple.com/"))return last.replaceFirst("^id","a");
        if(base.startsWith("https://tv.apple.com/qa/"))return last;
        if(base.startsWith("https://www.watchit.com/watch/ar/"))return last;
        if(base.startsWith("https://www.netflix.com/title/"))return "n"+last;
        if(base.startsWith("https://shahid.mbc.net/ar/"))return last.replaceFirst("^(movie|id|season|series)-(\\d+).*","s$2");
        return "";
    }
    static String artwork(String url){return images==null?"":images.optString(artKey(url),"");}

    static final class Item {
        final String title,type,year,genre,summary,source,url,poster,key,logo;
        final long start,end;
        String slotId(){return url+"@"+genre+"@"+start;}
        int priority(){return start>0&&type.equals("فيلم")?ElCinema.priority(genre):0;}
        boolean expired(){return end>0&&System.currentTimeMillis()>=end;}
        boolean cinema(){return url.startsWith("https://elcinema.com/")&&start==0;}
        String action(){return cinema()?"مواعيد السينما":start>0?"دليل العرض":"افتح في "+source;}
        Item(String title,String type,String year,String genre,String summary,String source,String url){
            this(title,type,year,genre,summary,source,url,"");
        }
        Item(String title,String type,String year,String genre,String summary,String source,String url,String candidate){
            this(title,type,year,genre,summary,source,url,candidate,0,0);
        }
        Item(String title,String type,String year,String genre,String summary,String source,String url,String candidate,long start,long end){
            this(title,type,year,genre,summary,source,url,candidate,start,end,"");
        }
        Item(String title,String type,String year,String genre,String summary,String source,String url,String candidate,long start,long end,String logo){
            this.logo=PosterSearch.logo(logo)?logo:genre.equals("MBC2")?PosterSearch.logoUrl("1128"):genre.equals("MIX")?PosterSearch.logoUrl("1355"):"";
            this.start=start;this.end=end;
            this.title=title;this.type=type;this.year=year;this.genre=genre;this.summary=summary;
            this.source=source;this.url=url;this.poster=ArtworkPolicy.trusted(candidate)?candidate:artwork(url);this.key=DiscoveryOrder.key(type,title);
        }
        JSONObject json(){
            JSONObject j=new JSONObject();
            try{j.put("t",title).put("k",type).put("y",year).put("g",genre)
                    .put("d",summary).put("s",source).put("u",url).put("wide",poster).put("from",start).put("until",end).put("logo",logo);}catch(Exception ignored){}
            return j;
        }
        static Item from(JSONObject j){
            return new Item(j.optString("t"),j.optString("k"),j.optString("y"),j.optString("g"),
                    j.optString("d"),j.optString("s"),j.optString("u"),j.optString("wide"),j.optLong("from"),j.optLong("until"),j.optString("logo"));
        }
    }

    static List<Item> cached(Context context){
        loadImages(context);
        SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        Map<String,Item> unique=new LinkedHashMap<>();
        for(String name:feeds){
            if(System.currentTimeMillis()-prefs.getLong(name+"At",0)>7*24*HOUR)continue;
            try{
                JSONArray items=new JSONArray(prefs.getString(name,"[]"));
                for(int i=0;i<items.length();i++){
                    Item item=Item.from(items.getJSONObject(i));
                    if(item.expired())continue;
                    String uniqueKey=item.start>0?item.slotId():(item.cinema()?"cinema:":"")+item.key;
                    Item previous=unique.get(uniqueKey);
                    if(!artKey(item.url).isEmpty() && (previous==null || (previous.poster.isEmpty()&&!item.poster.isEmpty())))
                        unique.put(uniqueKey,item);
                }
            }catch(Exception e){Log.w(TAG,"Skipping "+name);}
        }
        return new ArrayList<>(unique.values());
    }

    static void refresh(Context context,Consumer<List<Item>> callback){
        Context app=context.getApplicationContext();
        SharedPreferences prefs=app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        long now=System.currentTimeMillis();
        for(String name:feeds){
            long age=now-prefs.getLong(name+"At",0), retry=now-prefs.getLong(name+"Try",0);
            long fresh=name.equals("tvGuide3")?HOUR/4:name.equals("mbc2")||name.equals("mix")?HOUR:6*HOUR;
            if((age>=0 && age<fresh)||(retry>=0 && retry<15*60000L)||!running.add(name))continue;
            IO.execute(()->{
                boolean changed=false;
                try{
                    List<Item> items=download(name,prefs);
                    if(items.isEmpty()&&!name.equals("mix")&&!name.equals("mbc2"))throw new IOException("No usable items");
                    JSONArray save=new JSONArray();
                    int wide=0;
                    for(Item item:items){save.put(item.json());if(!item.poster.isEmpty())wide++;}
                    prefs.edit().putString(name,save.toString()).putLong(name+"At",System.currentTimeMillis()).apply();
                    Log.i(TAG,name+" titles="+items.size()+" wide="+wide);
                    changed=true;
                }catch(Exception e){
                    Log.w(TAG,name+" kept cache, "+e.getClass().getSimpleName());
                    prefs.edit().putLong(name+"Try",System.currentTimeMillis()).apply();
                }
                boolean update=changed;
                MAIN.post(()->{
                    running.remove(name);
                    if(update)callback.accept(cached(app));
                });
            });
        }
    }
    private static List<Item> download(String name,SharedPreferences prefs)throws Exception{
        switch(name){
            case "mbc2":case "mix":{
                String id="mbc2".equals(name)?"1128":"1355";
                String page=readText(ElCinema.HOST+"/tvguide/"+id+"/",900000);
                if(!page.contains("class=\"row tvgrid\""))throw new IOException("Channel schedule unavailable");
                List<Item> items=new ArrayList<>();
                for(ElCinema.Listing v:ElCinema.channel(page,id,System.currentTimeMillis()))
                    items.add(new Item(v.title,v.type,v.year,v.category,"","السينما.كوم",v.url,v.photo,v.start,v.end,v.logo));
                return items;
            }
            case "tvGuide3":case "cinemas":{
                boolean tv=name.equals("tvGuide3");
                String page=readText(ElCinema.HOST+(tv?"/tvguide/":"/now/qa/"),1200000);
                List<ElCinema.Listing> data=tv?ElCinema.tv(page,System.currentTimeMillis()):ElCinema.cinemas(page);
                List<Item> result=new ArrayList<>();
                Map<String,Integer> counts=new HashMap<>();
                for(ElCinema.Listing v:data){
                    if(counts.merge(v.type,1,Integer::sum)>28)continue;
                    result.add(new Item(v.title,v.type,v.year,v.category,v.summary,"السينما.كوم",v.url,v.photo,v.start,v.end,v.logo));
                }
                Log.i(TAG,name+" groups="+counts);
                return result;
            }
            case "trending":case "shahidSeries":
                return carousel(readText("https://shahid.mbc.net/ar/"+(name.equals("trending")?"trending":"series"),1800000));
            case "shahidFilms":return shahidMovies(readText("https://shahid.mbc.net/sitemap-movies.xml",4500000));
            case "movies":return appleFeed("topmovies","فيلم أجنبي");
            case "series":return appleFeed("toptvseasons","مسلسل أجنبي");
            case "appleQA":return appleQA(readText("https://tv.apple.com/qa",2200000));
            case "netMovies":case "netShows":
                boolean series=name.equals("netShows");
                return netflix(new String(downloadBytes("https://www.netflix.com/tudum/top10/qatar"+(series?"/tv":""),
                        4200000,true),StandardCharsets.UTF_8),series);
            default:return watchit(name.equals("watchTV"),prefs);
        }
    }
    // Extract a complete JSON value at the requested marker without materialising the whole site's state.
    private static JSONObject objectAt(String text,int start)throws Exception{
        int stop=Math.min(start+90000,text.length());
        return (JSONObject)new JSONTokener(text.substring(start,stop)).nextValue();
    }
    static List<Item> netflix(String html,boolean show){
        List<Item> out=new ArrayList<>();
        Set<String> ids=new HashSet<>();
        String tag="\"top10Video\":";
        for(int at=html.indexOf(tag);at>=0 && out.size()<10;at=html.indexOf(tag,at+tag.length())){
            try{
                JSONObject v=objectAt(html,at+tag.length());
                if(!v.optString("maturityRating").matches("([0-9]|1[0-4])\\+|U|G|PG|PG-13|TV-PG|TV-14"))continue;
                String id=v.optString("videoId");
                String title=v.optString("title");
                if(show){
                    int display=html.indexOf("\"displayVideo\":",at);
                    if(display<at || display-at>3500)continue;
                    int parent=html.indexOf("\"parentShow\":{\"__typename\":\"Show\"",display);
                    if(parent<display||parent-display>1600)continue;
                    id=objectAt(html,parent+"\"parentShow\":".length()).getString("videoId");
                    title=child(v,"parentShow").optString("title",title);
                }
                if(!id.matches("\\d{5,13}")||title.trim().isEmpty()||!ids.add(id))continue;
                out.add(new Item(clean(title,80),show?"مسلسل":"فيلم",v.optString("releaseYear"),
                        "الأكثر مشاهدة في قطر",clean(v.optString("shortSynopsis"),175),"Netflix","https://www.netflix.com/title/"+id,netflixImage(html,at)));
            }catch(Exception ignored){} // A partial final record is never presented.
        }
        return out;
    }
    static List<Item> appleQA(String html){
        List<Item> out=new ArrayList<>();
        String tag="{\"$kind\":\"SuperheroLockup\"";
        for(int at=html.indexOf(tag);at>=0;at=html.indexOf(tag,at+1)){
            try{
                JSONObject o=objectAt(html,at);
                String rating=o.getJSONArray("ratingBadges").getJSONObject(0).getString("fallbackText");
                String url=o.getJSONObject("segue").getString("url").split("\\?",2)[0];
                if(!rating.matches("G|PG|PG13|PG-13|[0-9]\\+|1[0-4]\\+")||!url.matches("https://tv\\.apple\\.com/qa/(movie|show)/[^/]+/umc\\.cmc\\.[a-z0-9]+"))continue;
                out.add(new Item(clean(o.getString("title"),80),url.contains("/movie/")?"فيلم أجنبي":"مسلسل أجنبي",
                        "", "مختارات قطر",clean(o.optString("description"),175),"Apple TV",url,appleImage(child(child(o,"artwork"),"wide").optString("template"))));
            }catch(Exception ignored){}
        }
        return out;
    }
    static List<Item> carousel(String html)throws Exception{
        String tag="\"carouselData\":";
        int start=html.indexOf(tag);
        List<Item> out=new ArrayList<>();
        if(start<0)return out;
        JSONArray entries=objectAt(html,start+tag.length()).getJSONArray("editorialItems");
        for(int i=0;i<entries.length();i++){
            JSONObject o=entries.getJSONObject(i).getJSONObject("item");
            String url=child(o,"productUrl").optString("url"),title=clean(o.optString("title"),75);
            if(!url.startsWith("https://shahid.mbc.net/ar/")||!o.optBoolean("available")||title.isEmpty())continue;
            String type=o.optString("productType");
            if(!type.equals("MOVIE")&&!type.equals("SHOW"))continue;
            String date=o.optString("productionDate");
            out.add(new Item(title,type.equals("SHOW")?"مسلسل":"فيلم",date.length()>=4?date.substring(0,4):"",
                    "مختارات شاهد",clean(o.optString("description"),175),"شاهد",url,shahidImage(child(o,"image").optString("landscapeClean"))));
        }
        return out;
    }

    private static String field(String s,String tag){
        String prefix="<"+tag+">";int start=s.indexOf(prefix);
        if(start<0)return "";
        int end=s.indexOf("</"+tag+">",start);
        return end<0?"":unescape(s.substring(start+prefix.length(),end).trim());
    }
    private static String unescape(String text){
        return text.replace("&quot;","\"").replace("&#39;","'").replace("&#x27;","'").replace("&amp;","&");
    }
    static List<Item> shahidMovies(String xml){
        TreeMap<String,List<Item>> byDate=new TreeMap<>(Collections.reverseOrder());
        int start=0;
        while((start=xml.indexOf("<url>",start))>=0){
            int end=xml.indexOf("</url>",start);
            if(end<0)break;
            String row=xml.substring(start,end);start=end+6;
            String url=field(row,"loc"),date=field(row,"lastmod"),title=clean(field(row,"video:title"),75);
            if(!url.startsWith("https://shahid.mbc.net/ar/player/movies/") || !title.matches(".*[ء-ي].*")
                    || !date.matches("\\d{4}-\\d{2}-\\d{2}")||row.contains(">رعب<")||row.contains(">حفلات<")||row.contains(">عمل غنائي<")||row.contains(">ترفيه<"))continue;
            String duration=field(row,"video:duration");
            if(!duration.matches("\\d{1,7}")||Integer.parseInt(duration)<2500)continue;
            String genre=clean(field(row,"video:category"),30);
            byDate.computeIfAbsent(date,k->new ArrayList<>()).add(new Item(title,"فيلم","",genre,
                    clean(field(row,"video:description"),175),"شاهد",url,artwork(url).isEmpty()?shahidImage(field(row,"video:thumbnail_loc")):artwork(url)));
        }
        List<Item> out=new ArrayList<>();
        for(List<Item> day:byDate.values())for(Item movie:day){
            out.add(movie);if(out.size()==24)return out;
        }
        return out;
    }
    static List<String> watchLinks(String xml,boolean series){
        String kind=series?"series":"movies";
        Matcher links=Pattern.compile("<loc>(https://www\\.watchit\\.com/watch/ar/"+kind+"/[\\w%.-]+/"+kind+"-(\\d{1,9}))</loc>").matcher(xml);
        TreeMap<Integer,String> candidates=new TreeMap<>(Collections.reverseOrder());
        while(links.find())candidates.put(Integer.parseInt(links.group(2)),links.group(1));
        return new ArrayList<>(candidates.values());
    }
    private static String match(String text,String pattern){
        Matcher m=Pattern.compile(pattern).matcher(text);
        return m.find()?unescape(m.group(1)):"";
    }
    static Item watchDetails(String url,String html,boolean series){
        String title=clean(field(html,"title"),72),year=match(html,"<p class=\"year\">(\\d{4})</p>");
        String synopsis=match(html,"<meta property=\"og:description\" content=\"([^\"]+)\"");
        String genre=match(html,"<p class=\"genre\">([^<]+)</p>");
        if(year.isEmpty()||title.isEmpty()||html.contains(">رعب<")||Integer.parseInt(year)<LocalDate.now().getYear()-2)return null;
        return new Item(title,series?"مسلسل":"فيلم",year,clean(genre,30),clean(synopsis,175),"WATCH IT",url,ogImage(html));
    }
    private static List<Item> watchit(boolean series,SharedPreferences prefs)throws Exception{
        String section=series?"series":"movie";
        List<String> links=watchLinks(readText("https://www.watchit.com/watch-assets/sitemaps/"+section+".xml",2000000),series);
        List<Item> out=new ArrayList<>();
        // Inspect the latest catalogue entries, but use the actual release years from the detail pages.
        String key="details_"+section;
        JSONObject old=new JSONObject(prefs.getString(key,"{}")),next=new JSONObject();
        int requests=0,failures=0;
        long now=System.currentTimeMillis();
        for(String url:links.subList(0,Math.min(40,links.size()))){
            JSONObject record=old.optJSONObject(url);
            if((record==null||now-record.optLong("at")>3*24*HOUR)&&requests<6&&failures<2){
                try{
                    requests++;
                    Item item=watchDetails(url,readText(url,350000),series);
                    JSONObject result=new JSONObject().put("at",now);
                    if(item!=null)result.put("item",item.json());
                    record=result;
                }catch(Exception e){failures++;}
            }
            if(record!=null){
                next.put(url,record);
                if(record.has("item"))out.add(Item.from(record.getJSONObject("item")));
            }
        }
        if(!links.isEmpty())prefs.edit().putString(key,next.toString()).apply();
        return out.subList(0,Math.min(out.size(),14));
    }
    private static List<Item> appleFeed(String chart, String kind) throws Exception {
        JSONObject feed = new JSONObject(readText("https://itunes.apple.com/us/rss/" + chart + "/limit=100/json", 1_500_000))
                .getJSONObject("feed");
        JSONArray entries = feed.optJSONArray("entry");
        List<Item> out = new ArrayList<>();
        if (entries == null) return out;
        StringBuilder ids = new StringBuilder();
        for (int n = 0; n < entries.length(); n++) {
            JSONObject entry = entries.optJSONObject(n);
            if (entry == null) continue;
            String id = child(child(entry, "id"), "attributes").optString("im:id");
            if (id.matches("[0-9]{5,15}")) {
                if (ids.length() > 0) ids.append(',');
                ids.append(id);
            }
        }
        if (ids.length() == 0) return out;
        JSONObject ratings = new JSONObject(readText("https://itunes.apple.com/lookup?id=" + ids + "&country=us", 1_500_000));
        JSONArray results = ratings.optJSONArray("results");
        Map<String, String> ratingById = new HashMap<>();
        if (results != null) for (int n = 0; n < results.length(); n++) {
            JSONObject result = results.optJSONObject(n);
            if (result != null) {
                String id = result.optString(kind.startsWith("فيلم") ? "trackId" : "collectionId");
                ratingById.put(id, result.optString("contentAdvisoryRating"));
            }
        }
        int minYear = LocalDate.now().getYear() - 2;
        for (int n = 0; n < entries.length() && out.size() < 40; n++) {
            JSONObject e = entries.optJSONObject(n);
            if (e == null) continue;
            String id = child(child(e, "id"), "attributes").optString("im:id");
            String rating = ratingById.get(id);
            if (!allowedRating(rating)) continue;
            String date = child(e, "im:releaseDate").optString("label");
            String year = date.length() >= 4 ? date.substring(0, 4) : "";
            int y;
            try { y = Integer.parseInt(year); } catch (NumberFormatException ex) { continue; }
            if (y < minYear) continue;
            String genre = child(child(e, "category"), "attributes").optString("label");
            if (genre.toLowerCase(java.util.Locale.ROOT).contains("horror")) continue;
            String title = clean(child(e, "im:name").optString("label"), 70);
            String url = child(e, "id").optString("label");
            if (title.isEmpty() || !url.startsWith("https://itunes.apple.com/")) continue;
            String description = clean(child(e, "summary").optString("label"), 180);
            out.add(new Item(title, kind, year, clean(genre, 42), description, "Apple TV", url));
        }
        return out;
    }

    static String genre(String category){
        return category.replace("Action & Adventure","أكشن ومغامرات").replace("Kids & Family","أطفال وعائلة")
            .replace("Sci-Fi & Fantasy","خيال علمي وفانتازيا").replace("Science Fiction","خيال علمي")
            .replace("Drama","دراما").replace("Comedy","كوميديا").replace("Nonfiction","وثائقي").replace("Documentary","وثائقي")
            .replace("Thriller","إثارة").replace("Animation","رسوم متحركة").replace("Sports","رياضة").replace("Romance","رومانسي")
            .replace("Reality & Nonfiction","برامج واقعية").replace("Reality TV","برامج واقعية").replace("Classics","كلاسيكيات");
    }
    static String blurb(Item item){
        if(item.start>0)return ElCinema.timeText(item.start,item.end,System.currentTimeMillis());
        if(item.type.contains("عربي")||item.summary.matches(".*[ء-ي].*"))return item.summary;
        String name=item.title;
        if(name.equals("Way of the Warrior Kid"))return "يقضي صبي خجول الصيف مع خاله الذي يساعده على مواجهة مخاوفه واكتشاف شجاعته.";
        if(name.equals("Chasing Shadows"))return "يجد حبيب نفسه في مواجهة محققين يحاولان كشف الأسرار التي بنى عليها حياته.";
        if(name.startsWith("Pride and Prejudice"))return "تتغير نظرة إليزابيث بينيت إلى السيد دارسي مع انكشاف أسرار العائلتين.";
        if(name.equals("Bad Day"))return "تحاول جوي الوفاء بوعد صغير لابنتها وسط فوضى يوم طويل مليء بالمفاجآت.";
        if(name.equals("Give Me Some Sugah"))return "تغامر امرأة من شيكاغو بكل ما تملك لافتتاح مخبزها، ويغيّر لقاء غير متوقع مسار حياتها.";
        if(name.startsWith("Spider-Man: Brand New Day"))return "يواجه بيتر باركر الجريمة وحيدًا في عالم لم يعد يتذكّره.";
        if(name.startsWith("Practical Magic 2"))return "تعود الشقيقتان إلى أسرار عائلتهما في مغامرة جديدة.";
        if(name.equals("Runner"))return "يخوض جندي سابق سباقًا مع الوقت لتوصيل شحنة طبية عاجلة.";
        if(name.startsWith("Coyote vs."))return "بعد سلسلة من المقالب الفاشلة، يستعين الذئب بمحامٍ لمواجهة شركة أكمي.";
        if(name.startsWith("Disclosure Day"))return "اكتشاف يضع العالم أمام احتمال وجود حياة خارج كوكب الأرض.";
        if(name.startsWith("PAW Patrol"))return "تعصف عاصفة بسفينة الجراء فتقودهم إلى جزيرة مليئة بالديناصورات.";
        if(name.startsWith("Minions & Monsters"))return "مغامرة كوميدية جديدة تجمع المينيونز بمخلوقات غريبة.";
        if(name.startsWith("Forgotten Island"))return "تكتشف صديقتان بوابة غامضة في الليلة الأخيرة قبل أن تفترق طريقاهما.";
        if(name.equals("Michael"))return "رحلة في حياة مايكل جاكسون ومحطات صعوده إلى الشهرة.";
        if(name.startsWith("Fall 2"))return "يعلق متسلّقان على ارتفاع شاهق أثناء رحلة في جبال تايلاند.";
        if(name.startsWith("Shaun the Sheep"))return "يحاول شون إنقاذ احتفال المزرعة بعد أن أتلف المزارع محصول اليقطين.";
        if(name.startsWith("Project Hail Mary"))return "يستيقظ عالم بعيدًا عن الأرض ليجد نفسه في مهمة لإنقاذ الشمس.";
        if(name.startsWith("The Rainmaker"))return "محامٍ شاب يتحدى شركة تأمين كبيرة في قضية تختبر مبادئه.";
        if(name.startsWith("Marshals"))return "ينضم كايسي إلى فريق من رجال الأمن لملاحقة الجريمة في مونتانا.";
        if(name.startsWith("Grey"))return "تتداخل حياة أطباء المستشفى مع تحديات العمل في غرف العمليات.";
        if(name.startsWith("Ghosts"))return "يكتشف زوجان أن المنزل الذي ورثاه يعجّ بسكان من الماضي.";
        if(name.contains("The West"))return "رحلة وثائقية في تاريخ الغرب الأمريكي ومن عاشوا فيه.";
        if(name.startsWith("CIA,"))return "يتعاون عميلان بأسلوبين مختلفين للتحقيق في تهديدات أمنية.";
        return item.summary;
    }

    private static boolean allowedRating(String rating) {
        return Arrays.asList("G", "PG", "PG-13", "TV-Y", "TV-Y7", "TV-G", "TV-PG", "TV-14").contains(rating);
    }

    private static JSONObject child(JSONObject parent, String key) {
        JSONObject item = parent == null ? null : parent.optJSONObject(key);
        return item == null ? new JSONObject() : item;
    }

    private static String clean(String value, int max) {
        String s = value == null ? "" : value.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }



    private static String netflixImage(String page,int at){
        int start=page.lastIndexOf("\"storyArt\":",at);
        if(start<0||at-start>2000||page.lastIndexOf("\"top10Video\":",at-1)>start)return "";
        return match(page.substring(start,at),"\"url\":\"(https://dnm\\.nflximg\\.net/[^\"]+)\"");
    }
    private static String shahidImage(String link){
        return link.replace("https://mbcshahid.net/mediaObject/","https://shahid.mbc.net/mediaObject/")
                   .replace("{height}","540").replace("{width}","960").replace("{croppingPoint}","50")
                   +(link.contains("?")||link.isEmpty()?"":"?height=540&width=960&croppingPoint=50&version=1");
    }
    private static String appleImage(String link){
        return link.replace("{w}x{h}{c}.{f}","960x540.jpg").replace("1200x675","960x540");
    }
    private static String ogImage(String page){
        return match(page,"<meta property=\"og:image\" content=\"([^\"]+)\"")
            .replace("&#x2F;","/").replace("&#x3D;","=").replace("&#x3A;",":");
    }
    private static final android.util.LruCache<String,String> resolved=new android.util.LruCache<>(100);
    private static String resolve(Item item)throws Exception{
        if(!item.poster.isEmpty())return item.poster;
        String url=resolved.get(item.url);
        if(url!=null)return url;
        if(item.url.startsWith("https://itunes.apple.com/"))
            url=appleImage(ogImage(readText(item.url,1800000)));
        else if(item.url.startsWith("https://www.watchit.com/watch/ar/"))
            url=ogImage(readText(item.url,350000));
        else if(item.url.startsWith("https://shahid.mbc.net/ar/")){
            String page=readText(android.net.Uri.encode(item.url,":/%-._~"),2000000);
            url=shahidImage(match(page,"\"landscapeClean\":\"(https://shahid\\.mbc\\.net/mediaObject/[^\"]+)\""));
        }
        if(!ArtworkPolicy.trusted(url))return "";
        resolved.put(item.url,url);return url;
    }
    private static final android.util.LruCache<String,Boolean> approved=new android.util.LruCache<>(96);
    private static long lastPrune;
    private static final android.util.LruCache<String,Boolean> denied=new android.util.LruCache<>(200);
    private static String cacheKey(byte[] content)throws Exception{
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(content);
        return android.util.Base64.encodeToString(digest,android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
    }
    private static void cache(File dir,File file,byte[] bytes){
        if(!dir.isDirectory()&&!dir.mkdirs())return;
        BannerCache.prune(dir,System.currentTimeMillis(),bytes.length);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}
        catch(IOException e){file.delete();}
    }

    static final class Art {
        final Bitmap bitmap;
        final boolean logo;
        final String channel;
        Art(Bitmap bitmap,boolean logo,String channel){
            this.bitmap=bitmap;this.logo=logo;this.channel=channel;
        }
    }
    private static Bitmap loadCandidate(Context app,String link,boolean portrait,boolean logo){
        if(Thread.currentThread().isInterrupted() || !(logo?PosterSearch.logo(link):ArtworkPolicy.trusted(link)))return null;
        try{
            String key=cacheKey(link.getBytes(StandardCharsets.UTF_8));
            if(denied.get(key)!=null)return null;

            File dir=new File(app.getCacheDir(),"reviewed_v2");
            File file=new File(dir,key+".img");
            boolean cached=BannerCache.usable(file,System.currentTimeMillis());
            byte[] bytes=cached?java.nio.file.Files.readAllBytes(file.toPath()):downloadBytes(link,logo?250000:1800000,false,true);
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            int w=options.outWidth,h=options.outHeight;
            if(w<1||h<1||w>2300||h>2200||w*(long)h>3600000
                    ||(logo?(w<32||h<16||w>600||h>600):(w<(portrait?250:500)||h<250||w<h*(portrait?.45f:1.20f)||w>h*2.4f))){
                file.delete();return null;
            }
            if(Thread.currentThread().isInterrupted())return null;
            options.inJustDecodeBounds=false;
            options.inSampleSize=(w>1500||h>1500)?2:1;
            options.inPreferredConfig=logo?Bitmap.Config.ARGB_8888:Bitmap.Config.RGB_565;
            Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            if(bitmap==null){file.delete();return null;}
            // Only the provider's numbered channel icons can take the logo path.
            if(!logo){
                String hash=cacheKey(bytes);
                if(approved.get(hash)==null){
                    if(!ArtworkReview.approve(app,bitmap)){
                        denied.put(key,true);bitmap.recycle();file.delete();return null;
                    }
                    approved.put(hash,true);
                }
            }
            if(Thread.currentThread().isInterrupted())return null;
            if(!cached)cache(dir,file,bytes);
            return bitmap;
        }catch(Exception|LinkageError|OutOfMemoryError e){
            Log.w(TAG,"Image skipped: "+e.getClass().getSimpleName());return null;
        }
    }
    private static String pageHead(String address,int limit)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(address).openConnection();
        conn.setConnectTimeout(3500);conn.setReadTimeout(4000);
        conn.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 12; TV) Sakina/1.0");
        try{
            if(conn.getResponseCode()!=200)return "";
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];
                while(out.size()<limit){
                    int n=in.read(b,0,Math.min(b.length,limit-out.size()));
                    if(n<0)break;
                    out.write(b,0,n);
                }
                return out.toString("UTF-8");
            }
        }finally{conn.disconnect();}
    }
    private static String[] findTitle(String title,String year,boolean movie)throws Exception{
        String key="identity:"+movie+":"+year+":"+title;
        String saved=resolved.get(key);
        if(saved!=null)return saved.split("\\n",-1);
        String query=PosterSearch.query(title).toLowerCase(Locale.ROOT);
        if(query.isEmpty()||!year.matches("(19|20)\\d\\d")||!query.matches("[a-z0-9].*"))return new String[]{"",""};
        String url="https://v3.sg.media-imdb.com/suggestion/"+query.charAt(0)+"/"+android.net.Uri.encode(query)+".json";
        JSONArray matches=new JSONObject(readText(url,180000)).getJSONArray("d");
        for(int i=0;i<matches.length();i++){
            JSONObject row=matches.getJSONObject(i);
            String kind=row.optString("qid");
            if(!(movie?kind.equals("movie")||kind.equals("tvMovie"):kind.equals("tvSeries")||kind.equals("tvMiniSeries")||kind.equals("tvSpecial")))continue;
            if(!PosterSearch.same(title,year,row.optString("l"),row.optString("y")))continue;
            String src=child(row,"i").optString("imageUrl");
            String id=row.optString("id");
            if(!id.matches("tt[0-9]{7,8}"))continue;
            if(!ArtworkPolicy.trusted(src))src="";
            String poster=src.replace("._V1_.jpg","._V1_SX600_.jpg");
            resolved.put(key,id+"\n"+poster);
            return new String[]{id,poster};
        }
        return new String[]{"",""};
    }
    private static String cachedLookup(String title,String year,boolean movie,boolean banner){
        if(Thread.currentThread().isInterrupted())return "";
        String key=(banner?"plex:":"imdb:")+movie+":"+year+":"+title;
        String link=resolved.get(key);
        if(link!=null)return link;
        try{
            if(banner){
                String path=PosterSearch.plexPath(title,year,movie);
                if(path.isEmpty())return "";
                link=PosterSearch.plexImage(pageHead(path,64000),title,year);
            }else link=findTitle(title,year,movie)[1];
            if(!ArtworkPolicy.trusted(link))link="";
            resolved.put(key,link);
            return link;
        }catch(Exception e){return "";}
    }
    private static Art channelArt(Context app,Item item){
        Bitmap logo=loadCandidate(app,item.logo.replace("_2.png","_1.png"),false,true);
        if(logo==null&&item.logo.endsWith("_2.png"))logo=loadCandidate(app,item.logo,false,true);
        return new Art(logo,true,item.genre);
    }
    private static final class Work {
        String title,primary,plot,id="";
        Work(Item item){
            title=item.title;primary=item.poster;
            plot=item.start>0?item.summary:blurb(item);
        }
        void load(Item item){
            String work=item.url.replaceFirst("/(?:tvguide|theater/qa)$","/");
            String info=resolved.get("head:"+work);
            if(info==null&&!Thread.currentThread().isInterrupted()){
                try{
                    String page=pageHead(work,115000);
                    if(page.isEmpty())return;
                    info=ogImage(page)+"\n"+PosterSearch.alternateTitle(page).replaceAll("\\s+"," ")
                            +"\n"+FamilyGuide.imdb(page)+"\n"+FamilyGuide.plot(page);
                    resolved.put("head:"+work,info);
                }catch(Exception ignored){}
            }
            if(info==null)return;
            String[] parts=info.split("\n",-1);
            if(parts.length!=4)return;
            if(primary.isEmpty())primary=parts[0];
            if(!parts[1].isEmpty()&&title.matches(".*[ء-ي].*"))title=parts[1];
            id=parts[2];
            if(!parts[3].isEmpty())plot=parts[3];
        }
    }
    private static Art cinemaArt(Context app,Item item,Work data,Consumer<Art> callback){
        String title=data.title,primary=data.primary;
        boolean movie=item.type.startsWith("فيلم");
        Bitmap first=loadCandidate(app,primary,true,false);
        if(first!=null && first.getWidth()>=first.getHeight()*1.2f)return new Art(first,false,"");
        // Display an approved portrait without waiting for the wide-image search to finish.
        if(first!=null)MAIN.post(()->callback.accept(new Art(first,false,"")));
        if(Thread.currentThread().isInterrupted())return null;
        Bitmap wide=loadCandidate(app,cachedLookup(title,item.year,movie,true),false,false);
        if(wide!=null){
            Log.i(TAG,"Matched wide banner by title and year");
            return new Art(wide,false,"");
        }
        if(first!=null){Log.i(TAG,"Using approved elCinema portrait");return null;}
        if(Thread.currentThread().isInterrupted())return null;
        Bitmap alternate=loadCandidate(app,cachedLookup(title,item.year,movie,false),true,false);
        if(alternate!=null){
            Log.i(TAG,"Matched alternate poster by title and year");
            return new Art(alternate,false,"");
        }
        if(item.start<=0||Thread.currentThread().isInterrupted())return null;
        Art logo=channelArt(app,item);
        Log.i(TAG,logo.bitmap==null?"Channel name fallback":"Channel logo fallback");
        return logo;
    }
    static final class Info {
        final String plot,id;
        final int rating;
        Info(Work data,int rating){
            plot=FamilyGuide.brief(data.plot,260);id=data.id;this.rating=rating;
        }
    }
    private static java.nio.ByteBuffer index;
    private static int lookup(Context app,String id){
        if(id.isEmpty())return -1;
        try{
            if(index==null)try(InputStream file=app.getAssets().open("parents-guide.bin")){
                int size=file.available();
                if(size<4||size>1024*1024||size%4!=0)return -1;
                byte[] bytes=new byte[size];new DataInputStream(file).readFully(bytes);
                index=java.nio.ByteBuffer.wrap(bytes);
            }
            return FamilyGuide.rating(index,id);
        }catch(IOException e){return -1;}
    }
    static Future<?> prepare(Context context,Item item,boolean pictures,boolean online,
                             Consumer<Art> imageReady,Consumer<Info> infoReady){
        Context app=context.getApplicationContext();
        return ART.submit(()->{
            long started=android.os.SystemClock.elapsedRealtime();
            MAIN.removeCallbacks(unloadReview);
            Work data=new Work(item);
            boolean cinema=item.url.startsWith("https://elcinema.com/work/");
            boolean movie=item.type.startsWith("فيلم");
            try{
                long now=System.currentTimeMillis();
                if(now-lastPrune>HOUR||now<lastPrune){
                    BannerCache.prune(new File(app.getCacheDir(),"reviewed_v2"),now,0);
                    lastPrune=now;
                }
                if(cinema && online)data.load(item);
                if(Thread.currentThread().isInterrupted())return;
                if(!data.id.isEmpty()&&!data.plot.isEmpty()){
                    Info early=new Info(data,lookup(app,data.id));
                    MAIN.post(()->infoReady.accept(early));
                }
                if(pictures && online){
                    Art result=cinema?cinemaArt(app,item,data,imageReady)
                            :new Art(loadCandidate(app,resolve(item),CinemaDesk.personal(item),false),false,"");
                    if(result!=null&&!Thread.currentThread().isInterrupted())MAIN.post(()->imageReady.accept(result));
                }
            }catch(Exception|LinkageError|OutOfMemoryError e){
                Log.w(TAG,"Artwork fallback: "+e.getClass().getSimpleName());
            }finally{
                MAIN.postDelayed(unloadReview,4500);
            }
            if(Thread.currentThread().isInterrupted())return;
            if(online&&data.id.isEmpty()&&(movie||item.type.startsWith("مسلسل"))){
                try{data.id=findTitle(data.title,item.year,movie)[0];}catch(Exception ignored){}
            }
            if(Thread.currentThread().isInterrupted())return;
            int rating=lookup(app,data.id);
            if(online&&data.plot.isEmpty()){
                try{
                    String path=PosterSearch.plexPath(data.title,item.year,movie);
                    if(!path.isEmpty()){
                        String page=pageHead(path,64000);
                        if(!PosterSearch.plexImage(page,data.title,item.year).isEmpty())
                            data.plot=match(page,"property=\"og:description\" content=\"([^\"]+)\"");
                    }
                }catch(Exception ignored){}
            }
            if(Thread.currentThread().isInterrupted())return;
            Info result=new Info(data,rating);
            Log.i(TAG,"Banner prepared ms="+(android.os.SystemClock.elapsedRealtime()-started)
                    +" plot="+!result.plot.isEmpty()+" rated="+(rating>=0));
            MAIN.post(()->infoReady.accept(result));
        });
    }
    static void releaseMemory(){
        MAIN.removeCallbacks(unloadReview);
        ART.execute(()->{
            ArtworkReview.release();
            index=null;resolved.evictAll();denied.evictAll();
        });
    }
    static String readText(String url, int limit) throws Exception {
        return new String(readBytes(url, limit), StandardCharsets.UTF_8);
    }

    static byte[] readBytes(String url, int limit) throws Exception {
        return downloadBytes(url,limit,false);
    }
    // Only complete Netflix chart records can be used if a server closes a chunked response early.
    private static byte[] downloadBytes(String url,int limit,boolean partial)throws Exception {
        return downloadBytes(url,limit,partial,false);
    }
    private static byte[] downloadBytes(String url,int limit,boolean partial,boolean image)throws Exception {
        URL parsed = new URL(url);
        if (!"https".equals(parsed.getProtocol())) throw new IllegalArgumentException("HTTPS required");
        HttpURLConnection connection = (HttpURLConnection) parsed.openConnection();
        if(image)connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(8_000);
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12; TV) Sakina/1.0");
        try {
            if (connection.getResponseCode() != 200) throw new IllegalStateException("HTTP " + connection.getResponseCode());
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192];
                int n;
                while (true) {
                    try {n=input.read(chunk);} catch(IOException e){if(partial && out.size()>100000)break;throw e;}
                    if(n<0)break;
                    if (out.size() + n > limit) throw new IllegalStateException("Response too large");
                    out.write(chunk, 0, n);
                }
                return out.toByteArray();
            }
        } finally { connection.disconnect(); }
    }
}
