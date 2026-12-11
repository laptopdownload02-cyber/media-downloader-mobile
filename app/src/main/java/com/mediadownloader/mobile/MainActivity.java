package com.mediadownloader.mobile;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private LinearLayout list; private EditText urls; private Spinner quality; private Switch live; private TextView summary,cookieStatus; private Button downloadsTab,libraryTab;
    private boolean library=false,visible=false; private String fingerprint="";
    private final Runnable refresh=new Runnable(){public void run(){if(!visible)return;render(false);handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle state){super.onCreate(state);Store.load(this);build();applyShare(getIntent());}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);applyShare(i);}
    private void applyShare(Intent i){if(i!=null&&Intent.ACTION_SEND.equals(i.getAction())){String link=Rules.sharedUrl(i.getStringExtra(Intent.EXTRA_TEXT));if(!link.isEmpty())try{link=Rules.url(link);urls.setText(link);live.setChecked(link.contains("/live/")||Rules.site(link).equals("SHOWROOM"));}catch(IllegalArgumentException ignored){}}}
    private void build(){
        LinearLayout root=Ui.column(this);root.setBackgroundColor(Ui.BG);setContentView(root);Ui.inset(this,root);
        LinearLayout header=Ui.row(this);Ui.pad(this,header,16);ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.logo);header.addView(icon,new LinearLayout.LayoutParams(Ui.dp(this,42),Ui.dp(this,42)));LinearLayout labels=Ui.column(this);labels.setPadding(Ui.dp(this,10),0,0,0);labels.addView(Ui.text(this,"Media Downloader",21,Ui.TEXT,true));labels.addView(Ui.text(this,"MOBILE  /  0.1.0 ALPHA",11,Ui.MUTED,false));header.addView(labels,new LinearLayout.LayoutParams(0,-2,1));Button settings=Ui.button(this,"Settings",false);header.addView(settings);settings.setOnClickListener(v->settings());root.addView(header);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=Ui.column(this);content.setPadding(Ui.dp(this,14),0,Ui.dp(this,14),Ui.dp(this,20));scroll.addView(content);
        LinearLayout card=Ui.column(this);Ui.pad(this,card,14);card.setBackground(Ui.shape(Ui.PANEL,15,this));content.addView(card);card.addView(Ui.text(this,"New download",18,Ui.TEXT,true));Ui.gap(this,card,6);card.addView(Ui.text(this,"Paste one HTTPS link per line",12,Ui.MUTED,false));
        urls=new EditText(this);urls.setHint("https://...");urls.setTextColor(Ui.TEXT);urls.setHintTextColor(Ui.MUTED);urls.setTextSize(14);urls.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_VARIATION_URI);urls.setMinLines(2);urls.setMaxLines(5);card.addView(urls,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout controls=Ui.row(this);live=new Switch(this);live.setText("Live recording");live.setTextColor(Ui.TEXT);controls.addView(live,new LinearLayout.LayoutParams(0,-2,1));quality=new Spinner(this);ArrayAdapter<String> qa=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Best quality","1080p","720p","480p","360p"});qa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);quality.setAdapter(qa);quality.setSelection(0);controls.addView(quality,new LinearLayout.LayoutParams(-2,-2));card.addView(controls);Ui.gap(this,card,10);
        LinearLayout actions=Ui.row(this);Button paste=Ui.button(this,"Paste",false);Button add=Ui.button(this,"Start download",true);Ui.weighted(this,actions,paste);Ui.weighted(this,actions,add);card.addView(actions);
        paste.setOnClickListener(v->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb.hasPrimaryClip()){CharSequence t=cb.getPrimaryClip().getItemAt(0).coerceToText(this);urls.setText(t);}});add.setOnClickListener(v->enqueue());
        Ui.gap(this,content,14);summary=Ui.text(this,"",14,Ui.MUTED,true);content.addView(summary);Ui.gap(this,content,8);
        LinearLayout tabs=Ui.row(this);downloadsTab=Ui.button(this,"Queue / History",true);libraryTab=Ui.button(this,"Library",false);Ui.weighted(this,tabs,downloadsTab);Ui.weighted(this,tabs,libraryTab);content.addView(tabs);downloadsTab.setOnClickListener(v->{library=false;render(true);});libraryTab.setOnClickListener(v->{library=true;render(true);});
        Ui.gap(this,content,10);list=Ui.column(this);content.addView(list);Ui.gap(this,content,10);content.addView(Ui.text(this,"Android preview · Public video & live · Chat capture not included yet",11,Ui.MUTED,false));render(true);
    }
    private void enqueue(){
        String[] lines=urls.getText().toString().split("\\r?\\n");ArrayList<String> links=new ArrayList<>();
        try{for(String line:lines){if(line.trim().isEmpty())continue;String link=Rules.url(line);if(!links.contains(link))links.add(link);}if(links.isEmpty())throw new IllegalArgumentException("Paste a video or live link");if(links.size()>20)throw new IllegalArgumentException("Maximum 20 links per batch");}catch(Exception e){toast(e.getMessage());return;}
        int[] heights={0,1080,720,480,360};int count=0;
        for(String link:links){boolean duplicate=false;for(Job j:Store.snapshot())if(j.busy()&&j.url.equals(link)){duplicate=true;break;}if(duplicate)continue;Store.add(this,new Job(link,live.isChecked(),heights[quality.getSelectedItemPosition()]));count++;}
        if(count==0){toast("Already in queue");return;}
        try{DownloadService.kick(this);urls.setText("");library=false;render(true);toast(count+" added");}catch(Exception e){for(Job j:Store.snapshot())if(j.state.equals("Queued")){j.state="Interrupted";j.detail="Unable to start foreground service";}Store.save(this);render(true);toast("Cannot start background service");}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4);
    }
    private void render(boolean force){
        ArrayList<Job> jobs=Store.snapshot();int active=0,queued=0,done=0;StringBuilder signature=new StringBuilder().append(library);
        for(Job j:jobs){if(j.state.equals("Queued"))queued++;else if(j.busy())active++;if(j.state.equals("Done"))done++;signature.append(j.id).append(j.state).append(j.progress).append(j.detail).append(j.title).append(j.file);}
        summary.setText(active+" active  •  "+queued+" queued  •  "+done+" done  |  Limit "+Store.limit(this));
        if(!force&&signature.toString().equals(fingerprint))return;fingerprint=signature.toString();
        downloadsTab.setBackground(Ui.shape(library?0xff28364e:Ui.ACCENT,10,this));downloadsTab.setTextColor(library?Ui.TEXT:Ui.BG);libraryTab.setBackground(Ui.shape(library?Ui.ACCENT:0xff28364e,10,this));libraryTab.setTextColor(library?Ui.BG:Ui.TEXT);
        list.removeAllViews();int shown=0;
        for(Job j:jobs){File media=j.busy()?null:j.media(this);if(library&&media==null)continue;shown++;LinearLayout card=Ui.column(this);Ui.pad(this,card,12);card.setBackground(Ui.shape(Ui.PANEL,12,this));list.addView(card);
            card.addView(Ui.text(this,j.site.toUpperCase(Locale.ROOT)+"  /  "+(j.live?"LIVE":"VIDEO")+"  /  "+j.state,11,j.state.equals("Done")?Ui.GREEN:Ui.ACCENT,true));
            TextView title=Ui.text(this,j.title.isEmpty()?j.url:j.title,15,Ui.TEXT,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);card.addView(title);card.addView(Ui.text(this,j.detail+(media==null?"":"  •  "+String.format(Locale.ROOT,"%.1f MB",media.length()/1048576d)),12,Ui.MUTED,false));
            if(j.busy()){ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setIndeterminate(j.progress<0||j.live);if(j.progress>=0)p.setProgress(j.progress);card.addView(p,new LinearLayout.LayoutParams(-1,Ui.dp(this,8)));}
            Ui.gap(this,card,8);LinearLayout row=Ui.row(this);card.addView(row);
            if(j.busy()){Button stop=Ui.button(this,"Stop",false);row.addView(stop);stop.setEnabled(!j.state.equals("Stopping"));stop.setOnClickListener(v->{DownloadService.cancel(this,j.id);});}
            else{if(media!=null){Button play=Ui.button(this,"Play",true);Ui.weighted(this,row,play);play.setOnClickListener(v->startActivity(new Intent(this,PlayerActivity.class).putExtra("id",j.id)));Button exp=Ui.button(this,"Export",false);Ui.weighted(this,row,exp);exp.setOnClickListener(v->export(media,exp));}
                if(!j.state.equals("Done")){Button retry=Ui.button(this,"Retry",false);Ui.weighted(this,row,retry);retry.setOnClickListener(v->{urls.setText(j.url);live.setChecked(j.live);quality.setSelection(j.height==1080?1:j.height==720?2:j.height==480?3:j.height==360?4:0);enqueue();});}
                Button del=Ui.button(this,"Delete",false);Ui.weighted(this,row,del);del.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete local recording?").setMessage("Exported copies will not be deleted.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{Store.deleteTree(j.folder(this));Store.remove(this,j);render(true);}).show());}
            Ui.gap(this,list,9);
        }
        if(shown==0){TextView empty=Ui.text(this,library?"No saved videos yet":"Queue is empty. Add a link to get started.",14,Ui.MUTED,false);Ui.pad(this,empty,16);list.addView(empty);}
    }
    private void export(File f,Button b){b.setEnabled(false);toast("Exporting to Downloads...");IO.execute(()->{try{MediaFiles.export(getApplicationContext(),f);runOnUiThread(()->{b.setEnabled(true);toast("Saved in Downloads/Media Downloader/Videos");});}catch(Exception e){runOnUiThread(()->{b.setEnabled(true);toast("Export failed; check storage");});}});}
    private void settings(){LinearLayout panel=Ui.column(this);Ui.pad(this,panel,18);panel.addView(Ui.text(this,"Simultaneous recordings / downloads",15,Ui.TEXT,true));Spinner max=new Spinner(this);max.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1 task · low RAM","2 tasks","3 tasks"}));max.setSelection(Store.limit(this)-1);panel.addView(max);
        Ui.gap(this,panel,14);cookieStatus=Ui.text(this,Store.cookies(this).isFile()?"Cookie file imported":"No cookie file imported",13,Ui.MUTED,false);panel.addView(cookieStatus);Button importCookie=Ui.button(this,"Import Netscape cookies.txt",false);panel.addView(importCookie);importCookie.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,31);});Ui.gap(this,panel,6);Button clear=Ui.button(this,"Remove cookies",false);panel.addView(clear);clear.setOnClickListener(v->{Store.cookies(this).delete();cookieStatus.setText("No cookie file imported");});Ui.gap(this,panel,12);panel.addView(Ui.text(this,"Local videos stay in app-specific storage. Export important files before uninstalling. Android may stop background work after its system time limit.",12,Ui.MUTED,false));new AlertDialog.Builder(this).setTitle("Settings").setView(panel).setPositiveButton("Save",(d,w)->{getSharedPreferences("settings",0).edit().putInt("parallel",max.getSelectedItemPosition()+1).apply();boolean busy=false;for(Job j:Store.snapshot())if(j.busy())busy=true;if(busy)try{DownloadService.kick(this);}catch(Exception ignored){}render(true);}).setNegativeButton("Close",null).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=31||result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();IO.execute(()->{File tmp=new File(getNoBackupFilesDir(),"cookie-import.tmp");try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>2*1024*1024)throw new IOException();out.write(b,0,n);}String s=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);if(!s.contains("Netscape HTTP Cookie File")&&!s.contains("HTTP Cookie File"))throw new IOException();try(FileOutputStream fos=new FileOutputStream(tmp)){fos.write(out.toByteArray());}java.nio.file.Files.move(tmp.toPath(),Store.cookies(this).toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);runOnUiThread(()->{if(cookieStatus!=null)cookieStatus.setText("Cookie file imported");toast("Cookies stored locally");});}catch(Exception e){tmp.delete();runOnUiThread(()->toast("Invalid Netscape cookie file (max 2 MB)"));}});}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onResume(){super.onResume();visible=true;handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){visible=false;handler.removeCallbacks(refresh);super.onPause();}
}
