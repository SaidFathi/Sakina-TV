package com.gathin.tvhome;

import java.util.Locale;

/** MP3Quran station slugs and matching complete recitations. */
final class QuranRadio {
    private QuranRadio(){}
    private static final String[][] STATIONS={
        {"محمود خليل الحصري","mahmoud_khalil_alhussary","mahmoud-husary/r1/"},
        {"محمد صديق المنشاوي","mohammed_siddiq_alminshawi","muhammad-minshawi/r1/"},
        {"مشاري العفاسي","mishary_alafasi","mishary-alafasy/r1/"},
        {"عبدالباسط عبدالصمد","abdulbasit_abdulsamad","abdulbasit-abdulsamad/r3/"},
        {"مصطفى إسماعيل","mustafa_ismail","mustafa-ismail/r1/"},
        {"محمود علي البنا","mahmoud_ali__albanna","mahmoud-banna/r1/"},
        {"محمد الطبلاوي","mohammad_altablaway","muhammad-tablawi/r1/"},
        {"ياسر الدوسري","yasser_aldosari","yasser-dosari/r1/"},
        {"ماهر المعيقلي","maher","maher-muaiqly/r1/"},
        {"عبدالرحمن السديس","abdulrahman_alsudaes","abdulrahman-sudais/r1/"},
        {"سعود الشريم","saud_alshuraim","saud-shuraim/r1/"},
        {"سعد الغامدي","saad_alghamdi","saad-ghamdi/r1/"},
        {"علي بن عبدالرحمن الحذيفي","ali_alhuthaifi","ali-hudhaifi/r1/"},
        {"ناصر القطامي","nasser_alqatami","nasser-qatami/r1/"},
        {"إدريس أبكر","idrees_abkr","idrees-abkar/r1/"},
        {"شيخ أبو بكر الشاطري","shaik_abu_bakr_al_shatri","abubakr-shatri/r1/"},
        {"فارس عباد","fares_abbad","fares-abbad/r1/"},
        {"عبدالله عواد الجهني","abdullah_aljohany","abdullah-juhani/r1/"},
        {"علي جابر","ali_jaber","ali-jaber/r1/"},
        {"إبراهيم الأخضر","ibrahim_alakdar","ibrahim-akhdar/r1/"},
        {"عبدالله بصفر","abdullah_basfer","abdullah-basfar/r1/"},
        {"صلاح البدير","salah_albudair","salah-budair/r1/"},
        {"عبدالمحسن القاسم","abdulmohsen_alqasim","abdulmohsen-qasim/r1/"},
        {"عبدالباسط عبدالصمد · مجوّد","abdulbasit_abdulsamad_mojawwad","abdulbasit-abdulsamad/r1/"},
        {"محمد صديق المنشاوي · مجوّد","mohammed_siddiq_alminshawi_mojawwad","muhammad-minshawi/r2/"},
        {"محمود خليل الحصري · مجوّد","mahmoud_khalil_alhussary_mojawwad","mahmoud-husary/r2/"},
        {"محمود علي البنا · مجوّد","mahmoud_ali__albanna_mojawwad","mahmoud-banna/r2/"},
    };
    static int size(){return STATIONS.length;}
    static String name(int index){return STATIONS[index][0];}
    static String url(int index,int surah){
        if(surah==0)return "https://backup.qurango.net/radio/"+STATIONS[index][1];
        if(surah<1||surah>114)throw new IllegalArgumentException();
        return "https://cdn.mp3quran.net/audio/"+STATIONS[index][2]+String.format(Locale.ROOT,"%03d.mp3",surah);
    }
}
