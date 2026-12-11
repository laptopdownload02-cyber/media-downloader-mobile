package com.mediadownloader.mobile;
import android.content.Context;
import android.os.Environment;
import java.io.*;
import java.util.*;
import org.json.*;
final class Store {
    static final ArrayList<Job> jobs=new ArrayList<>(); static boolean loaded=false;
    static File root(Context c){File base=c.getExternalFilesDir(Environment.DIRECTORY_MOVIES);return new File(base!=null?base:c.getFilesDir(),"Media Downloader");}
    static File cookies(Context c){return new File(c.getNoBackupFilesDir(),"cookies.txt");}
    static synchronized void load(Context c){if(loaded)return;loaded=true;try{JSONArray a=new JSONArray(c.getSharedPreferences("jobs",0).getString("data","[]"));for(int i=0;i<a.length();i++){try{jobs.add(Job.read(a.getJSONObject(i)));}catch(Exception ignored){}}}catch(Exception ignored){}save(c);}
    static synchronized void save(Context c){JSONArray a=new JSONArray();for(Job j:jobs)try{a.put(j.json());}catch(Exception ignored){}c.getSharedPreferences("jobs",0).edit().putString("data",a.toString()).apply();}
    static synchronized ArrayList<Job> snapshot(){return new ArrayList<>(jobs);}
    static synchronized Job find(String id){for(Job j:jobs)if(j.id.equals(id))return j;return null;}
    static synchronized void add(Context c,Job j){jobs.add(0,j);save(c);}
    static synchronized void remove(Context c,Job j){if(j.busy())return;jobs.remove(j);save(c);}
    static int limit(Context c){return Rules.parallel(c.getSharedPreferences("settings",0).getInt("parallel",3));}
    static int liveLimit(Context c){return Rules.parallel(c.getSharedPreferences("settings",0).getInt("live_parallel",3));}
    static final String[] SPEED_LABELS={"Unlimited","500 KB/s","1 MB/s","2 MB/s","5 MB/s",
        "10 MB/s","20 MB/s","50 MB/s","100 MB/s"};
    private static final String[] SPEED_VALUES={"","500K","1M","2M","5M","10M","20M","50M","100M"};
    static String speedLimit(Context context){
        var preferences=context.getSharedPreferences("settings",0);
        String key="speed_index";
        if(preferences.getBoolean("sched_on",false)){
            var now=java.time.LocalTime.now();
            var from=java.time.LocalTime.parse(preferences.getString("sched_from","23:00"));
            var until=java.time.LocalTime.parse(preferences.getString("sched_to","06:00"));
            if(from.isBefore(until)?!now.isBefore(from)&&now.isBefore(until):
                from.isAfter(until)&&(!now.isBefore(from)||now.isBefore(until)))key="sched_speed";
        }
        int index=preferences.getInt(key,0);
        return index>=0&&index<SPEED_VALUES.length?SPEED_VALUES[index]:"";
    }
    static void deleteTree(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)deleteTree(x);}f.delete();}
}
