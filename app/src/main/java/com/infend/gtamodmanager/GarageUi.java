package com.infend.gtamodmanager;

import android.app.Activity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** The shared Obsidian Garage visual system, without extra UI dependencies. */
final class GarageUi {
    static final int BLACK=0xff000000, PANEL=0xff101113, BORDER=0xff282b2e, TEXT=0xfff1f3f5,
        MUTED=0xffa0a5ac, GREEN=0xff73e0a0, WARN=0xffffc857;
    static final String[] COLORS={"#72E0A0","#00E5FF","#64B5F6","#448AFF","#9575CD","#B388FF","#E040FB","#F06292","#FF4081","#FF5252","#FF7043","#FFAB40","#FFD740","#FFFF00","#C6FF00","#76FF03","#00E676","#1DE9B6","#26A69A","#80CBC4","#B0BEC5","#FFFFFF","#BCAAA4","#FFCCBC"};
    static void applyTheme(Activity a){int i=a.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).getInt("accent",0);int res=a.getResources().getIdentifier("GarageAccent"+Math.max(0,Math.min(COLORS.length-1,i)),"style",a.getPackageName());if(res!=0)a.setTheme(res);}
    static int accent(Context c) {
        int i=c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).getInt("accent",0);
        return Color.parseColor(COLORS[Math.max(0,Math.min(COLORS.length-1,i))]);
    }
    static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static int tint(int c,int alpha){return (c&0x00ffffff)|(alpha<<24);}
    static int onAccent(int c){return (0.2126*Color.red(c)+0.7152*Color.green(c)+0.0722*Color.blue(c))>140?Color.BLACK:Color.WHITE;}
    static GradientDrawable shape(Context c,int fill,int stroke,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(c,radius));
        if(stroke!=0)d.setStroke(dp(c,1),stroke);return d;
    }
    static Drawable ripple(Context c,int fill,int stroke,float radius,int ink){
        return new RippleDrawable(ColorStateList.valueOf(tint(ink,35)),shape(c,fill,stroke,radius),shape(c,Color.WHITE,0,radius));
    }
    static void press(View v){
        v.setOnTouchListener((w,e)->{switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:w.animate().scaleX(.975f).scaleY(.975f).setDuration(110).start();break;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:w.animate().scaleX(1).scaleY(1).setDuration(150).start();break;
        }return false;});
    }
    static TextView text(Context c,String label,float size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(label);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setLineSpacing(dp(c,2),1);return t;
    }
    static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    static void append(LinearLayout parent,View v,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(parent.getContext(),bottom);parent.addView(v,p);
    }
    static TextView action(Context c,String label,String icon,int accent,boolean primary,Runnable run){
        int fg=primary?onAccent(accent):TEXT;TextView t=text(c,label,14,fg,true);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(c,50));t.setPadding(dp(c,15),dp(c,11),dp(c,15),dp(c,11));
        t.setCompoundDrawablesRelative(new OutlineIcon(icon,primary?fg:accent,dp(c,20)),null,primary?null:new OutlineIcon("chevron",MUTED,dp(c,16)),null);
        t.setCompoundDrawablePadding(dp(c,12));t.setBackground(ripple(c,primary?accent:PANEL,primary?0:BORDER,14,fg));
        t.setFocusable(true);t.setOnClickListener(v->run.run());press(t);return t;
    }
    static TextView iconButton(Context c,String icon,String description,int accent,Runnable run){
        TextView t=text(c,"",14,accent,false);t.setGravity(Gravity.CENTER);t.setCompoundDrawables(new OutlineIcon(icon,accent,dp(c,23)),null,null,null);
        t.setPadding(dp(c,12),dp(c,11),dp(c,12),dp(c,11));t.setMinHeight(dp(c,48));
        t.setBackground(ripple(c,PANEL,BORDER,14,accent));t.setContentDescription(description);t.setFocusable(true);t.setOnClickListener(v->run.run());press(t);return t;
    }
    static TextView chip(Context c,String label,int color,boolean selected,Runnable run){
        TextView t=text(c,label,13,selected?onAccent(color):MUTED,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(c,42));
        t.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));t.setBackground(ripple(c,selected?color:PANEL,selected?0:BORDER,12,color));
        t.setOnClickListener(v->run.run());t.setFocusable(true);press(t);return t;
    }
    static TextView heading(Context c,String name){TextView t=text(c,name,18,TEXT,true);t.setPadding(0,dp(c,13),0,dp(c,5));return t;}
    static TextView caption(Context c,String name){TextView t=text(c,name,13,MUTED,false);t.setPadding(0,dp(c,3),0,dp(c,5));return t;}
    static LinearLayout card(Context c){LinearLayout l=column(c);l.setPadding(dp(c,15),dp(c,15),dp(c,15),dp(c,15));l.setBackground(shape(c,PANEL,BORDER,18));return l;}
    static void styleInput(EditText e,int accent){
        Context c=e.getContext();e.setTextSize(14);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setSingleLine(true);
        e.setPadding(dp(c,12),dp(c,12),dp(c,12),dp(c,12));e.setMinHeight(dp(c,48));e.setBackground(shape(c,PANEL,BORDER,14));
        e.setCompoundDrawablesRelative(new OutlineIcon("search",accent,dp(c,19)),null,null,null);e.setCompoundDrawablePadding(dp(c,9));
    }
    static void checkTint(CompoundButton v,int accent){v.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,MUTED}));v.setTextColor(TEXT);}
    static LinearLayout shell(Activity a){
        LinearLayout root=column(a);root.setBackgroundColor(BLACK);
        a.setContentView(root);a.getWindow().setStatusBarColor(BLACK);a.getWindow().setNavigationBarColor(BLACK);
        root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(x.left,x.top,x.right,x.bottom);return i;});root.requestApplyInsets();return root;
    }
    static LinearLayout toolbar(Activity a,String title,String subtitle,int accent,Runnable left,String leftIcon,Runnable right,String rightIcon,String rightDescription){
        LinearLayout bar=row(a);bar.setPadding(dp(a,16),dp(a,8),dp(a,16),dp(a,10));
        if(left!=null){TextView b=iconButton(a,leftIcon,"Назад",accent,left);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(a,48),dp(a,48));p.rightMargin=dp(a,12);bar.addView(b,p);}
        LinearLayout words=column(a);TextView t=text(a,title,21,TEXT,true);words.addView(t);TextView sub=text(a,subtitle,11,MUTED,false);sub.setPadding(0,dp(a,4),0,0);words.addView(sub);bar.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        if(right!=null){TextView b=iconButton(a,rightIcon,rightDescription,accent,right);bar.addView(b,new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));}
        return bar;
    }
    static LinearLayout scrollBody(Activity a,LinearLayout root){
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout l=column(a);l.setPadding(dp(a,16),dp(a,6),dp(a,16),dp(a,18));scroll.addView(l);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));return l;
    }
}
