package com.mediadownloader.mobile;
import android.app.Activity;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
public class PlayerActivity extends Activity {
    private android.media.MediaPlayer player;
    private boolean muted, fullScreen;
    private float speed=1f;
    private int clipStart=-1,clipEnd=-1;
    private VideoView video; private File media; private Button shot; private boolean ready=false,resumePlay=false;private int position=0;private final ExecutorService io=Executors.newSingleThreadExecutor();
    @Override public void onCreate(Bundle state){super.onCreate(state);Store.load(this);Job j=Store.find(getIntent().getStringExtra("id"));media=j==null?null:j.media(this);
        String selected=getIntent().getStringExtra("file");
        if(j!=null&&selected!=null)for(File candidate:j.mediaFiles(this)){
            if(candidate.getName().equals(selected)){media=candidate;break;}
        }
        final boolean audioOnly=j!=null&&j.kind.equals("audio");if(media==null||!media.isFile()){Toast.makeText(this,"Video not found",Toast.LENGTH_SHORT).show();finish();return;}
        LinearLayout root=Ui.column(this);root.setBackgroundColor(Ui.BG);setContentView(root);Ui.inset(this,root);LinearLayout bar=Ui.row(this);Ui.pad(this,bar,12);Button back=Ui.button(this,"Back",false);bar.addView(back);back.setOnClickListener(v->finish());TextView title=Ui.text(this,media.getName(),15,Ui.TEXT,true);title.setMaxLines(2);title.setPadding(Ui.dp(this,10),0,Ui.dp(this,10),0);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));video=new VideoView(this);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);frame.addView(video,p);MediaController mc=new MediaController(this);mc.setAnchorView(video);video.setMediaController(mc);video.setOnPreparedListener(mp->{player=mp;ready=true;shot.setEnabled(!audioOnly);if(position>0)video.seekTo(position);video.start();applyPlayback();});video.setOnErrorListener((mp,what,extra)->{ready=false;shot.setEnabled(false);Toast.makeText(this,"Device cannot play this file or recording is incomplete",Toast.LENGTH_LONG).show();return true;});
        LinearLayout actions=Ui.row(this);Ui.pad(this,actions,12);Button toggle=Ui.button(this,"Play / Pause",false);shot=Ui.button(this,"Snapshot",true);shot.setEnabled(false);Ui.weighted(this,actions,toggle);Ui.weighted(this,actions,shot);root.addView(actions);
        LinearLayout seek=Ui.row(this);
        addControl(seek,"−10 s",()->jump(-10000));
        addControl(seek,"+10 s",()->jump(10000));
        addControl(seek,"Speed",()->chooseSpeed());
        root.addView(seek);
        LinearLayout viewOptions=Ui.row(this);
        addControl(viewOptions,"Mute / unmute",()->{muted=!muted;applyPlayback();});
        addControl(viewOptions,"Fullscreen",()->{
            fullScreen=!fullScreen;
            bar.setVisibility(fullScreen?View.GONE:View.VISIBLE);
            if(Build.VERSION.SDK_INT>=30){
                android.view.WindowInsetsController controller=getWindow().getInsetsController();
                if(controller!=null){
                    int bars=WindowInsets.Type.systemBars();
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    if(fullScreen)controller.hide(bars);else controller.show(bars);
                }
            }else getWindow().getDecorView().setSystemUiVisibility(fullScreen?
                View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY:0);
        });
        root.addView(viewOptions);
        if(!audioOnly){
            LinearLayout clip=Ui.row(this);
            addControl(clip,"Mark start",()->{if(ready){clipStart=video.getCurrentPosition();message("Start "+Rules.clock(clipStart));}});
            addControl(clip,"Mark end",()->{if(ready){clipEnd=video.getCurrentPosition();message("End "+Rules.clock(clipEnd));}});
            addControl(clip,"Save clip",this::saveClip);
            root.addView(clip);
        }
        toggle.setOnClickListener(v->{if(ready){if(video.isPlaying())video.pause();else video.start();}});shot.setOnClickListener(v->snapshot());TextView path=Ui.text(this,"PNG → Downloads/Media Downloader/Screenshots",11,Ui.MUTED,false);Ui.pad(this,path,10);root.addView(path);if(state!=null)position=state.getInt("pos");video.setVideoPath(media.getAbsolutePath());}
    private void message(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}

    private void saveClip(){
        int start=clipStart,end=clipEnd;
        if(start<0||end<=start){message("Mark a start and a later end");return;}
        message("Saving clip…");
        io.execute(()->{
            try{
                MediaConversion.clip(getApplicationContext(),media,start,end);
                runOnUiThread(()->message("Clip saved in Downloads"));
            }catch(Exception error){runOnUiThread(()->message("Could not save this clip"));}
        });
    }

    private void addControl(LinearLayout row,String label,Runnable action){
        Button button=Ui.button(this,label,false);
        Ui.weighted(this,row,button);
        button.setOnClickListener(v->action.run());
    }

    private void jump(int milliseconds){
        if(ready)video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+milliseconds)));
    }

    private void chooseSpeed(){
        float[] speeds={.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] labels={"0.5×","0.75×","1×","1.25×","1.5×","1.75×","2×"};
        int selected=2;
        for(int i=0;i<speeds.length;i++)if(speed==speeds[i])selected=i;
        new android.app.AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(labels,selected,(dialog,index)->{
                speed=speeds[index];
                applyPlayback();
                dialog.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }

    private void applyPlayback(){
        if(!ready||player==null)return;
        boolean playing=video.isPlaying();
        try{
            player.setVolume(muted?0f:1f,muted?0f:1f);
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            if(!playing)player.pause();
        }catch(IllegalStateException | IllegalArgumentException ignored){}
    }

    private void snapshot(){if(!ready||!shot.isEnabled())return;int at=video.getCurrentPosition();shot.setEnabled(false);File f=media;io.execute(()->{Bitmap bmp=null;MediaMetadataRetriever r=new MediaMetadataRetriever();try{r.setDataSource(f.getAbsolutePath());bmp=r.getFrameAtTime(at*1000L,MediaMetadataRetriever.OPTION_CLOSEST);if(bmp==null)throw new IOException();String n=Rules.safeName(f.getName().replaceFirst("\\.[^.]+$",""))+" - "+Rules.clock(at)+"-"+System.currentTimeMillis()+".png";final Bitmap img=bmp;MediaFiles.save(getApplicationContext(),n,"image/png","Screenshots",out->{if(!img.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();});runOnUiThread(()->Toast.makeText(this,"Screenshot saved",Toast.LENGTH_SHORT).show());}catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Screenshot failed",Toast.LENGTH_SHORT).show());}finally{if(bmp!=null)bmp.recycle();try{r.release();}catch(Exception ignored){}runOnUiThread(()->{if(!isFinishing())shot.setEnabled(ready);});}});}
    @Override protected void onPause(){if(video!=null&&ready){position=video.getCurrentPosition();resumePlay=video.isPlaying();video.pause();}super.onPause();}
    @Override protected void onResume(){super.onResume();if(video!=null&&ready){video.seekTo(position);if(resumePlay)video.start();}}
    @Override protected void onSaveInstanceState(Bundle b){if(video!=null&&ready)b.putInt("pos",video.getCurrentPosition());super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(video!=null)video.stopPlayback();io.shutdown();super.onDestroy();}
}
