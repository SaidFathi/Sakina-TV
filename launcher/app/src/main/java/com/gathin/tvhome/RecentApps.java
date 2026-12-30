package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

final class RecentApps {
    private static final int GOLD=0xffefc47c, INK=0xff0d1c22;
    private final Activity a;
    private final PackageManager pm;
    private final Dialog dialog;
    private final LinearLayout column;
    private RecentApps(Activity activity){
        a=activity;
        pm=a.getPackageManager();
        dialog=new Dialog(a,android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        column=new LinearLayout(a);
    }
    static void show(Activity a){new RecentApps(a).open();}
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(10));return d;
    }
    private TextView text(String label,int size,int color){
        TextView t=new TextView(a);t.setText(label);t.setTextSize(size);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);return t;
    }
    private TextView action(String title,Runnable run){
        TextView t=text(title,14,Color.WHITE);
        t.setFocusable(true);t.setGravity(Gravity.CENTER);t.setBackground(bg(0xff304047));
        t.setOnFocusChangeListener((v,f)->{t.setBackground(bg(f?GOLD:0xff304047));t.setTextColor(f?INK:Color.WHITE);});
        t.setOnClickListener(v->{
            try{run.run();dialog.dismiss();}
            catch(RuntimeException e){Toast.makeText(a,"تعذّر فتح التطبيق أو إعداداته",Toast.LENGTH_SHORT).show();}
        });
        return t;
    }
    private void open(){
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        column.setPadding(dp(20),dp(14),dp(20),dp(16));column.setBackground(bg(INK));
        column.addView(text("التطبيقات الأخيرة",22,GOLD));
        column.addView(text("سجل الفتح في سكينة  •  للإغلاق اختر «فرض الإيقاف» من معلومات التطبيق",13,0xffcadad9),-1,dp(36));
        ScrollView scroll=new ScrollView(a);
        LinearLayout rows=new LinearLayout(a);rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);column.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Map<String,Long> times=new HashMap<>();
        for(Map.Entry<String,?> item:a.getSharedPreferences("last_opened",0).getAll().entrySet())
            if(item.getValue() instanceof Long) times.put(item.getKey(),(Long)item.getValue());
        List<String> apps=new ArrayList<>(times.keySet());
        apps.sort((x,y)->Long.compare(times.get(y),times.get(x)));
        TextView first=null;
        for(String pkg:apps){
            if(pkg.equals(a.getPackageName())||ShowcaseHome.hidden(pkg))continue;
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,0);
                if(!info.enabled||(info.flags&ApplicationInfo.FLAG_STOPPED)!=0)continue;
                Intent tv=pm.getLeanbackLaunchIntentForPackage(pkg);
                Intent launch=tv==null?pm.getLaunchIntentForPackage(pkg):tv;
                if(launch==null)continue;
                LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(bg(0xff182c33));row.setPadding(dp(10),0,dp(10),0);
                ImageView icon=new ImageView(a);icon.setImageDrawable(info.loadIcon(pm));
                row.addView(icon,dp(40),dp(40));
                LinearLayout label=new LinearLayout(a);label.setOrientation(LinearLayout.VERTICAL);
                label.setPadding(dp(14),0,dp(14),0);
                TextView name=text(info.loadLabel(pm).toString(),16,Color.WHITE);
                name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.addView(name);label.addView(text(LastOpened.describe(a,times.get(pkg)),12,0xffadc5c7));
                row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                TextView resume=action("استعادة",()->{
                    a.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    LastOpened.record(a,pkg);
                });
                row.addView(resume,dp(94),dp(38));
                if(first==null)first=resume;
                row.addView(new Space(a),dp(9),1);
                row.addView(action("إغلاق",()->a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package",pkg,null)))),dp(80),dp(38));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(62));lp.bottomMargin=dp(6);
                rows.addView(row,lp);
                if(rows.getChildCount()==12)break;
            }catch(PackageManager.NameNotFoundException|SecurityException ignored){}
        }
        if(first==null){
            rows.addView(text("افتح تطبيقًا من سكينة ليظهر هنا.",16,Color.WHITE),-1,dp(70));
            first=action("رجوع",dialog::dismiss);rows.addView(first,dp(100),dp(40));
        }
        FrameLayout shade=new FrameLayout(a);shade.setBackgroundColor(0xb0000000);
        android.util.DisplayMetrics m=a.getResources().getDisplayMetrics();
        shade.addView(column,new FrameLayout.LayoutParams(Math.min(dp(608),m.widthPixels*9/10),
            Math.min(dp(428),m.heightPixels*85/100),Gravity.CENTER));
        dialog.setContentView(shade);dialog.show();first.requestFocus();
    }
}
