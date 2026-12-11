package com.mediadownloader.mobile;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Public metadata only. No authentication bypass or private stream discovery. */
final class Resolver {
    static final String UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36";
    record Result(String url, String title, String referer) {}
    record Body(String url, String text) {}
    static class Offline extends IOException { Offline(String message) { super(message); } }
    static class Denied extends IOException { Denied(int code) { super("Server access refused / rate limited (HTTP " + code + ")"); } }
    static Body get(String url,String referer,JSONObject post,int max) throws Exception {
        String current=Rules.url(url);
        for(int redirects=0;redirects<5;redirects++) {
            HttpURLConnection c=(HttpURLConnection)new URL(current).openConnection();
            try {
                c.setInstanceFollowRedirects(false); c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent",UA); c.setRequestProperty("Accept","application/json, text/html, */*");
                if(referer!=null) c.setRequestProperty("Referer",referer);
                if(post!=null) {
                    c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json"); c.setRequestProperty("Origin","https://www.idn.app");
                    try(OutputStream o=c.getOutputStream()){o.write(post.toString().getBytes(StandardCharsets.UTF_8));}
                }
                int code=c.getResponseCode();
                if(code==401||code==403||code==429) throw new Denied(code);
                if(code>=300&&code<400&&post==null){String loc=c.getHeaderField("Location"); if(loc==null) throw new IOException("Missing redirect"); current=Rules.url(URI.create(current).resolve(loc).toString()); continue;}
                if(code!=200) throw new IOException("HTTP "+code);
                try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                    byte[] b=new byte[8192]; int n;
                    while((n=in.read(b))!=-1){if(out.size()+n>max) throw new IOException("Response too large");out.write(b,0,n);}
                    return new Body(current,new String(out.toByteArray(),StandardCharsets.UTF_8));
                }
            } finally {c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    static Result resolve(String link,boolean live) throws Exception {
        String site=Rules.site(link); String path=URI.create(link).getPath(); String slug=path.replaceAll("/+$","").replaceAll("^.*/","");
        if(!live||Rules.hls(link)) return new Result(link,slug,null);
        if(site.equals("IDN")) {
            if(!path.matches("/[A-Za-z0-9_.-]+/live/[A-Za-z0-9_.-]+/?")) throw new IOException("Use a public IDN live page link");
            String ref="https://www.idn.app/";
            JSONObject data=null;
            try {
                JSONObject query=new JSONObject().put("operationName","GetLivestream").put("query","query GetLivestream($slug: String!) { getLivestream(slug: $slug) { id title stream_url status } }").put("variables",new JSONObject().put("slug",slug));
                JSONObject root=new JSONObject(get("https://api.idn.app/graphql",ref,query,1024*1024).text());
                JSONObject d=root.optJSONObject("data"); if(d!=null)data=d.optJSONObject("getLivestream");
            } catch(Denied e){throw e;} catch(Exception ignored){}
            if(data!=null) {
                String status=data.optString("status",""); if(!status.isEmpty()&&!status.equalsIgnoreCase("LIVE")&&!status.equalsIgnoreCase("ON_LIVE"))throw new Offline("IDN live is offline");
                String stream=data.optString("stream_url",data.optString("playback_url",""));
                if(!stream.isEmpty()&&Rules.hls(stream)) return new Result(stream,data.optString("title",slug),ref);
            }
            String html=get(link,ref,null,8*1024*1024).text();
            Matcher next=Pattern.compile("<script[^>]*id=[\"']__NEXT_DATA__[\"'][^>]*>(.*?)</script>",Pattern.DOTALL).matcher(html);
            if(next.find()) {
                JSONObject root=new JSONObject(next.group(1)); JSONObject props=root.optJSONObject("props"); JSONObject page=props==null?null:props.optJSONObject("pageProps"); JSONObject room=page==null?null:page.optJSONObject("livestream");
                if(room!=null) {
                    if(!room.optString("slug",slug).equals(slug))throw new IOException("IDN room mismatch");
                    String kind=room.optString("live_type","").toLowerCase(Locale.ROOT);
                    if(kind.matches(".*(premium|private|paid|ticket|plus|subscriber|exclusive|member|restricted).*")||room.optBoolean("is_private")||room.optBoolean("is_premium")||room.optBoolean("is_paid")||room.optBoolean("is_live_plus")||room.optBoolean("is_ticketed")||room.optBoolean("requires_authentication"))throw new IOException("This IDN room requires authorized access; public recording only");
                    String status=room.optString("status",""); if(!status.isEmpty()&&!status.equalsIgnoreCase("LIVE")&&!status.equalsIgnoreCase("ON_LIVE"))throw new Offline("IDN live is offline");
                    String s=room.optString("stream_url",room.optString("playback_url","")); if(!s.isEmpty()&&Rules.hls(s))return new Result(s,room.optString("title",slug),ref);
                    // Search only the exact matched public room metadata, not arbitrary page URLs.
                    if(kind.equals("personal")||kind.equals("public")||kind.equals("normal")||kind.equals("free")){
                        Matcher m=Pattern.compile("https://[^\\s<>\"']+?\\.m3u8(?:\\?[^\\s<>\"']*)?").matcher(room.toString().replace("\\/","/").replace("\\u0026","&"));
                        if(m.find()&&Rules.hls(m.group())) return new Result(m.group(),room.optString("title",slug),ref);
                    }
                }
            }
            throw new IOException("Public IDN stream not resolved; try a valid public HLS link");
        }
        if(site.equals("SHOWROOM")) {
            String ref="https://www.showroom-live.com/";
            String key=URLEncoder.encode(slug,StandardCharsets.UTF_8.name());
            JSONObject room=new JSONObject(get(ref+"api/room/status?room_url_key="+key,link,null,1024*1024).text());
            int rid=room.optInt("room_id",0); if(rid<=0) throw new IOException("SHOWROOM room not found");
            if(room.has("is_live")&&!room.optBoolean("is_live"))throw new Offline("SHOWROOM room is offline");
            JSONArray list=new JSONObject(get(ref+"api/live/streaming_url?room_id="+rid,link,null,1024*1024).text()).optJSONArray("streaming_url_list");
            JSONObject best=null; if(list!=null) for(int i=0;i<list.length();i++){JSONObject item=list.optJSONObject(i);if(item==null||!item.optString("type").matches("hls|hls_all"))continue;if(best==null||item.optDouble("quality",0)>best.optDouble("quality",0))best=item;}
            if(best!=null&&Rules.hls(best.optString("url")))return new Result(best.optString("url"),slug,ref);
            throw new IOException("Public SHOWROOM HLS unavailable");
        }
        return new Result(link,slug,null);
    }
    static String simpleHls(String url,String ref,int cap) throws Exception {
        Body b=get(url,ref,null,512*1024); String text=b.text();
        if(text.contains("#EXT-X-KEY:")||text.contains("#EXT-X-SESSION-KEY:")||text.contains("#EXT-X-MEDIA:")||text.contains("#EXT-X-MAP:"))return null;
        if(media(text)) return cap==0?b.url():null;
        String[] lines=text.split("\\r?\\n"); int max=-1; long bw=-1; String best=null;
        for(int i=0;i<lines.length-1;i++){
            String l=lines[i].trim(); if(!l.startsWith("#EXT-X-STREAM-INF:"))continue;
            Matcher h=Pattern.compile("RESOLUTION=\\d+x(\\d+)").matcher(l); Matcher rate=Pattern.compile("(?:^|[:,])BANDWIDTH=(\\d+)").matcher(l); Matcher codecs=Pattern.compile("CODECS=\"([^\"]+)\"").matcher(l);
            if(!h.find()||!rate.find()||!codecs.find()||!codecs.group(1).contains("avc1")||!codecs.group(1).contains("mp4a"))return null;
            int height=Integer.parseInt(h.group(1));long bit=Long.parseLong(rate.group(1));String next=lines[i+1].trim(); if(next.isEmpty()||next.startsWith("#"))return null;
            if((cap==0||height<=cap)&&(height>max||(height==max&&bit>bw))){best=Rules.url(URI.create(b.url()).resolve(next).toString()); max=height;bw=bit;}
        }
        if(best==null)return null;Body selected=get(best,ref,null,512*1024);return media(selected.text())?selected.url():null;
    }
    static boolean media(String t){return t.trim().startsWith("#EXTM3U")&&t.contains("#EXTINF:")&&!t.contains("#EXT-X-STREAM-INF:")&&!t.contains("#EXT-X-ENDLIST")&&!t.contains("#EXT-X-KEY:")&&!t.contains("#EXT-X-MAP:")&&!t.contains("#EXT-X-SESSION-KEY:");}
}
