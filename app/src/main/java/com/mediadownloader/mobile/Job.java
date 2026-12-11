package com.mediadownloader.mobile;
import org.json.*;
import java.io.File;
import java.util.UUID;
final class Job {
    final String id,url,site; final boolean live; final int height; final long created;
    volatile String state="Queued",detail="Waiting",title="",file=""; volatile int progress=-1; volatile boolean stop=false;
    volatile Process process; volatile String processId; volatile long lastUpdate=0;
    Job(String url,boolean live,int height){this(UUID.randomUUID().toString(),url,live,height,System.currentTimeMillis());}
    Job(String id,String url,boolean live,int height,long created){this.id=id;this.url=url;this.site=Rules.site(url);this.live=live;this.height=height;this.created=created;}
    boolean busy(){return state.equals("Queued")||state.equals("Resolving")||state.equals("Downloading")||state.equals("Recording")||state.equals("Stopping");}
    JSONObject json() throws JSONException {return new JSONObject().put("id",id).put("url",url).put("live",live).put("height",height).put("created",created).put("state",state).put("detail",detail).put("title",title).put("file",file).put("progress",progress);}
    static Job read(JSONObject o)throws JSONException{Job j=new Job(o.getString("id"),o.getString("url"),o.optBoolean("live"),o.optInt("height"),o.optLong("created"));j.state=o.optString("state","Interrupted");j.detail=o.optString("detail");j.title=o.optString("title");j.file=o.optString("file");j.progress=o.optInt("progress",-1);if(j.busy()){j.state="Interrupted";j.detail="App stopped; check retained files";}return j;}
    File folder(android.content.Context c){return new File(Store.root(c),id);}
    File media(android.content.Context c){if(!file.isEmpty()){File f=new File(folder(c),new File(file).getName());if(f.isFile())return f;}File[] all=folder(c).listFiles(f->f.isFile()&&Rules.mediaFile(f.getName())&&f.length()>0);File best=null;if(all!=null)for(File f:all)if(best==null||f.length()>best.length())best=f;return best;}
}
