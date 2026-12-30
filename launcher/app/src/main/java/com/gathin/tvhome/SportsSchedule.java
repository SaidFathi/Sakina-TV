package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Scheduled matches currently inside a 150-minute playing window; these are not live scores. */
final class SportsSchedule {
    private static final String PREFS = "home_sports_schedule8";
    private static final long REFRESH_MS = 2 * 60 * 60_000L;
    private static final String[] LEAGUE_IDS = {"4829", "4663"};
    private static final String[] LEAGUE_NAMES = {"الدوري المصري", "الدوري القطري"};
    private static final ZoneId QATAR = ZoneId.of("Asia/Qatar");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static final class Game {
        final String league, home, away, url;
        String homeLogo="",awayLogo="",follow="",broadcaster="";
        final long kickoff;
        final int importance;
        Game(String league, String home, String away, String url, long kickoff, int importance) {
            this.league = league; this.home = home; this.away = away; this.url = url;
            this.kickoff = kickoff; this.importance = importance;
        }
        String title() { return arabic(home) + " × " + arabic(away); }
        private static String arabic(String team){
            String[] teams={"Real Madrid","Barcelona","Atletico Madrid","Atlético Madrid","Real Sociedad","Athletic Club","Villarreal","Valencia","Sevilla","Manchester United","Manchester City","Arsenal","Liverpool","Tottenham Hotspur","Chelsea","Newcastle United","Aston Villa","Everton","West Ham United","Nottingham Forest","Bournemouth","Brentford","Leeds United","Sunderland","Wolverhampton Wanderers","Brighton & Hove Albion","Crystal Palace","Fulham","Paris Saint-Germain","Bayern Munich","Borussia Dortmund","Juventus","AC Milan","Internazionale","Roma","Napoli","Inter Milan","Al Ahly","Al Ahly SC","Zamalek","Pyramids FC","Al Sadd","Al Duhail","Al Hilal","Al Nassr","Egypt","Qatar","Saudi Arabia","Morocco","France","Spain","England","Brazil","Argentina","Germany","Italy","Portugal","Algeria","Tunisia","Al Ittihad","Inter Miami CF","Hull City","Al Wasl","Al Ain","Al Gharafa","Al Rayyan","Sharjah","Coventry City","Ipswich Town","Middlesbrough","Leicester City","Burnley","Sheffield United","Southampton","West Bromwich Albion"};
            String[] names={"ريال مدريد","برشلونة","أتلتيكو مدريد","أتلتيكو مدريد","ريال سوسيداد","بلباو","فياريال","فالنسيا","إشبيلية","مانشستر يونايتد","مانشستر سيتي","أرسنال","ليفربول","توتنهام","تشيلسي","نيوكاسل","أستون فيلا","إيفرتون","وست هام","نوتنغهام","بورنموث","برينتفورد","ليدز","سندرلاند","وولفرهامبتون","برايتون","كريستال بالاس","فولهام","باريس سان جيرمان","بايرن ميونخ","دورتموند","يوفنتوس","ميلان","إنتر","روما","نابولي","إنتر","الأهلي","الأهلي","الزمالك","بيراميدز","السد","الدحيل","الهلال","النصر","مصر","قطر","السعودية","المغرب","فرنسا","إسبانيا","إنجلترا","البرازيل","الأرجنتين","ألمانيا","إيطاليا","البرتغال","الجزائر","تونس","الاتحاد","إنتر ميامي","هال سيتي","الوصل","العين","الغرافة","الريان","الشارقة","كوفنتري","إبسويتش","ميدلزبره","ليستر سيتي","بيرنلي","شيفيلد يونايتد","ساوثهامبتون","وست بروميتش"};
            for(int i=0;i<teams.length;i++)if(teams[i].equalsIgnoreCase(team))return names[i];
            return team;
        }
    }

    private SportsSchedule() {}

    static SharedPreferences settings(Context c){return c.getSharedPreferences("football_follow",0);}
    private static final ExecutorService PLAYERS=Executors.newSingleThreadExecutor();
    static void resolvePlayers(Context context,Runnable done){
        SharedPreferences f=settings(context);
        long now=System.currentTimeMillis();
        for(String[] row:FootballFollows.PLAYERS){
            String id=row[0];
            if(!f.getStringSet("selected",java.util.Collections.emptySet()).contains(id)
                    ||now-f.getLong("try"+id,0)<15*60000L||now-f.getLong("at"+id,0)<24*3600000L)continue;
            f.edit().putLong("try"+id,now).apply();
            PLAYERS.execute(()->{
                try{
                    String page=EntertainmentFeed.readText("https://site.web.api.espn.com/apis/common/v3/sports/soccer/athletes/"+id,750000);
                    JSONObject athlete=new JSONObject(page).getJSONObject("athlete");
                    if(!id.equals(athlete.getString("id")))return;
                    String team=athlete.getJSONObject("team").getString("displayName").trim();
                    if(team.isEmpty()||team.length()>100)return;
                    f.edit().putString("team"+id,team).putLong("at"+id,System.currentTimeMillis()).apply();
                    if(done!=null)new Handler(Looper.getMainLooper()).post(done);
                }catch(Exception ignored){Log.w("TvHomeSports","Team lookup unavailable");}
            });
        }
    }
    private static FootballFollows follows(Context context){
        SharedPreferences f=settings(context);
        java.util.Map<String,String> teams=new java.util.HashMap<>();
        for(String[] row:FootballFollows.PLAYERS)if(System.currentTimeMillis()-f.getLong("at"+row[0],0)<7*86400000L)
            teams.put(row[0],f.getString("team"+row[0],""));
        return new FootballFollows(f.getStringSet("selected",java.util.Collections.emptySet()),
            f.getString("leagues",""),f.getString("clubs",""),teams);
    }
    static void refresh(Context context, Runnable done) {
        resolvePlayers(context,done);
        Context app = context.getApplicationContext();
        SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (now - p.getLong("last_fetch", 0) < REFRESH_MS) {
            if (done != null) done.run();
            return;
        }
        p.edit().putLong("last_fetch", now).apply();
        IO.execute(() -> {
            JSONArray collected = new JSONArray();
            HashSet<String> seen = new HashSet<>();
            int successful = 0;
            LocalDate today = LocalDate.now(QATAR);
            for (int offset = -1; offset <= 2; offset++) {
                try {
                    JSONArray events = fetchEspn(today.plusDays(offset));
                    successful++;
                    if (events == null) continue;
                    for (int j = 0; j < events.length(); j++) {
                        JSONObject event = normalizeEspn(events.optJSONObject(j));
                        if (event != null && seen.add(event.optString("idEvent"))) collected.put(event);
                    }
                } catch (Exception e) { Log.w("TvHomeSports", "ESPN schedule unavailable", e); }
            }
            for (int i = 0; i < LEAGUE_IDS.length; i++) {
                boolean leagueAvailable = false;
                for (int kind = 0; kind < 3; kind++) {
                    try {
                        JSONArray events = fetch((kind == 1 ? today.minusDays(1) : today).toString(), LEAGUE_IDS[i], kind == 2);
                        leagueAvailable = true;
                        if (events != null) for (int j = 0; j < events.length(); j++) {
                            JSONObject event = events.optJSONObject(j);
                            if (event == null || !seen.add("local-" + event.optString("idEvent"))) continue;
                            event.put("league_ar", LEAGUE_NAMES[i]);
                            event.put("importance", 60 + teamBonus(event.optString("strHomeTeam"), event.optString("strAwayTeam")));
                            event.put("event_url", "https://www.thesportsdb.com/event/" + event.optString("idEvent"));
                            collected.put(event);
                        }
                    } catch (Exception e) {
                        Log.w("TvHomeSports", "Schedule unavailable for " + LEAGUE_IDS[i], e);
                    }
                    // Keep requests well below the free provider's 30-per-minute limit.
                    if (i < LEAGUE_IDS.length - 1 || kind < 2)
                        try { Thread.sleep(1200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                }
                if (leagueAvailable) successful++;
            }
            SharedPreferences.Editor saved = p.edit();
            if (successful > 0) saved.putString("events", collected.toString())
                    .putLong("last_success", System.currentTimeMillis());
            else saved.putLong("last_fetch", System.currentTimeMillis() - REFRESH_MS + 15 * 60_000L);
            saved.apply();
            if (done != null) new Handler(Looper.getMainLooper()).post(done);
        });
    }

    private static JSONArray fetch(String date, String league, boolean next) throws Exception {
        URL url = new URL(next ? "https://www.thesportsdb.com/api/v1/json/123/eventsnextleague.php?id=" + league
                : "https://www.thesportsdb.com/api/v1/json/123/eventsday.php?d=" + date + "&l=" + league);
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP " + c.getResponseCode());
            StringBuilder body = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null && body.length() < 300_000) body.append(line);
            }
            return new JSONObject(body.toString()).optJSONArray("events");
        } finally {
            c.disconnect();
        }
    }

    private static JSONArray fetchEspn(LocalDate date) throws Exception {
        String day = date.format(DateTimeFormatter.BASIC_ISO_DATE);
        URL url = new URL("https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?dates="
                + day + "&limit=1000");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(9000);
        c.setReadTimeout(12000);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP " + c.getResponseCode());
            StringBuilder body = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buffer = new char[8192];
                int count;
                while ((count = r.read(buffer)) != -1) {
                    if (body.length() + count > 5_000_000) throw new IllegalStateException("Schedule too large");
                    body.append(buffer, 0, count);
                }
            }
            return new JSONObject(body.toString()).optJSONArray("events");
        } finally { c.disconnect(); }
    }

    private static JSONObject normalizeEspn(JSONObject event) throws Exception {
        if (event == null) return null;
        JSONArray competitions = event.optJSONArray("competitions");
        JSONObject contest = competitions == null ? null : competitions.optJSONObject(0);
        if (contest == null) return null;
        JSONArray competitors = contest.optJSONArray("competitors");
        if (competitors == null || competitors.length() < 2) return null;
        String home = "", away = "", homeLogo="",awayLogo="";
        for (int i = 0; i < competitors.length(); i++) {
            JSONObject side = competitors.optJSONObject(i);
            if (side == null) continue;
            JSONObject team = side.optJSONObject("team");
            String name = team == null ? "" : team.optString("displayName", "");
            String logo=team==null?"":team.optString("logo","");
            if(!logo.startsWith("https://a.espncdn.com/"))logo="";
            if ("home".equals(side.optString("homeAway"))) { home = name;homeLogo=logo; }
            else awayLogo=logo;
            if ("away".equals(side.optString("homeAway"))) away = name;
        }
        if (home.isEmpty() || away.isEmpty()) return null;
        String note = contest.optString("altGameNote", "");
        int rank = importance(note, home, away);
        // Keep lower ranked events so changing a follow can take effect offline.
        String id = event.optString("id", "");
        if (id.isEmpty()) return null;
        JSONObject status = event.optJSONObject("status");
        JSONObject type = status == null ? null : status.optJSONObject("type");
        String state = type == null ? "" : type.optString("state", "");
        JSONObject result = new JSONObject();
        result.put("idEvent", "espn-" + id);
        result.put("league_ar", leagueName(note)).put("competition",note);
        result.put("homeLogo",homeLogo).put("awayLogo",awayLogo);
        result.put("strHomeTeam", home);
        result.put("strAwayTeam", away);
        result.put("strTimestamp", event.optString("date"));
        result.put("strStatus", "post".equals(state) ? "FT" : "");
        result.put("importance", rank);
        JSONArray broadcasts=contest.optJSONArray("geoBroadcasts");
        if(broadcasts!=null)for(int k=0;k<broadcasts.length();k++){
            JSONObject b=broadcasts.optJSONObject(k);
            if(b==null||b.optJSONObject("media")==null)continue;
            JSONObject region=b.optJSONObject("region");
            if(region!=null && !"qa".equalsIgnoreCase(region.optString("iso")))continue;
            String name=b.optJSONObject("media").optString("shortName","");
            if(!name.isEmpty()){result.put("station",name);break;}
        }
        result.put("event_url", "https://www.espn.com/soccer/match/_/gameId/" + id);
        return result;
    }

    static int importance(String competition, String home, String away) {
        String n = competition.toLowerCase(Locale.ROOT);
        if (has(n, "ncaa", "friendly", "youth", "u-17", "u-20", "u-23", "second division", "laliga 2")) return 0;
        int base;
        if (has(n, "world cup", "euro ", "european championship", "copa america",
                "africa cup of nations", "asian cup", "uefa nations league")) base = 100;
        else if (has(n, "champions league", "europa league", "conference league", "confederation cup",
                "libertadores", "sudamericana", "intercontinental cup")) base = 85;
        else if (has(n, "premier league", "laliga", "serie a", "bundesliga", "ligue 1", "liga portugal",
                "eredivisie", "super lig", "saudi pro league", "egyptian premier", "qatar stars league")) base = 65;
        else if (has(n, "fa cup", "copa del rey", "coppa italia", "dfb pokal", "german cup",
                "coupe de france", "carabao cup", "knvb beker", "scottish cup", "us open cup",
                "egypt cup", "king cup", "emir cup", "afc cup", "arab club", "gulf cup",
                "african nations championship")) base = 60;
        else if (has(n, "mls", "liga mx", "brasileir", "argentine lpf", "j1 league", "women's super league",
                "liga f", "nwsl")) base = 50;
        else if (has(n, "final", "semifinal", "semi-final", "quarterfinal", "quarter-final")) base = 40;
        else return 0;
        if (has(n, "final", "semifinal", "semi-final")) base += 25;
        return base + teamBonus(home, away);
    }

    private static int teamBonus(String home, String away) {
        String teams = (home + " " + away).toLowerCase(Locale.ROOT);
        int bonus = has(teams, "al ahly", "zamalek", "real madrid", "barcelona", "manchester united",
                "manchester city", "liverpool", "arsenal", "chelsea", "bayern munich", "paris saint-germain",
                "inter milan", "ac milan", "juventus", "al sadd", "al hilal", "al nassr") ? 25 : 0;
        if (has(teams, "real madrid") && has(teams, "barcelona")) bonus += 50;
        if (has(teams, "al ahly") && has(teams, "zamalek")) bonus += 50;
        return bonus;
    }

    private static boolean has(String text, String... terms) {
        for (String term : terms) if (text.contains(term)) return true;
        return false;
    }

    private static String leagueName(String note) {
        String n = note.toLowerCase(Locale.ROOT);
        if (n.contains("caf confederation")) return "كأس الكونفدرالية الأفريقية";
        if (n.contains("caf champions")) return "دوري أبطال أفريقيا";
        if (n.contains("uefa champions")) return "دوري أبطال أوروبا";
        if (n.contains("english premier")) return "الدوري الإنجليزي";
        if (n.contains("laliga")) return "الدوري الإسباني";
        if (n.contains("serie a")) return "الدوري الإيطالي";
        if (n.contains("bundesliga")) return "الدوري الألماني";
        if (n.contains("ligue 1")) return "الدوري الفرنسي";
        int comma = note.indexOf(',');
        return comma > 0 ? note.substring(0, comma) : note;
    }

    static List<Game> underway(Context context) {
        return between(context, System.currentTimeMillis() - 150 * 60_000L, System.currentTimeMillis(), false);
    }

    static List<Game> recent(Context context) {
        long now = System.currentTimeMillis();
        return between(context, now - 24 * 60 * 60_000L, now - 150 * 60_000L, true);
    }

    /** Matches in the provider's four-day window, based on kickoff rather than a live result. */
    static List<Game> upcoming(Context context) {
        return between(context, System.currentTimeMillis(), System.currentTimeMillis() + 4 * 24 * 60 * 60_000L, false);
    }

    static long parseKickoff(String stamp) {
        // ESPN omits seconds (2026-10-25T20:00Z); Instant.parse requires them on Android 12.
        if (stamp.length() == 17 && stamp.endsWith("Z"))
            stamp = stamp.substring(0, stamp.length() - 1) + ":00Z";
        return Instant.parse(stamp).toEpochMilli();
    }

    private static List<Game> between(Context context, long earliestKickoff, long latestKickoff, boolean includeFinished) {
        List<Game> games = new ArrayList<>();
        FootballFollows fav=follows(context);
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("events", "[]");
        try {
            JSONArray events = new JSONArray(saved);
            for (int i = 0; i < events.length(); i++) {
                JSONObject e = events.optJSONObject(i);
                if (e == null) continue;
                String status = e.optString("strStatus", "");
                if ((!includeFinished && "FT".equals(status)) || "PST".equals(status) || "CANC".equals(status)) continue;
                long kickoff;
                try {
                    String stamp = e.optString("strTimestamp", "");
                    if (!stamp.endsWith("Z")) stamp = e.getString("dateEvent") + "T" + e.getString("strTime") + "Z";
                    kickoff = parseKickoff(stamp);
                } catch (Exception ignored) { continue; }
                if (kickoff < earliestKickoff || kickoff > latestKickoff) continue;
                String home=e.optString("strHomeTeam",""), away=e.optString("strAwayTeam","");
                String league=e.optString("league_ar","");
                String reason=fav.reason(league,e.optString("competition",e.optString("strLeague","")),home,away,Game.arabic(home),Game.arabic(away));
                int score=e.optInt("importance",0);
                if(score<=0 && reason.isEmpty())continue;
                Game game=new Game(league,home,away,e.optString("event_url",""),kickoff,score+(reason.isEmpty()?0:300));
                game.follow=reason;
                game.broadcaster=e.optString("station",e.optString("strTVStation",""));
                if("null".equals(game.broadcaster))game.broadcaster="";
                game.homeLogo=e.optString("homeLogo","");
                game.awayLogo=e.optString("awayLogo","");
                games.add(game);
            }
        } catch (Exception e) { Log.w("TvHomeSports", "Bad cached schedule", e); }
        games.sort(Comparator.comparingInt((Game game) -> game.importance).reversed()
                .thenComparingLong(game -> game.kickoff));
        return games;
    }

    static boolean hasData(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("last_success");
    }

}
