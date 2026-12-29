package com.gathin.tvhome;

import java.util.*;
import java.text.Normalizer;

/** Labels are separate from the stable provider IDs saved on the TV. */
final class FootballFollows {
    static final String[][] LEAGUES={
        {"egy","الدوري المصري","Egyptian Premier League"},{"qat","الدوري القطري","Qatar Stars League"},
        {"eng","الدوري الإنجليزي","English Premier League"},{"esp","الدوري الإسباني","LALIGA"},
        {"ita","الدوري الإيطالي","Italian Serie A"},{"ger","الدوري الألماني","German Bundesliga"},
        {"fra","الدوري الفرنسي","French Ligue 1"},{"ksa","الدوري السعودي","Saudi Pro League"},
        {"uefa","دوري أبطال أوروبا","UEFA Champions League"},{"caf","دوري أبطال أفريقيا","CAF Champions League"},
        {"confed","كأس الكونفدرالية الأفريقية","CAF Confederation Cup"},{"asia","دوري أبطال آسيا","AFC Champions League"},
        {"world","كأس العالم","FIFA World Cup"},{"mls","الدوري الأمريكي","MLS"},
        {"tur","الدوري التركي","Turkish Super Lig"},{"por","الدوري البرتغالي","Liga Portugal"},
        {"uel","الدوري الأوروبي","UEFA Europa League"},{"afcon","كأس الأمم الأفريقية","Africa Cup of Nations"}
    };
    static final String[][] CLUBS={
        {"ahly","الأهلي","Al Ahly","Al Ahly SC"},{"zam","الزمالك","Zamalek","Zamalek SC"},
        {"pyr","بيراميدز","Pyramids FC","Pyramids"},{"sadd","السد","Al Sadd","Al Sadd SC"},
        {"duh","الدحيل","Al Duhail","Al Duhail SC"},{"ray","الريان","Al Rayyan","Al Rayyan SC"},
        {"hilal","الهلال","Al Hilal","Al Hilal SFC"},{"nasr","النصر","Al Nassr","Al Nassr FC"},
        {"itti","الاتحاد","Al Ittihad"},{"real","ريال مدريد","Real Madrid"},
        {"barca","برشلونة","Barcelona","FC Barcelona"},{"liv","ليفربول","Liverpool"},
        {"city","مانشستر سيتي","Manchester City"},{"utd","مانشستر يونايتد","Manchester United"},
        {"ars","أرسنال","Arsenal"},{"che","تشيلسي","Chelsea"},{"psg","باريس سان جيرمان","Paris Saint-Germain"},
        {"bay","بايرن ميونخ","Bayern Munich"},{"juv","يوفنتوس","Juventus"},{"milan","ميلان","AC Milan"},
        {"inter","إنتر ميلان","Internazionale","Inter Milan"},{"mia","إنتر ميامي","Inter Miami CF"}
    };
    static final String[][] PLAYERS={
        {"173896","محمد صلاح"},{"303745","عمر مرموش"},{"45843","ليونيل ميسي"},{"22774","كريستيانو رونالدو"},
        {"231388","كيليان مبابي"},{"253989","إيرلينغ هالاند"},{"362150","لامين يامال"},{"252107","فينيسيوس جونيور"},
        {"291281","جود بيلينغهام"},{"240233","أشرف حكيمي"},{"163940","رياض محرز"},{"142200","هاري كين"},
        {"280555","بوكايو ساكا"},{"250465","بيدري"},{"149945","سون هيونغ مين"}
    };
    static final String[][][] GROUPS={LEAGUES,CLUBS,PLAYERS};
    static final String[] HEADINGS={"الدوريات والبطولات","الأندية","اللاعبون"};
    static String normalize(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
            .replaceAll("[\\p{M}ـ]","").replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    static Set<String> extras(String value){
        Set<String> out=new LinkedHashSet<>();
        for(String tag:value.split("[,،\\n]")){
            String key=normalize(tag);
            if(key.length()>=2 && key.length()<=64)out.add(key);
            if(out.size()>=20)break;
        }
        return out;
    }
    private final Map<String,String> leagues=new LinkedHashMap<>(),clubs=new HashMap<>(),players=new HashMap<>();
    FootballFollows(Set<String> selected,String extraLeagues,String extraClubs,Map<String,String> playerTeams){
        for(String[] row:LEAGUES)if(selected.contains(row[0]))add(leagues,row);
        for(String[] row:CLUBS)if(selected.contains(row[0]))add(clubs,row);
        for(String s:extras(extraLeagues))leagues.put(s,s);
        for(String s:extras(extraClubs))clubs.put(s,s);
        for(String[] row:PLAYERS)if(selected.contains(row[0])){
            String team=playerTeams.get(row[0]);
            if(team!=null&&!team.isEmpty())players.merge(normalize(team),row[1],(a,b)->a+"، "+b);
        }
    }
    private static void add(Map<String,String> out,String[] row){
        for(int i=1;i<row.length;i++)out.put(normalize(row[i]),row[1]);
    }
    String reason(String league,String original,String home,String away,String homeAr,String awayAr){
        if(players.isEmpty()&&clubs.isEmpty()&&leagues.isEmpty())return "";
        String[] teams={normalize(home),normalize(away),normalize(homeAr),normalize(awayAr)};
        Set<String> names=new LinkedHashSet<>();
        for(String team:teams)if(players.containsKey(team))names.add(players.get(team));
        if(!names.isEmpty())return "فريق "+String.join("، ",names);
        for(String team:teams)if(clubs.containsKey(team))return clubs.get(team);
        String label=normalize(league), raw=normalize(original.split(",",2)[0]);
        if(leagues.containsKey(label))return leagues.get(label);
        if(leagues.containsKey(raw))return leagues.get(raw);
        return "";
    }
}
