package com.mediadownloader.mobile;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;
final class Ui {
    static final int BG=0xff101522,PANEL=0xff1a2335,TEXT=0xffedf2ff,MUTED=0xffa3b1cb,ACCENT=0xff8aaaff,GREEN=0xff8cdbbc;
    static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(int color,int radius,Activity a){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,radius));return d;}
    static LinearLayout column(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static LinearLayout row(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(android.view.Gravity.CENTER_VERTICAL);return l;}
    static TextView text(Activity a,String value,int sp,int color,boolean bold){TextView t=new TextView(a);t.setText(value);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    static Button button(Activity a,String label,boolean primary){Button b=new Button(a);b.setText(label);b.setTextColor(primary?BG:TEXT);b.setTextSize(13);b.setAllCaps(false);b.setMinHeight(dp(a,44));b.setMinimumHeight(dp(a,44));b.setPadding(dp(a,12),dp(a,4),dp(a,12),dp(a,4));b.setBackground(shape(primary?ACCENT:0xff28364e,10,a));return b;}
    static void gap(Activity a,LinearLayout l,int h){View v=new View(a);l.addView(v,new LinearLayout.LayoutParams(-1,dp(a,h)));}
    static void weighted(Activity a,LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.setMargins(dp(a,3),0,dp(a,3),0);l.addView(v,p);}
    static void pad(Activity a,View v,int d){int p=dp(a,d);v.setPadding(p,p,p,p);}
    static void inset(Activity a,View root){if(android.os.Build.VERSION.SDK_INT<35)return;root.setOnApplyWindowInsetsListener((view,insets)->{if(android.os.Build.VERSION.SDK_INT>=30){int type=android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout();android.graphics.Insets i=insets.getInsets(type);view.setPadding(i.left,i.top,i.right,i.bottom);}else view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});root.requestApplyInsets();}
}
