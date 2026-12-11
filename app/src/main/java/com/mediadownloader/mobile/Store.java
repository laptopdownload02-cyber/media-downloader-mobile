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
    static void deleteTree(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)deleteTree(x);}f.delete();}
}
