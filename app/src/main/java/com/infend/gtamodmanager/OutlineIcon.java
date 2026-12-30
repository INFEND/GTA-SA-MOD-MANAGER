package com.infend.gtamodmanager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
final class OutlineIcon extends Drawable {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final String type;
 OutlineIcon(String type,int color,int size){this.type=type;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setBounds(0,0,size,size);}
 static String type(String label){
   String s=label.toLowerCase(java.util.Locale.ROOT);
   if(s.contains("главная"))return "home";if(s.contains("настройк")||s.contains("приоритет")||s.contains("конфигурац"))return "settings";
   if(s.contains("безопас")||s.contains("разреш")||s.contains("shizuku"))return "shield";
   if(s.contains("поиск")||s.contains("диагностик")||s.contains("проверить")||s.contains("аудит"))return "search";
   if(s.contains("корзин")||s.contains("удал"))return "trash";if(s.contains("восстанов")||s.contains("откат"))return "restore";
   if(s.contains("обнов"))return "refresh";if(s.contains("скача")||s.contains("загруз")||s.contains("импорт"))return "download";
   if(s.contains("экспорт")||s.contains("копи")||s.contains("резерв")||s.contains("снимок"))return "archive";
   if(s.contains("каталог")||s.contains("github"))return "catalog";if(s.contains("цвет"))return "palette";
   if(s.contains("cleo")||s.contains("lua")||s.contains("arm64")||s.contains("img"))return "code";
   if(s.contains("открыть gta"))return "play";if(s.contains("лог"))return "file";if(s.contains("профил")||s.contains("мод"))return "layers";return "file";
 }
 void path(Canvas c,float... xy){Path q=new Path();q.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)q.lineTo(xy[i],xy[i+1]);c.drawPath(q,p);}
 @Override public void draw(Canvas c){int save=c.save();Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
   switch(type){
    case "chevron":path(c,9,5,16,12,9,19);break;
    case "back":path(c,15,5,8,12,15,19);break;
    case "folder":path(c,3,7,3,5,10,5,13,8,21,8,21,20,3,20,3,7);break;
    case "apk":c.drawRoundRect(4,4,20,20,3,3,p);path(c,8,9,12,6,16,9,16,15,12,18,8,15,8,9,12,12,16,9);path(c,12,12,12,18);break;
    case "plus":path(c,12,4,12,20);path(c,4,12,20,12);break;
    case "check":path(c,4,12,10,18,20,6);break;
    case "warning":c.drawCircle(12,12,9,p);path(c,12,6,12,13);c.drawCircle(12,17,.6f,p);break;
    case "more":c.drawCircle(5,12,1,p);c.drawCircle(12,12,1,p);c.drawCircle(19,12,1,p);break;
    case "home":path(c,3,11,12,3,21,11,19,11,19,21,14,21,14,15,10,15,10,21,5,21,5,11);break;
    case "layers":path(c,3,8,12,3,21,8,12,13,3,8);path(c,3,12,12,17,21,12);path(c,3,16,12,21,21,16);break;
    case "download":path(c,12,3,12,15);path(c,7,10,12,15,17,10);path(c,4,16,4,21,20,21,20,16);break;
    case "archive":c.drawRoundRect(3,8,21,21,2,2,p);c.drawRoundRect(2,3,22,8,1,1,p);path(c,9,12,15,12);break;
    case "catalog":c.drawRoundRect(3,3,10,21,1,1,p);c.drawRoundRect(12,3,21,21,1,1,p);path(c,5,7,8,7);path(c,14,7,19,7);break;
    case "settings":c.drawCircle(12,12,7,p);c.drawCircle(12,12,2.7f,p);for(int i=0;i<8;i++){double r=i*Math.PI/4;path(c,(float)(12+7*Math.cos(r)),(float)(12+7*Math.sin(r)),(float)(12+9.7*Math.cos(r)),(float)(12+9.7*Math.sin(r)));}break;
    case "shield":path(c,12,2,21,6,20,13,17,18,12,22,7,18,4,13,3,6,12,2);path(c,8,12,11,15,16,9);break;
    case "search":c.drawCircle(10,10,6,p);path(c,14.5f,14.5f,21,21);break;
    case "trash":path(c,3,6,21,6);path(c,8,6,8,3,16,3,16,6);path(c,5,6,6,21,18,21,19,6);path(c,10,10,10,17);path(c,14,10,14,17);break;
    case "restore":c.drawArc(4,4,20,20,-140,275,false,p);path(c,3,3,3,10,10,10);path(c,12,7,12,12,16,14);break;
    case "refresh":c.drawArc(4,4,20,20,-135,290,false,p);path(c,20,3,20,9,14,9);break;
    case "palette":c.drawOval(3,3,21,21,p);c.drawCircle(8,8,1.2f,p);c.drawCircle(15,7,1.2f,p);c.drawCircle(17,13,1.2f,p);c.drawCircle(8,15,1.2f,p);break;
    case "code":path(c,8,6,3,12,8,18);path(c,16,6,21,12,16,18);path(c,14,4,10,20);break;
    case "play":path(c,7,4,20,12,7,20,7,4);break;
    default:path(c,5,3,14,3,19,8,19,21,5,21,5,3);path(c,14,3,14,8,19,8);path(c,8,13,16,13);path(c,8,17,16,17);break;
   }c.restoreToCount(save);
 }
 @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

