package com.infend.gtamodmanager;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int PICK=100;
    private static final String ROOT="/storage/emulated/0/GTASA";
    private static final String[] COLORS={"#72E0A0","#00E5FF","#64B5F6","#448AFF","#9575CD","#B388FF","#E040FB","#F06292","#FF4081","#FF5252","#FF7043","#FFAB40","#FFD740","#FFFF00","#C6FF00","#76FF03","#00E676","#1DE9B6","#26A69A","#80CBC4","#B0BEC5","#FFFFFF","#BCAAA4","#FFCCBC"};
    private static final String[] NAMES={"Мятный","Циан","Небесный","Синий","Лавандовый","Фиолетовый","Пурпурный","Розовый","Фуксия","Красный","Коралловый","Оранжевый","Янтарный","Жёлтый","Лайм","Салатовый","Зелёный","Бирюзовый","Морская волна","Аквамарин","Стальной","Белый","Кофейный","Персиковый"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout body; private int accent; private boolean busy; private boolean inactive; private boolean alive=true;
    private final Handler ui=new Handler(Looper.getMainLooper());
    @Override public void onCreate(Bundle saved){super.onCreate(saved);render();}
    @Override protected void onResume(){super.onResume();if(!busy&&body!=null)render();}
    @Override protected void onDestroy(){alive=false;worker.shutdown();super.onDestroy();}
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private boolean access(){return Environment.isExternalStorageManager();}
    private ModEngine engine()throws IOException{if(!access())throw new IOException("Выдай доступ ко всем файлам");return new ModEngine(Paths.get(ROOT));}
    private GradientDrawable bg(int color,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(13));d.setStroke(dp(1),border);return d;}
    private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(dp(4),dp(5),dp(4),dp(5));return v;}
    private void add(View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);body.addView(v,p);}
    private void button(String s,Runnable r){TextView v=text(s,15,accent);v.setGravity(Gravity.CENTER);v.setPadding(dp(12),dp(14),dp(12),dp(14));v.setBackground(bg(0xff0b0b0b,0xff303030));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(!busy)r.run();});v.setOnTouchListener((w,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)w.animate().scaleX(.97f).scaleY(.97f).setDuration(90).start();else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)w.animate().scaleX(1).scaleY(1).setDuration(90).start();return false;});add(v);}
    private void label(String s){add(text(s,13,0xffa0a0a0));}
    private void title(String s){TextView v=text(s,20,Color.WHITE);v.setTypeface(null,Typeface.BOLD);add(v);}
    private String version(){try{PackageInfo info=getPackageManager().getPackageInfo("com.rockstargames.gtasa",0);return info.versionName+" ("+info.getLongVersionCode()+")";}catch(Exception e){return "не обнаружена";}}
    private void render(){
        accent=Color.parseColor(COLORS[getPreferences(0).getInt("accent",0)]);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.BLACK);scroll.setFillViewport(true);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(14),dp(16),dp(16));scroll.addView(body);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});scroll.requestApplyInsets();
        TextView top=text("GTA SA  /  MOD MANAGER",24,accent);top.setTypeface(null,Typeface.BOLD);add(top);label("INFEND  •  0.1.0  •  Android  /  без root");
        title("Состояние игры");label("GTA SA: "+version()+"\nABI устройства: "+String.join(", ",Build.SUPPORTED_ABIS)+"\n"+ROOT+"/modloader");
        if(!access()){label("Для чтения и записи в общей папке GTASA нужен доступ ко всем файлам. Android/data не используется.");button("Разрешить доступ",()->{try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}});}
        else if(!Files.isDirectory(Paths.get(ROOT,"modloader"))){label("Mod Loader не найден по ожидаемому пути. Проверь путь и запусти игру хотя бы один раз.");}
        else {button("＋  Импорт ZIP / игрового файла",this::pick);button("Лог Mod Loader",this::log);button("Открыть GTA SA",()->{Intent i=getPackageManager().getLaunchIntentForPackage("com.rockstargames.gtasa");if(i!=null)startActivity(i);else alert("GTA не найдена");});title("Модификации");button(inactive?"Показать активные":"Показать отключённые",()->{inactive=!inactive;render();});LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);add(list);final boolean state=inactive;worker.execute(()->{try{List<String> names=engine().list(state);ui.post(()->{if(!alive||!list.isAttachedToWindow())return;if(names.isEmpty())list.addView(text("Список пуст",14,0xff888888));for(String n:names){TextView v=text(n+(n.startsWith(ModEngine.PREFIX)?(state?"  •  Включить":"  •  Отключить"):"  •  внешний"),14,n.startsWith(ModEngine.PREFIX)?accent:Color.WHITE);v.setPadding(dp(12),dp(14),dp(12),dp(14));v.setBackground(bg(0xff0c0c0c,0xff242424));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(5);list.addView(v,lp);if(n.startsWith(ModEngine.PREFIX))v.setOnClickListener(w->{if(!busy)confirmToggle(n,state);});}});}catch(Exception e){ui.post(()->{if(alive&&list.isAttachedToWindow())list.addView(text(message(e),13,Color.WHITE));});}});}
        title("Настройки");button("Цвет акцента · "+NAMES[getPreferences(0).getInt("accent",0)],()->new AlertDialog.Builder(this).setTitle("Цвет акцента").setSingleChoiceItems(NAMES,getPreferences(0).getInt("accent",0),(d,n)->{getPreferences(0).edit().putInt("accent",n).apply();d.dismiss();render();}).setNegativeButton("Закрыть",null).show());
        button("Обновить список",this::render);label("Закрой GTA перед изменением модов и перезапусти после. Менеджер не редактирует APK, IMG, OBB и сохранения. Проверка файлов не гарантирует совместимость.");
    }
    private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,PICK);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null||busy)return;Uri u=data.getData();busy=true;ProgressDialog progress=ProgressDialog.show(this,"Анализ","Чтение и проверка файлов…",true,false);worker.execute(()->{ModEngine e=null;ModEngine.Plan p=null;try{String name="mod";try(android.database.Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}if(name==null)throw new IOException("Не удалось определить имя файла");e=engine();try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Файл недоступен");p=e.analyze(in,name);}ModEngine f=e;ModEngine.Plan plan=p;ui.post(()->{if(!alive){workerCleanup(f,plan);return;}progress.dismiss();preview(f,plan);});}catch(Exception ex){if(e!=null&&p!=null)try{e.discard(p);}catch(Exception ignored){}ui.post(()->{if(alive){progress.dismiss();busy=false;alert(message(ex));}});}});}
    private void workerCleanup(ModEngine e,ModEngine.Plan p){new Thread(()->{try{e.discard(p);}catch(Exception ignored){}}).start();}
    private void preview(ModEngine e,ModEngine.Plan p){AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(p.name).setMessage(p.report()+"\nПеред установкой полностью закрой игру. Прямой перенос файлов не гарантирует их совместимость.").setNegativeButton("Отмена",(d,w)->discard(e,p));if(p.canInstall())b.setPositiveButton("Установить",(d,w)->{new AlertDialog.Builder(this).setTitle("GTA полностью закрыта?").setMessage("Подтверди, что игра остановлена. Мод будет установлен в отдельную папку.").setPositiveButton("Да, установить",(q,k)->run("Установка",()->{try{String id=e.install(p);return "Установлено: "+id+"\nПерезапусти GTA.";}catch(IOException ex){try{e.discard(p);}catch(IOException cleanup){ex.addSuppressed(cleanup);}throw ex;}})).setNegativeButton("Отмена",(q,k)->discard(e,p)).setOnCancelListener(q->discard(e,p)).show();});b.setOnCancelListener(d->discard(e,p)).show();}
    private void discard(ModEngine e,ModEngine.Plan p){run("Очистка",()->{e.discard(p);return null;});}
    private void confirmToggle(String n,boolean state){new AlertDialog.Builder(this).setTitle(state?"Включить мод?":"Отключить мод?").setMessage(n+"\nПеред изменением полностью закрой GTA.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->run("Перемещение",()->{engine().toggle(n,state);return "Готово. Перезапусти GTA.";})).show();}
    private interface Job{String execute()throws Exception;}
    private void run(String label,Job job){busy=true;ProgressDialog p=ProgressDialog.show(this,label,"Выполняется…",true,false);worker.execute(()->{String result;try{result=job.execute();}catch(Exception e){result=message(e);}String s=result;ui.post(()->{if(!alive)return;p.dismiss();busy=false;render();if(s!=null)alert(s);});});}
    private void log(){run("Чтение лога",()->{Path path=Paths.get(ROOT,"modloader","modloader.log");if(!Files.isRegularFile(path))return "modloader.log не найден";try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"r")){int n=(int)Math.min(f.length(),65536);byte[] b=new byte[n];f.seek(f.length()-n);f.readFully(b);String s=new String(b,java.nio.charset.StandardCharsets.UTF_8);String[] lines=s.split("\n");StringBuilder warnings=new StringBuilder();int count=0;for(String line:lines){String lo=line.toLowerCase(Locale.ROOT);if((lo.contains("error")||lo.contains("failed")||lo.contains("crash")||lo.contains("no handler"))&&count++<30)warnings.append(line).append('\n');}return "Подозрительные строки: "+count+"\n"+warnings+"\nПоследние строки:\n"+s.substring(Math.max(0,s.length()-9000));}});}
    private String message(Exception e){return "Ошибка: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
    private void alert(String s){new AlertDialog.Builder(this).setTitle("GTA SA MOD MANAGER").setMessage(s).setPositiveButton("OK",null).setNeutralButton("Копировать",(d,w)->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GMM",s))).show();}
}
