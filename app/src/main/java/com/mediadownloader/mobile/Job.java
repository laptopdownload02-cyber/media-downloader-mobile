package com.mediadownloader.mobile;
import org.json.*;
import java.io.File;
import java.util.UUID;
final class Job {
    final String id,url,site; final boolean live; final int height; final long created;
    final String kind; final boolean playlist, subtitles;
    volatile String state="Queued",detail="Waiting",title="",file=""; volatile int progress=-1; volatile boolean stop=false;
    String note = "";
    String postProcessWarning = "";
    boolean pinned;
    volatile Process process; volatile String processId; volatile long lastUpdate=0;
    Job(String url,boolean live,int height){this(url,live,height,"video",false,false);}
    Job(String url,boolean live,int height,String kind,boolean playlist,boolean subtitles){this(UUID.randomUUID().toString(),url,live,height,System.currentTimeMillis(),kind,playlist,subtitles);}
    Job(String id,String url,boolean live,int height,long created){this(id,url,live,height,created,"video",false,false);}
    Job(String id,String url,boolean live,int height,long created,String kind,boolean playlist,boolean subtitles){this.id=id;this.url=url;this.site=Rules.site(url);this.live=live;this.height=height;this.created=created;this.kind=kind;this.playlist=playlist;this.subtitles=subtitles;}
    boolean busy(){return state.equals("Queued")||state.equals("Resolving")||state.equals("Downloading")||state.equals("Recording")||state.equals("Stopping");}
    JSONObject json() throws JSONException {return new JSONObject().put("id",id).put("url",url).put("live",live).put("height",height).put("created",created).put("kind",kind).put("playlist",playlist).put("subtitles",subtitles).put("state",state).put("detail",detail).put("title",title).put("file",file).put("progress",progress).put("note",note).put("pinned",pinned);}
    static Job read(JSONObject o)throws JSONException{Job j=new Job(o.getString("id"),o.getString("url"),o.optBoolean("live"),o.optInt("height"),o.optLong("created"),o.optString("kind","video"),o.optBoolean("playlist"),o.optBoolean("subtitles"));j.state=o.optString("state","Interrupted");j.detail=o.optString("detail");j.title=o.optString("title");j.file=o.optString("file");j.progress=o.optInt("progress",-1);j.note=o.optString("note");j.pinned=o.optBoolean("pinned");if(j.busy()&&!j.state.equals("Queued")){j.state="Interrupted";j.detail="App stopped; check retained files";}return j;}
    File folder(android.content.Context c){return new File(Store.root(c),id);}
    File[] mediaFiles(android.content.Context c){
        File[] all=folder(c).listFiles(f->f.isFile()&&(kind.equals("image")?Rules.imageFile(f.getName()):Rules.mediaFile(f.getName()))&&f.length()>0);
        if(all==null)return new File[0];
        java.util.Arrays.sort(all,java.util.Comparator.comparing(File::getName));
        return all;
    }
    File media(android.content.Context c){if(!file.isEmpty()){File f=new File(folder(c),new File(file).getName());if(f.isFile())return f;}File best=null;for(File f:mediaFiles(c))if(best==null||f.length()>best.length())best=f;return best;}
}
