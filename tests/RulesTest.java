package com.mediadownloader.mobile;
public class RulesTest {
  public static void main(String[] args) {
    check(Rules.site("https://www.idn.app/a/live/b").equals("IDN"));
    check(Rules.site("https://idn.app.evil.com/a").equals("Other"));
    check(Rules.site("https://youtu.be/abc").equals("YouTube"));
    check(Rules.site("https://www.showroom-live.com/r/a").equals("SHOWROOM"));
    check(Rules.hls("https://host/a.m3u8?x=2"));
    check(!Rules.hls("https://host/a?x=.m3u8"));
    check(Rules.sharedUrl("Watch https://youtu.be/abc\nhello").equals("https://youtu.be/abc"));
    check(Rules.format(480,true).equals("b[height<=480]"));
    check(Rules.format(0,false).equals("bv*+ba/b"));
    check(Rules.safeName("a/b:c%t").equals("a_b_c_t"));
    check(Rules.safeName("..").equals("Video"));
    check(Rules.clock(3661000).equals("01-01-01"));
    check(Rules.mediaFile("x.mp4") && !Rules.mediaFile("x.mp4.part"));
    check(Rules.parallel(7)==6 && Rules.parallel(0)==1);
    for(String bad : new String[]{"file:///x","http://host/x","https://user:pass@host/x","https://host/x\n--exec","--help","https://"}) {
      try { Rules.url(bad); throw new AssertionError(bad); } catch(IllegalArgumentException expected) {}
    }
    check(Rules.imageLink("https://www.tiktok.com/@example/photo/1"));
    check(Rules.imageLink("https://www.facebook.com/photo.php?fbid=1"));
    check(Rules.imageLink("https://www.facebook.com/share/p/example/"));
    check(Rules.imageLink("https://www.instagram.com/p/example/"));
    check(Rules.imageLink("https://x.com/example/status/1/photo/1"));
    check(Rules.imageLink("https://www.pinterest.com/pin/1/"));
    check(Rules.imageLink("https://imgur.com/gallery/example"));
    check(Rules.imageLink("https://example.com/photo.PNG?size=1"));
    check(!Rules.imageLink("https://www.facebook.com/watch/?v=1"));
    check(!Rules.imageLink("https://www.tiktok.com/@example/video/1"));
    check(!Rules.imageLink("https://youtu.be/video"));
    check(!Rules.imageLink("https://tiktok.com.example.com/@example/photo/1"));
    System.out.println("32 core rule checks passed");
  }
  static void check(boolean ok) { if(!ok) throw new AssertionError(); }
}
