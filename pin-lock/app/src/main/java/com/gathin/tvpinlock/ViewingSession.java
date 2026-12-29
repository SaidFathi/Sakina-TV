package com.gathin.tvpinlock;

/** One grant belongs only to the foreground application in this screen-on session. */
final class ViewingSession {
    private String current="";
    private boolean granted;
    static boolean isEntry(boolean activity,boolean restricted,CharSequence className){
        if(activity)return true;
        if(!restricted)return false;
        String type=className==null?"":className.toString();
        return !(type.startsWith("android.widget.")||type.startsWith("android.view.")
                ||type.endsWith("Dialog")||type.endsWith("PopupWindow")||type.endsWith("Toast"));
    }
    static boolean newBoot(int previous,int boot,boolean broadcast){
        return previous!=boot && (previous>=0||broadcast);
    }
    String current(){return current;}
    boolean granted(){return granted;}
    void grant(){granted=!current.isEmpty();}
    void reset(){current="";granted=false;}
    boolean enter(String pkg,boolean activity){
        if(!activity||pkg.isEmpty()||pkg.equals(current))return false;
        current=pkg;
        granted=false;
        return true;
    }
}
