package com.mediadownloader.mobile;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class MediaConversion {
    enum Preset {
        MP3("MP3", "mp3", "-vn", "-c:a", "libmp3lame", "-q:a", "2"),
        AAC("M4A (AAC)", "m4a", "-vn", "-c:a", "aac", "-b:a", "192k"),
        HD("720p (H.264)", "mp4", "-vf", "scale=-2:min(720\\,ih)", "-c:v", "libx264",
            "-preset", "veryfast", "-crf", "22", "-c:a", "aac"),
        HEVC("H.265", "mp4", "-c:v", "libx265", "-preset", "fast", "-crf", "26", "-c:a", "aac"),
        LOUDNESS("Normalize audio (−14 LUFS)", "mp4", "-c:v", "copy", "-af",
            "loudnorm=I=-14:TP=-1.5:LRA=11", "-c:a", "aac");

        final String label;
        final String extension;
        final String[] options;

        Preset(String label,String extension,String... options){
            this.label=label;
            this.extension=extension;
            this.options=options;
        }
    }

    private MediaConversion(){}

    static void export(Context context,File input,Preset preset) throws Exception {
        export(context,input,preset.extension,preset.name(),Arrays.asList(preset.options));
    }

    static void clip(Context context,File input,int start,int end) throws Exception {
        export(context,input,"mp4",Rules.clock(start)+" to "+Rules.clock(end),
            List.of("-ss",String.valueOf(start/1000d),"-t",String.valueOf((end-start)/1000d),"-c","copy"));
    }

    private static void export(Context context,File input,String extension,String suffix,List<String> options) throws Exception {
        DownloadService.initEngine(context);
        File output=File.createTempFile("conversion-","."+extension,context.getCacheDir());
        try {
            File packages=new File(context.getNoBackupFilesDir(),"youtubedl-android/packages");
            File binary=new File(context.getApplicationInfo().nativeLibraryDir,"libffmpeg.so");
            var command=new ArrayList<>(List.of(binary.getAbsolutePath(),"-hide_banner","-loglevel","error",
                "-nostdin","-y","-i",input.getAbsolutePath()));
            command.addAll(options);
            command.add(output.getAbsolutePath());
            var builder=new ProcessBuilder(command).redirectErrorStream(true);
            builder.environment().put("LD_LIBRARY_PATH",new File(packages,"python/usr/lib").getAbsolutePath()+":"+
                new File(packages,"ffmpeg/usr/lib").getAbsolutePath());
            Process process=builder.start();
            try {
                try(var log=process.getInputStream()){
                    byte[] buffer=new byte[8192];
                    while(log.read(buffer)!=-1){ /* Drain FFmpeg output. */ }
                }
                if(process.waitFor()!=0||output.length()==0)throw new IOException("Conversion failed");
            } finally {
                if(process.isAlive())process.destroyForcibly();
            }
            String stem=Rules.safeName(input.getName().replaceFirst("\\.[^.]+$",""));
            String filename=stem+" ("+suffix+")."+extension;
            String mime=switch(extension){
                case "mp3" -> "audio/mpeg";
                case "m4a" -> "audio/mp4";
                default -> "video/mp4";
            };
            MediaFiles.save(context,filename,mime,"Conversions",stream->{
                try(InputStream file=new java.io.FileInputStream(output)){
                    byte[] buffer=new byte[65536];
                    int size;
                    while((size=file.read(buffer))!=-1)stream.write(buffer,0,size);
                }
            });
        } finally {
            output.delete();
        }
    }
}
