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
    private static final long sessionStart=System.currentTimeMillis();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private LinearLayout list; private EditText urls; private Spinner quality, mediaMode; private Switch live; private CheckBox playlist,subtitles; private TextView summary,cookieStatus; private Button downloadsTab,libraryTab;
    private final Map<String,String> displayedStates=new HashMap<>();
    private EditText historySearch;
    private Spinner historyFilter;
    private boolean library=false,visible=false; private String fingerprint="";
    private final Runnable refresh=new Runnable(){public void run(){if(!visible)return;render(false);handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle state){super.onCreate(state);Store.load(this);build();applyShare(getIntent());}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);applyShare(i);}
    private void applyShare(Intent i){if(i!=null&&Intent.ACTION_SEND.equals(i.getAction())){String link=Rules.sharedUrl(i.getStringExtra(Intent.EXTRA_TEXT));if(!link.isEmpty())try{link=Rules.url(link);urls.setText(link);mediaMode.setSelection(0);live.setChecked(link.contains("/live/")||Rules.site(link).equals("SHOWROOM"));}catch(IllegalArgumentException ignored){}}}
    private void build(){
        LinearLayout root=Ui.column(this);root.setBackgroundColor(Ui.BG);setContentView(root);Ui.inset(this,root);
        LinearLayout header=Ui.row(this);Ui.pad(this,header,16);ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.logo);header.addView(icon,new LinearLayout.LayoutParams(Ui.dp(this,42),Ui.dp(this,42)));LinearLayout labels=Ui.column(this);labels.setPadding(Ui.dp(this,10),0,0,0);labels.addView(Ui.text(this,"Media Downloader",21,Ui.TEXT,true));labels.addView(Ui.text(this,"MOBILE  /  0.6.0 ALPHA",11,Ui.MUTED,false));header.addView(labels,new LinearLayout.LayoutParams(0,-2,1));Button settings=Ui.button(this,"Settings",false);header.addView(settings);settings.setOnClickListener(v->settings());root.addView(header);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=Ui.column(this);content.setPadding(Ui.dp(this,14),0,Ui.dp(this,14),Ui.dp(this,20));scroll.addView(content);
        LinearLayout card=Ui.column(this);Ui.pad(this,card,14);card.setBackground(Ui.shape(Ui.PANEL,15,this));content.addView(card);card.addView(Ui.text(this,"New download",18,Ui.TEXT,true));Ui.gap(this,card,6);card.addView(Ui.text(this,"Paste one HTTPS link per line",12,Ui.MUTED,false));
        urls=new EditText(this);urls.setHint("https://...");urls.setTextColor(Ui.TEXT);urls.setHintTextColor(Ui.MUTED);urls.setTextSize(14);urls.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_VARIATION_URI);urls.setMinLines(2);urls.setMaxLines(5);card.addView(urls,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout controls=Ui.row(this);live=new Switch(this);live.setText("Live recording");live.setTextColor(Ui.TEXT);controls.addView(live,new LinearLayout.LayoutParams(0,-2,1));quality=new Spinner(this);ArrayAdapter<String> qa=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new String[]{"Best quality","1080p","720p","480p","360p"});qa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);quality.setAdapter(qa);quality.setSelection(0);controls.addView(quality,new LinearLayout.LayoutParams(-2,-2));card.addView(controls);
        android.content.SharedPreferences prefs=getSharedPreferences("settings",0);
        LinearLayout options=Ui.row(this);
        mediaMode=new Spinner(this);
        mediaMode.setContentDescription("Download type");
        mediaMode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Auto","Video","MP3 audio","Images"}));
        mediaMode.setSelection(prefs.getBoolean("audio_default",false)?2:0);
        options.addView(mediaMode,new LinearLayout.LayoutParams(0,-2,1));
        playlist=new CheckBox(this);
        playlist.setText("Playlist");
        playlist.setChecked(prefs.getBoolean("playlist_default",false));
        options.addView(playlist);
        card.addView(options);
        subtitles=new CheckBox(this);
        subtitles.setText("Download subtitles when available");
        subtitles.setChecked(prefs.getBoolean("subtitles_default",false));
        card.addView(subtitles);
        mediaMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(position>=2)live.setChecked(false);
                updateModeControls();
            }
            public void onNothingSelected(AdapterView<?> parent){}
        });
        live.setOnCheckedChangeListener((button,checked)->updateModeControls());
        updateModeControls();
        Ui.gap(this,card,10);
        LinearLayout actions=Ui.row(this);Button paste=Ui.button(this,"Paste",false);Button add=Ui.button(this,"Start download",true);Ui.weighted(this,actions,paste);Ui.weighted(this,actions,add);card.addView(actions);
        paste.setOnClickListener(v->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb.hasPrimaryClip()){CharSequence t=cb.getPrimaryClip().getItemAt(0).coerceToText(this);urls.setText(t);}});add.setOnClickListener(v->enqueue());
        Ui.gap(this,content,14);summary=Ui.text(this,"",14,Ui.MUTED,true);content.addView(summary);Ui.gap(this,content,8);
        LinearLayout tabs=Ui.row(this);downloadsTab=Ui.button(this,"Queue / History",true);libraryTab=Ui.button(this,"Library",false);Ui.weighted(this,tabs,downloadsTab);Ui.weighted(this,tabs,libraryTab);content.addView(tabs);
        Ui.gap(this,content,10);
        LinearLayout historyTools=Ui.column(this);
        historySearch=new EditText(this);
        historySearch.setSingleLine(true);
        historySearch.setHint("Search title, site, link or note");
        historyTools.addView(historySearch);
        historySearch.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(list!=null)render(true);}
            public void afterTextChanged(android.text.Editable s){}
        });
        historyFilter=new Spinner(this);
        historyFilter.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"All history","Available files","Missing files","Pinned","Failed"}));
        historyTools.addView(historyFilter);
        historyFilter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> view,View item,int position,long id){if(list!=null)render(true);}
            public void onNothingSelected(AdapterView<?> view){}
        });
        LinearLayout historyActions=Ui.row(this);
        Button exportLinks=Ui.button(this,"Export links",false);
        Ui.weighted(this,historyActions,exportLinks);
        exportLinks.setOnClickListener(v->exportLinks(false,false));
        Button audit=Ui.button(this,"Library audit",false);
        Ui.weighted(this,historyActions,audit);
        audit.setOnClickListener(v->auditLibrary());
        historyTools.addView(historyActions);
        Button stats=Ui.button(this,"Statistics",false);
        stats.setOnClickListener(v->showStatistics());
        historyTools.addView(stats);
        historyTools.setVisibility(View.GONE);
        content.addView(historyTools);
        downloadsTab.setText("Downloads");
        libraryTab.setText("History");
        downloadsTab.setOnClickListener(v->{library=false;historyTools.setVisibility(View.GONE);render(true);fadeTab();});
        libraryTab.setOnClickListener(v->{library=true;historyTools.setVisibility(View.VISIBLE);render(true);fadeTab();});
        Button queueTools=Ui.button(this,"Queue actions",false);
        content.addView(queueTools);
        queueTools.setOnClickListener(v->queueActions());
        list=Ui.column(this);content.addView(list);Ui.gap(this,content,10);render(true);
    }
    private void updateModeControls(){
        int type=mediaMode.getSelectedItemPosition();
        boolean recording=type<2&&live.isChecked();
        live.setEnabled(type<2);
        mediaMode.setEnabled(!recording);
        quality.setEnabled(type<2);
        playlist.setEnabled(!recording&&type!=3);
        subtitles.setEnabled(!recording&&type<2);
    }

    private String downloadKind(String link){
        if(live.isChecked())return "video";
        return switch(mediaMode.getSelectedItemPosition()){
            case 1 -> "video";
            case 2 -> "audio";
            case 3 -> "image";
            default -> Rules.imageLink(link)?"image":"video";
        };
    }

    private void enqueue(){
        String[] lines=urls.getText().toString().split("\\r?\\n");ArrayList<String> links=new ArrayList<>();
        try{for(String line:lines){if(line.trim().isEmpty())continue;String link=Rules.url(line);if(!links.contains(link))links.add(link);}if(links.isEmpty())throw new IllegalArgumentException("Paste a video or live link");if(links.size()>20)throw new IllegalArgumentException("Maximum 20 links per batch");}catch(Exception e){toast(e.getMessage());return;}
        int[] heights={0,1080,720,480,360};int count=0;
        for(String link:links){
            String kind=downloadKind(link);
            boolean recording=live.isChecked();
            boolean duplicate=false;
            for(Job job:Store.snapshot()){
                if((job.busy()||job.state.equals("Paused"))&&job.url.equals(link)
                    &&job.kind.equals(kind)&&job.live==recording){
                    duplicate=true;
                    break;
                }
            }
            if(duplicate)continue;
            boolean includePlaylist=playlist.isEnabled()&&playlist.isChecked()&&!kind.equals("image");
            boolean includeSubtitles=subtitles.isEnabled()&&subtitles.isChecked()&&kind.equals("video");
            Store.add(this,new Job(link,recording,heights[quality.getSelectedItemPosition()],kind,includePlaylist,includeSubtitles));
            count++;
        }
        if(count==0){toast("Already in queue");return;}
        try{DownloadService.kick(this);urls.setText("");downloadsTab.performClick();toast(count+" added");}catch(Exception e){for(Job j:Store.snapshot())if(j.state.equals("Queued")){j.state="Interrupted";j.detail="Unable to start foreground service";}Store.save(this);render(true);toast("Cannot start background service");}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4);
    }
    private void render(boolean force){
        ArrayList<Job> jobs=Store.snapshot();int active=0,queued=0,done=0;StringBuilder signature=new StringBuilder().append(library);
        for(Job j:jobs){if(j.state.equals("Queued"))queued++;else if(j.busy())active++;if(j.state.equals("Done"))done++;signature.append(j.id).append(j.state).append(j.progress).append(j.detail).append(j.title).append(j.file);}
        summary.setText(active+" active  •  "+queued+" queued  •  "+done+" done");
        if(!force&&signature.toString().equals(fingerprint))return;fingerprint=signature.toString();
        downloadsTab.setBackground(Ui.shape(library?0xff28364e:Ui.ACCENT,10,this));downloadsTab.setTextColor(library?Ui.TEXT:Ui.BG);libraryTab.setBackground(Ui.shape(library?Ui.ACCENT:0xff28364e,10,this));libraryTab.setTextColor(library?Ui.BG:Ui.TEXT);
        list.removeAllViews();int shown=0;
        SharedPreferences effects=getSharedPreferences("settings",0);
        boolean animate=!((android.os.PowerManager)getSystemService(POWER_SERVICE)).isPowerSaveMode();
        for(Job j:jobs){File media=j.busy()?null:j.media(this);if(library?!historyMatches(j,media):!j.busy()&&!j.state.equals("Paused")&&j.created<sessionStart)continue;shown++;LinearLayout card=Ui.column(this);Ui.pad(this,card,12);card.setBackground(Ui.shape(Ui.PANEL,12,this));list.addView(card);
            card.addView(Ui.text(this,j.site.toUpperCase(Locale.ROOT)+"  /  "+(j.live?"LIVE":j.kind.toUpperCase(Locale.ROOT))+(j.playlist?" · PLAYLIST":"")+"  /  "+j.state,11,j.state.equals("Done")?Ui.GREEN:Ui.ACCENT,true));
            TextView title=Ui.text(this,j.title.isEmpty()?j.url:j.title,15,Ui.TEXT,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);card.addView(title);
            if(j.pinned||!j.note.isEmpty())card.addView(Ui.text(this,(j.pinned?"★ ":"")+j.note,12,Ui.MUTED,false));
            if(!j.busy()){
                Button more=Ui.button(this,"More",false);
                more.setOnClickListener(v->historyMenu(j));
                card.addView(more);
            }
            card.addView(Ui.text(this,j.detail+(media==null?"":"  •  "+String.format(Locale.ROOT,"%.1f MB",media.length()/1048576d)),12,Ui.MUTED,false));
            if(j.busy()){
                TaskProgress progress=new TaskProgress(this,j,animate&&effects.getBoolean("fx_wave",true),animate&&effects.getBoolean("fx_glow",true));
                card.addView(progress,new LinearLayout.LayoutParams(-1,Ui.dp(this,52)));
            }
            String previous=displayedStates.put(j.id,j.state);
            if(animate&&previous!=null&&!previous.equals(j.state)){
                if(j.state.equals("Error")&&effects.getBoolean("fx_shake",true)){
                    float offset=Ui.dp(this,6);
                    android.animation.ObjectAnimator.ofFloat(card,View.TRANSLATION_X,0,offset,-offset,offset/2,0).setDuration(380).start();
                }
                if(j.state.equals("Done")&&effects.getBoolean("fx_done",true)){
                    title.setText("✓  "+title.getText());
                    title.setAlpha(0.4f);
                    title.animate().alpha(1f).setDuration(300).start();
                }
            }
            Ui.gap(this,card,8);LinearLayout row=Ui.row(this);card.addView(row);
            if(j.busy()){Button stop=Ui.button(this,"Stop",false);row.addView(stop);stop.setEnabled(!j.state.equals("Stopping"));stop.setOnClickListener(v->{DownloadService.cancel(this,j.id);});}
            else{if(media!=null){Button play=Ui.button(this,j.kind.equals("image")?"View":"Play",true);Ui.weighted(this,row,play);play.setOnClickListener(v->openMedia(j,media,f->startActivity(new Intent(this,j.kind.equals("image")?GalleryActivity.class:PlayerActivity.class).putExtra("id",j.id).putExtra("file",f.getName()))));Button exp=Ui.button(this,"Export",false);Ui.weighted(this,row,exp);exp.setOnClickListener(v->chooseExport(j,media,exp));}
                if(!j.state.equals("Done")){Button retry=Ui.button(this,"Retry",false);Ui.weighted(this,row,retry);retry.setOnClickListener(v->{urls.setText(j.url);live.setChecked(false);mediaMode.setSelection(j.kind.equals("image")?3:j.kind.equals("audio")?2:1);live.setChecked(j.live);updateModeControls();playlist.setChecked(j.playlist);subtitles.setChecked(j.subtitles);quality.setSelection(j.height==1080?1:j.height==720?2:j.height==480?3:j.height==360?4:0);enqueue();});}
                Button del=Ui.button(this,"Delete",false);Ui.weighted(this,row,del);del.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete local recording?").setMessage("Exported copies will not be deleted.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{Store.deleteTree(j.folder(this));Store.remove(this,j);render(true);}).show());}
            Ui.gap(this,list,9);
        }
        if(shown==0){TextView empty=Ui.text(this,library?"No matching history":"Queue is empty. Add a link to get started.",14,Ui.MUTED,false);Ui.pad(this,empty,16);list.addView(empty);}
    }
    private boolean historyMatches(Job job, File media) {
        if(job.busy()||job.state.equals("Paused"))return false;
        String query=historySearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        String data=String.join(" ",job.title,job.url,job.site,job.note).toLowerCase(Locale.ROOT);
        if(!data.contains(query))return false;
        return switch(historyFilter.getSelectedItemPosition()){
            case 1 -> media!=null;
            case 2 -> media==null&&!job.file.isEmpty();
            case 3 -> job.pinned;
            case 4 -> job.state.equals("Error");
            default -> true;
        };
    }

    private void historyMenu(Job job) {
        new AlertDialog.Builder(this).setItems(new String[]{
            job.pinned?"Unpin":"Pin","Edit note","Copy link","File information","Remove from history","Convert media"
        },(dialog,choice)->{
            switch(choice){
                case 0 -> {job.pinned=!job.pinned;Store.save(this);render(true);}
                case 1 -> {
                    EditText note=new EditText(this);
                    note.setSingleLine(true);
                    note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});
                    note.setText(job.note);
                    new AlertDialog.Builder(this).setTitle("Note").setView(note)
                        .setPositiveButton("Save",(d,w)->{job.note=note.getText().toString();Store.save(this);render(true);})
                        .setNegativeButton("Cancel",null).show();
                }
                case 2 -> getSystemService(android.content.ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("Source link",job.url));
                case 3 -> {
                    File file=job.media(this);
                    String message=file==null?"File unavailable":file.getName()+"\n"+android.text.format.Formatter.formatFileSize(this,file.length());
                    new AlertDialog.Builder(this).setTitle("File information").setMessage(message).setPositiveButton("OK",null).show();
                }
                case 4 -> new AlertDialog.Builder(this).setTitle("Remove from history?")
                    .setMessage("The downloaded files will be kept.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{Store.remove(this,job);render(true);}).show();
                case 5 -> {
                    File media=job.media(this);
                    if(media==null)toast("File unavailable");
                    else if(job.kind.equals("image"))toast("Conversion is available for video and audio");
                    else selectMedia(job,media,this::chooseConversion);
                }
                default -> {}
            }
        }).show();
    }

    private void chooseConversion(File file){
        var presets=MediaConversion.Preset.values();
        String[] labels=Arrays.stream(presets).map(preset->preset.label).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Convert and save a copy")
            .setItems(labels,(dialog,index)->{
                toast("Converting…");
                IO.execute(()->{
                    try{
                        MediaConversion.export(getApplicationContext(),file,presets[index]);
                        runOnUiThread(()->toast("Copy saved in Downloads"));
                    }catch(Exception error){
                        runOnUiThread(()->toast("Conversion failed for this file"));
                    }
                });
            }).setNegativeButton("Cancel",null).show();
    }

    private void auditLibrary() {
        var jobs=Store.snapshot();
        IO.execute(()->{
            long bytes=0;
            int files=0,missing=0;
            for(Job job:jobs){
                if(job.busy())continue;
                for(File media:job.mediaFiles(this)){files++;bytes+=media.length();}
                if(!job.file.isEmpty()&&!new File(job.folder(this),new File(job.file).getName()).isFile())missing++;
            }
            String message=files+" available files\n"+missing+" missing files\n"+
                android.text.format.Formatter.formatFileSize(this,bytes)+" in recorded files\n"+
                android.text.format.Formatter.formatFileSize(this,getFilesDir().getUsableSpace())+" free in internal storage";
            runOnUiThread(()->{if(!isFinishing())new AlertDialog.Builder(this).setTitle("Library audit")
                .setMessage(message).setPositiveButton("OK",null).show();});
        });
    }

    private void showStatistics(){
        var jobs=Store.snapshot();
        IO.execute(()->{
            long[] bytes=new long[7];
            int[] counts=new int[7];
            java.time.LocalDate today=java.time.LocalDate.now();
            var zone=java.time.ZoneId.systemDefault();
            Map<String,Integer> sites=new TreeMap<>();
            int done=0,failed=0;
            long total=0;
            for(Job job:jobs){
                if(job.state.equals("Error"))failed++;
                if(!job.state.equals("Done"))continue;
                done++;
                sites.merge(job.site,1,Integer::sum);
                var date=java.time.Instant.ofEpochMilli(job.created).atZone(zone).toLocalDate();
                long days=java.time.temporal.ChronoUnit.DAYS.between(date,today);
                long size=0;
                for(File file:job.mediaFiles(this))size+=file.length();
                total+=size;
                if(days>=0&&days<7){counts[(int)days]++;bytes[(int)days]+=size;}
            }
            StringBuilder report=new StringBuilder();
            report.append(done).append(" completed · ").append(failed).append(" failed\n")
                .append(android.text.format.Formatter.formatFileSize(this,total)).append(" saved locally\n\nLast 7 days\n");
            for(int day=6;day>=0;day--)
                report.append(today.minusDays(day)).append("   ").append(counts[day]).append("   ")
                    .append(android.text.format.Formatter.formatFileSize(this,bytes[day])).append('\n');
            report.append("\nCompleted by site\n");
            sites.forEach((site,count)->report.append(site).append("   ").append(count).append('\n'));
            runOnUiThread(()->{if(!isFinishing())new AlertDialog.Builder(this).setTitle("Statistics")
                .setMessage(report.toString()).setPositiveButton("OK",null).show();});
        });
    }

    private void queueActions() {
        new AlertDialog.Builder(this).setTitle("Queue actions").setItems(new String[]{
            "Pause waiting downloads","Resume paused downloads","Export queue links","Export failed links"
        },(dialog,choice)->{
            if(choice>=2){exportLinks(true,choice==3);return;}
            for(Job job:Store.snapshot()){
                if(choice==0&&!job.live&&!job.kind.equals("image")&&job.state.equals("Queued")){job.state="Paused";job.detail="Paused";}
                if(choice==1&&job.state.equals("Paused")){job.state="Queued";job.detail="Waiting";}
            }
            Store.save(this);
            if(choice==1)try{DownloadService.kick(this);}catch(RuntimeException e){toast("Cannot start background service");}
            render(true);
        }).show();
    }

    private void exportLinks(boolean queue, boolean failed) {
        java.util.LinkedHashSet<String> links=new java.util.LinkedHashSet<>();
        for(Job job:Store.snapshot()){
            boolean include=queue?(failed?job.state.equals("Error"):job.state.equals("Queued")||job.state.equals("Paused"))
                :historyMatches(job,job.busy()?null:job.media(this));
            if(include)links.add(job.url);
        }
        if(links.isEmpty()){toast("No links to export");return;}
        byte[] content=(String.join("\n",links)+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        IO.execute(()->{
            try{
                MediaFiles.save(getApplicationContext(),"Media Downloader links.txt","text/plain","Exports",out->out.write(content));
                runOnUiThread(()->toast("Links saved in Downloads"));
            }catch(Exception e){runOnUiThread(()->toast("Could not export links"));}
        });
    }

    private void openMedia(Job job,File primary,java.util.function.Consumer<File> action){
        if(job.kind.equals("image")){action.accept(primary);return;}
        selectMedia(job,primary,action);
    }

    private void selectMedia(Job job,File primary,java.util.function.Consumer<File> action){
        File[] files=job.mediaFiles(this);
        if((!job.playlist&&!job.kind.equals("image"))||files.length<2){action.accept(primary);return;}
        String[] names=Arrays.stream(files).map(File::getName).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Select a file")
            .setItems(names,(dialog,index)->action.accept(files[index])).setNegativeButton("Cancel",null).show();
    }

    private void chooseExport(Job job,File primary,Button button){
        File[] files=job.mediaFiles(this);
        if(!job.kind.equals("image")||files.length<2){
            selectMedia(job,primary,file->export(file,button));
            return;
        }
        new AlertDialog.Builder(this).setTitle("Export images")
            .setItems(new String[]{"Export one image","Export all "+files.length+" images"},(dialog,choice)->{
                if(choice==0){selectMedia(job,primary,file->export(file,button));return;}
                button.setEnabled(false);
                IO.execute(()->{
                    int saved=0;
                    for(File file:files){
                        try{MediaFiles.export(getApplicationContext(),file);saved++;}
                        catch(Exception ignored){}
                    }
                    int exported=saved;
                    runOnUiThread(()->{
                        button.setEnabled(true);
                        toast(exported+" of "+files.length+" images saved in Downloads");
                    });
                });
            }).setNegativeButton("Cancel",null).show();
    }

    private void export(File f,Button b){b.setEnabled(false);toast("Exporting to Downloads...");IO.execute(()->{try{MediaFiles.export(getApplicationContext(),f);runOnUiThread(()->{b.setEnabled(true);toast(Rules.imageFile(f.getName())?"Image saved in Downloads/Media Downloader/Images":"Saved in Downloads/Media Downloader/Videos");});}catch(Exception e){runOnUiThread(()->{b.setEnabled(true);toast("Export failed; check storage");});}});}
    private CheckBox effectChoice(LinearLayout panel,SharedPreferences prefs,String key,String label){
        return effectChoice(panel,prefs,key,label,true);
    }

    private CheckBox effectChoice(LinearLayout panel,SharedPreferences prefs,String key,String label,boolean defaultValue){
        CheckBox option=new CheckBox(this);
        option.setText(label);
        option.setChecked(prefs.getBoolean(key,defaultValue));
        panel.addView(option);
        return option;
    }

    private void fadeTab(){
        if(getSystemService(android.os.PowerManager.class).isPowerSaveMode()||
            !getSharedPreferences("settings",0).getBoolean("fx_fade",true))return;
        list.animate().cancel();
        list.setAlpha(.45f);
        list.animate().alpha(1f).setDuration(250).start();
    }

    private Button timeButton(LinearLayout panel,String label,String value){
        Button button=Ui.button(this,label+"  "+value,false);
        button.setTag(value);
        button.setOnClickListener(v->{
            var current=java.time.LocalTime.parse(button.getTag().toString());
            new TimePickerDialog(this,(picker,hour,minute)->{
                String time=String.format(Locale.ROOT,"%02d:%02d",hour,minute);
                button.setTag(time);
                button.setText(label+"  "+time);
            },current.getHour(),current.getMinute(),true).show();
        });
        panel.addView(button);
        return button;
    }

    private ScrollView settingsScroll(LinearLayout panel){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(panel);return scroll;}
    private void settings(){android.content.SharedPreferences prefs=getSharedPreferences("settings",0);LinearLayout panel=Ui.column(this);Ui.pad(this,panel,18);panel.addView(Ui.text(this,"Simultaneous downloads",15,Ui.TEXT,true));Spinner max=new Spinner(this);String[] levels={"1","2","3","4","5","6"};max.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,levels));max.setSelection(Store.limit(this)-1);panel.addView(max);
        Ui.gap(this,panel,10);panel.addView(Ui.text(this,"Simultaneous live recordings",15,Ui.TEXT,true));Spinner liveMax=new Spinner(this);liveMax.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,levels));liveMax.setSelection(Store.liveLimit(this)-1);panel.addView(liveMax);
        CheckBox audioPref=new CheckBox(this);audioPref.setText("Default to MP3 audio");audioPref.setTextColor(Ui.TEXT);audioPref.setChecked(prefs.getBoolean("audio_default",false));panel.addView(audioPref);CheckBox playlistPref=new CheckBox(this);playlistPref.setText("Download playlists by default");playlistPref.setTextColor(Ui.TEXT);playlistPref.setChecked(prefs.getBoolean("playlist_default",false));panel.addView(playlistPref);CheckBox subPref=new CheckBox(this);subPref.setText("Download subtitles by default");subPref.setTextColor(Ui.TEXT);subPref.setChecked(prefs.getBoolean("subtitles_default",false));panel.addView(subPref);
        Ui.gap(this,panel,10);panel.addView(Ui.text(this,"Download speed limit",15,Ui.TEXT,true));Spinner speed=new Spinner(this);String[] speedOptions=Store.SPEED_LABELS;speed.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speedOptions));speed.setSelection(prefs.getInt("speed_index",0));panel.addView(speed);
        CheckBox schedule=effectChoice(panel,prefs,"sched_on","Schedule a different speed cap",false);
        Button from=timeButton(panel,"From",prefs.getString("sched_from","23:00"));
        Button until=timeButton(panel,"Until",prefs.getString("sched_to","06:00"));
        panel.addView(Ui.text(this,"Speed cap during this period",15,Ui.TEXT,true));
        Spinner scheduledSpeed=new Spinner(this);
        scheduledSpeed.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speedOptions));
        scheduledSpeed.setSelection(prefs.getInt("sched_speed",0));
        panel.addView(scheduledSpeed);
        panel.addView(Ui.text(this,"Wait for an offline IDN or SHOWROOM room",15,Ui.TEXT,true));
        Spinner liveWait=new Spinner(this);
        liveWait.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Do not wait","10 minutes","1 hour","Until live starts"}));
        liveWait.setSelection(prefs.getInt("live_wait",0));
        panel.addView(liveWait);
        CheckBox sponsorBlock=effectChoice(panel,prefs,"sponsorblock","Remove sponsor segments from YouTube videos",false);
        CheckBox directRecording=effectChoice(panel,prefs,"direct_live","Direct FFmpeg recording for compatible HLS",true);
        Ui.gap(this,panel,10);panel.addView(Ui.text(this,"Parallel video fragments",15,Ui.TEXT,true));Spinner fragments=new Spinner(this);String[] fragmentOptions={"1","2","4","8"};fragments.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,fragmentOptions));int[] fragmentValues={1,2,4,8};int fragmentIndex=0;for(int i=0;i<fragmentValues.length;i++)if(fragmentValues[i]==prefs.getInt("fragments",1))fragmentIndex=i;fragments.setSelection(fragmentIndex);panel.addView(fragments);
        Ui.gap(this,panel,14);
        panel.addView(Ui.text(this,"Convert finished videos automatically",15,Ui.TEXT,true));
        Spinner autoConvert=new Spinner(this);
        var presets=MediaConversion.Preset.values();
        List<String> conversionLabels=new ArrayList<>();
        conversionLabels.add("Off");
        for(var preset:presets)conversionLabels.add(preset.label);
        autoConvert.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,conversionLabels));
        autoConvert.setSelection(Math.max(0,Math.min(presets.length,prefs.getInt("auto_convert",0))));
        panel.addView(autoConvert);
        CheckBox automaticShots=effectChoice(panel,prefs,"auto_shots","Automatic screenshots after video downloads",false);
        panel.addView(Ui.text(this,"Screenshots per video",15,Ui.TEXT,true));
        Spinner shotCount=new Spinner(this);
        List<Integer> counts=Arrays.asList(1,2,3,4,5,6,7,8,9,10);
        shotCount.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,counts));
        shotCount.setSelection(Math.max(0,counts.indexOf(prefs.getInt("shots_n",10))));
        panel.addView(shotCount);
        CheckBox wave=effectChoice(panel,prefs,"fx_wave","Wave progress");
        CheckBox glow=effectChoice(panel,prefs,"fx_glow","Progress ring glow");
        CheckBox doneEffect=effectChoice(panel,prefs,"fx_done","Completion animation");
        CheckBox shake=effectChoice(panel,prefs,"fx_shake","Shake on failure");
        CheckBox fade=effectChoice(panel,prefs,"fx_fade","Fade between tabs");
        Ui.gap(this,panel,14);cookieStatus=Ui.text(this,Store.cookies(this).isFile()?"Cookie file imported":"No cookie file imported",13,Ui.MUTED,false);panel.addView(cookieStatus);Button importCookie=Ui.button(this,"Import Netscape cookies.txt",false);panel.addView(importCookie);importCookie.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,31);});Ui.gap(this,panel,6);Button clear=Ui.button(this,"Remove cookies",false);panel.addView(clear);clear.setOnClickListener(v->{Store.cookies(this).delete();cookieStatus.setText("No cookie file imported");});Ui.gap(this,panel,12);panel.addView(Ui.text(this,"Local videos stay in app-specific storage. Export important files before uninstalling. Android may stop background work after its system time limit.",12,Ui.MUTED,false));new AlertDialog.Builder(this).setTitle("Settings").setView(settingsScroll(panel)).setPositiveButton("Save",(d,w)->{prefs.edit().putInt("parallel",max.getSelectedItemPosition()+1).putInt("live_parallel",liveMax.getSelectedItemPosition()+1).putBoolean("audio_default",audioPref.isChecked()).putBoolean("playlist_default",playlistPref.isChecked()).putBoolean("subtitles_default",subPref.isChecked()).putInt("auto_convert",autoConvert.getSelectedItemPosition()).putBoolean("auto_shots",automaticShots.isChecked()).putInt("shots_n",counts.get(shotCount.getSelectedItemPosition())).putBoolean("fx_wave",wave.isChecked()).putBoolean("fx_glow",glow.isChecked()).putBoolean("fx_done",doneEffect.isChecked()).putBoolean("fx_shake",shake.isChecked()).putBoolean("fx_fade",fade.isChecked()).putBoolean("sched_on",schedule.isChecked()).putString("sched_from",from.getTag().toString()).putString("sched_to",until.getTag().toString()).putInt("sched_speed",scheduledSpeed.getSelectedItemPosition()).putInt("live_wait",liveWait.getSelectedItemPosition()).putBoolean("sponsorblock",sponsorBlock.isChecked()).putBoolean("direct_live",directRecording.isChecked()).putInt("speed_index",speed.getSelectedItemPosition()).putInt("fragments",fragmentValues[fragments.getSelectedItemPosition()]).apply();boolean busy=false;for(Job j:Store.snapshot())if(j.busy())busy=true;if(busy)try{DownloadService.kick(this);}catch(Exception ignored){}render(true);}).setNegativeButton("Close",null).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=31||result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();IO.execute(()->{File tmp=new File(getNoBackupFilesDir(),"cookie-import.tmp");try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>2*1024*1024)throw new IOException();out.write(b,0,n);}String s=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);if(!s.contains("Netscape HTTP Cookie File")&&!s.contains("HTTP Cookie File"))throw new IOException();try(FileOutputStream fos=new FileOutputStream(tmp)){fos.write(out.toByteArray());}java.nio.file.Files.move(tmp.toPath(),Store.cookies(this).toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);runOnUiThread(()->{if(cookieStatus!=null)cookieStatus.setText("Cookie file imported");toast("Cookies stored locally");});}catch(Exception e){tmp.delete();runOnUiThread(()->toast("Invalid Netscape cookie file (max 2 MB)"));}});}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onResume(){super.onResume();visible=true;handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){visible=false;handler.removeCallbacks(refresh);super.onPause();}
}
