package com.mediadownloader.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.lang.Process;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

public class DownloadService extends Service {
    private static final int NOTIFY=10;
    private static final String CHANNEL="recordings";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService workers=Executors.newFixedThreadPool(12);
    private final ExecutorService stopper=Executors.newSingleThreadExecutor();
    private final Set<String> active=new HashSet<>();
    private PowerManager.WakeLock wake; private boolean shuttingDown=false;
    private static final Object ENGINE_LOCK=new Object();
    private static boolean downloaderInitialized;
    private static boolean ffmpegInitialized;
    @Override public void onCreate(){super.onCreate();Store.load(this);NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Downloads and recordings",NotificationManager.IMPORTANCE_LOW));wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MediaDownloader:recording");wake.setReferenceCounted(false);}
    @Override public IBinder onBind(Intent intent){return null;}
    static void kick(Context c){c.startForegroundService(new Intent(c,DownloadService.class).setAction("queue"));}
    static void cancel(Context c,String id){c.startService(new Intent(c,DownloadService.class).setAction("stop").putExtra("id",id));}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(shuttingDown){stopSelf();return START_NOT_STICKY;}
        startForeground(NOTIFY,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        if(i!=null&&"stop".equals(i.getAction())){Job j=Store.find(i.getStringExtra("id"));if(j!=null)stop(j);}
        if(i!=null&&"stop_all".equals(i.getAction()))for(Job j:Store.snapshot())if(j.busy())stop(j);
        pump();return START_NOT_STICKY;
    }
    private Notification notification(){
        int queued=0;for(Job j:Store.snapshot())if(j.state.equals("Queued"))queued++;
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,DownloadService.class).setAction("stop_all"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Media Downloader").setContentText(active.size()+" active  |  "+queued+" queued").setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"Stop all",stop).build()).build();
    }
    private void notifyStatus(){getSystemService(NotificationManager.class).notify(NOTIFY,notification());}
    private void pump(){
        if(shuttingDown)return;
        ArrayList<Job> list=Store.snapshot();Collections.reverse(list);
        int liveActive=0,regularActive=0;for(String id:active){Job running=Store.find(id);if(running!=null&&running.live)liveActive++;else regularActive++;}
        for(Job j:list){if(!j.state.equals("Queued"))continue;if(j.live?liveActive>=Store.liveLimit(this):regularActive>=Store.limit(this))continue;active.add(j.id);if(j.live)liveActive++;else regularActive++;j.state="Resolving";j.detail="Preparing media";workers.execute(()->run(j));}
        Store.save(this);
        if(active.isEmpty()){if(wake.isHeld())wake.release();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
        else {if(!wake.isHeld())wake.acquire(6L*60*60*1000);notifyStatus();}
    }
    private void stop(Job j){
        if(!j.busy())return;j.stop=true;
        if(j.state.equals("Queued")){j.state="Stopped";j.detail="Removed from queue";Store.save(this);return;}
        j.state="Stopping";j.detail="Finishing recording";Store.save(this);
        try{stopper.execute(()->requestStop(j));}catch(RejectedExecutionException ignored){}
    }
    private void requestStop(Job j){
        // Resolver/initialization can still be running. Never start a new download after stop.
        for(int attempt=0;attempt<30;attempt++){
            Process p=j.process;if(p!=null){if(j.kind.equals("image")){p.destroy();return;}try{p.getOutputStream().write("q\n".getBytes(StandardCharsets.US_ASCII));p.getOutputStream().flush();if(!p.waitFor(5,TimeUnit.SECONDS)){p.destroy();if(!p.waitFor(2,TimeUnit.SECONDS))p.destroyForcibly();}}catch(Exception e){p.destroy();}return;}
            String pid=j.processId;
            if(pid!=null){try{if(YoutubeDL.getInstance().destroyProcessById(pid))return;}catch(Exception ignored){}}
            if(!j.busy())return;try{Thread.sleep(200);}catch(InterruptedException e){return;}
        }
    }
    static void initDownloader(Context context) throws Exception {
        synchronized(ENGINE_LOCK){
            if(!downloaderInitialized){
                YoutubeDL.getInstance().init(context.getApplicationContext());
                downloaderInitialized=true;
            }
        }
    }
    static void initEngine(Context context) throws Exception {
        initDownloader(context);
        synchronized(ENGINE_LOCK){
            if(!ffmpegInitialized){
                FFmpeg.getInstance().init(context.getApplicationContext());
                ffmpegInitialized=true;
            }
        }
    }
    private Resolver.Result resolve(Job job) throws Exception {
        int choice=getSharedPreferences("settings",0).getInt("live_wait",0);
        long start=SystemClock.elapsedRealtime();
        long deadline=switch(choice){
            case 1 -> start+600_000L;
            case 2 -> start+3_600_000L;
            case 3 -> Long.MAX_VALUE;
            default -> 0L;
        };
        do {
            try {
                return Resolver.resolve(job.url,job.live);
            } catch(Resolver.Offline offline) {
                if(SystemClock.elapsedRealtime()>=deadline)throw offline;
                job.detail="Waiting for live to start";
                long nextCheck=Math.min(deadline,SystemClock.elapsedRealtime()+30_000L);
                while(!job.stop&&SystemClock.elapsedRealtime()<nextCheck)Thread.sleep(250);
            }
        }while(!job.stop);
        return null;
    }

    private void run(Job j){
        String failure=null;boolean ok=false;File cookieCopy=null;
        try{
            if(!j.folder(this).mkdirs()&&!j.folder(this).isDirectory())throw new IOException("Cannot create recording folder");
            if(j.stop)return;
            if(j.kind.equals("image")){
                j.state="Downloading";
                ok=GalleryDownload.run(this,j);
                return;
            }
            initEngine(this);if(j.stop)return;
            Resolver.Result r=resolve(j);if(j.stop||r==null)return;
            var preferences=getSharedPreferences("settings",0);
            String speedLimit=Store.speedLimit(this);
            j.title=Rules.safeName(r.title());j.detail="Starting "+j.site; j.state=j.live?"Recording":"Downloading";
            if(j.title.isEmpty())j.title="Video";
            String hls=null;
            if(j.live&&speedLimit.isEmpty()&&preferences.getBoolean("direct_live",true)&&Rules.hls(r.url()))try{hls=Resolver.simpleHls(r.url(),r.referer(),j.height);}catch(Resolver.Denied e){throw e;}catch(Exception ignored){}
            if(j.stop)return;
            if(hls!=null){recordDirect(j,hls,r.referer());ok=true;}
            else{
                YoutubeDLRequest q=new YoutubeDLRequest(r.url());
                if(!j.playlist)q.addOption("--no-playlist");q.addOption("--no-mtime");q.addOption("--newline");q.addOption("--socket-timeout",30);q.addOption("--retries",10);q.addOption("--fragment-retries",15);q.addOption("--concurrent-fragments",getSharedPreferences("settings",0).getInt("fragments",1));q.addOption("--restrict-filenames");q.addOption("--trim-filenames",120);
                if(!speedLimit.isEmpty())q.addOption("--limit-rate",speedLimit);
                if(!j.live&&j.site.equals("YouTube")&&preferences.getBoolean("sponsorblock",false))
                    q.addOption("--sponsorblock-remove","sponsor,selfpromo");

                if(j.kind.equals("audio")&&!j.live){q.addOption("-x");q.addOption("--audio-format","mp3");q.addOption("-f","ba/b");}
                else q.addOption("-f",Rules.format(j.height,j.live));
                if(j.subtitles&&!j.live){q.addOption("--write-subs");q.addOption("--write-auto-subs");q.addOption("--sub-langs","all,-live_chat");q.addOption("--sub-format","vtt/best");}
                q.addOption("-o",new File(j.folder(this),j.playlist?"%(playlist_index)03d - %(title)s [%(id)s].%(ext)s":"%(title)s.%(ext)s").getAbsolutePath());
                if(!j.live&&j.kind.equals("video"))q.addOption("--merge-output-format","mp4");else if(j.live){q.addOption("--hls-use-mpegts");q.addOption("--no-part");}
                if(r.referer()!=null)q.addOption("--referer",r.referer());
                File original=Store.cookies(this);if(original.isFile()){
                    cookieCopy=new File(getCacheDir(),j.id+".cookies");Files.copy(original.toPath(),cookieCopy.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);q.addOption("--cookies",cookieCopy.getAbsolutePath());
                }
                if(j.stop)return;j.processId=j.id;
                // Callback stores only numeric progress, not signed URLs, tokens or full logs.
                YoutubeDL.getInstance().execute(q,j.id,(progress,eta,line)->{
                    if(!j.stop&&SystemClock.elapsedRealtime()-j.lastUpdate>750){j.lastUpdate=SystemClock.elapsedRealtime();j.progress=progress>=0?Math.min(100,Math.round(progress)):-1;j.detail=j.live?"Recording live":(j.progress>=0?j.progress+"% downloaded":"Downloading");}
                    return kotlin.Unit.INSTANCE;
                });ok=true;
            }
            if(ok&&!j.stop&&!j.live&&!j.playlist&&j.kind.equals("video")){
                File media=j.media(this);
                if(media!=null)postProcess(j,media);
            }
        }catch(Exception e){if(e instanceof Resolver.Denied)failure=e.getMessage();else if(e instanceof IOException&&e.getMessage()!=null&&!e.getMessage().contains("http")&&!e.getMessage().contains("/"))failure=e.getMessage();else failure=e.getClass().getSimpleName()+": download engine failed; check link, quality or cookie";}
        finally{
            if(cookieCopy!=null)cookieCopy.delete();j.processId=null;j.process=null;
            final boolean success=ok;final String error=failure;
            main.post(()->finish(j,success,error));
        }
    }
    private void postProcess(Job job,File media){
        var prefs=getSharedPreferences("settings",0);
        if(prefs.getBoolean("auto_shots",false)){
            job.detail="Saving automatic screenshots";
            try{
                int count=Math.max(1,Math.min(10,prefs.getInt("shots_n",10)));
                VideoSnapshots.saveSeries(this,media,job.id,count);
            }catch(Exception ignored){
                // Keep the downloaded video if a frame cannot be exported.
            }
        }
        var presets=MediaConversion.Preset.values();
        int selection=prefs.getInt("auto_convert",0);
        if(!job.stop&&selection>0&&selection<=presets.length){
            job.detail="Converting a copy";
            try{MediaConversion.export(this,media,presets[selection-1]);}
            catch(Exception ignored){job.postProcessWarning="Conversion failed";}
        }
    }

    private void recordDirect(Job j,String url,String ref) throws Exception {
        File out=new File(j.folder(this),Rules.safeName(j.title)+".mp4");
        File base=new File(getNoBackupFilesDir(),"youtubedl-android/packages");File bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so");
        ArrayList<String> args=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-loglevel","error","-nostats","-progress","pipe:1","-rw_timeout","40000000","-user_agent",Resolver.UA));
        if(ref!=null)Collections.addAll(args,"-referer",ref);
        Collections.addAll(args,"-i",url,"-map","0:v:0","-map","0:a:0?","-c","copy","-movflags","+frag_keyframe+empty_moov+default_base_moof","-n",out.getAbsolutePath());
        ProcessBuilder pb=new ProcessBuilder(args).redirectErrorStream(true);pb.environment().put("LD_LIBRARY_PATH",new File(base,"python/usr/lib").getAbsolutePath()+":"+new File(base,"ffmpeg/usr/lib").getAbsolutePath());pb.environment().put("SSL_CERT_FILE",new File(base,"python/usr/etc/tls/cert.pem").getAbsolutePath());
        Process p=pb.start();j.process=p;if(j.stop)try{p.getOutputStream().write("q\n".getBytes(StandardCharsets.US_ASCII));p.getOutputStream().flush();}catch(Exception ignored){}
        try(BufferedReader read=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=read.readLine())!=null){if(!j.stop&&line.startsWith("out_time="))j.detail="Recording  "+line.substring(9);}}
        int rc=p.waitFor();if(rc!=0&&!j.stop)throw new IOException("FFmpeg recording failed");
    }
    private void finish(Job j,boolean success,String error){
        active.remove(j.id);File f=j.media(this);if(f!=null)j.file=f.getName();
        if(j.stop){j.state=f!=null?"Stopped":"Canceled";j.detail=f!=null?"Retained recording; verify playback":"No media saved";}
        else if(success&&f!=null){j.state="Done";j.progress=100;j.detail=j.postProcessWarning.isEmpty()?"Saved":"Saved · "+j.postProcessWarning;}
        else{j.state="Error";j.detail=error!=null?error:"No media file produced";}
        Store.save(this);pump();
    }
    @Override public void onTimeout(int startId,int fgsType){shuttingDown=true;for(Job j:Store.snapshot())if(j.busy())stop(j);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onDestroy(){shuttingDown=true;for(Job j:Store.snapshot())if(j.busy())stop(j);if(wake!=null&&wake.isHeld())wake.release();workers.shutdown();stopper.shutdown();super.onDestroy();}
}
