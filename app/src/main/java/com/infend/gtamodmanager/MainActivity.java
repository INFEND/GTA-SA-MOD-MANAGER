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
    private static final int PICK=100, SAVE_IMPORT=101, SAVE_EXPORT=102, CLEO_IMPORT=104, ELF_INSPECT=105, MOD_BACKUP=106, MOD_RESTORE=107, LUA_IMPORT=108, MIXED_IMPORT=109, GAME_SNAPSHOT=110, SNAPSHOT_RESTORE=111, IMG_IMPORT=112, NATIVE_IMPORT=113, APK_EXPORT=114, PROTECTED_EXPORT=115;
    private File exportSave, pendingInstall; private Updates.Control updateControl;
    private GamePaths paths(){return new GamePaths(Environment.getExternalStorageDirectory().toPath());}
    private boolean amlMode(){return paths().aml(version());}
    private Path gameRoot(){return amlMode()?paths().root:paths().legacy;}
    private File historyDir(){return new File(getFilesDir(),amlMode()?"install-history-210":"install-history");}
    private static final String[] COLORS={"#72E0A0","#00E5FF","#64B5F6","#448AFF","#9575CD","#B388FF","#E040FB","#F06292","#FF4081","#FF5252","#FF7043","#FFAB40","#FFD740","#FFFF00","#C6FF00","#76FF03","#00E676","#1DE9B6","#26A69A","#80CBC4","#B0BEC5","#FFFFFF","#BCAAA4","#FFCCBC"};
    private static final String[] NAMES={"Мятный","Циан","Небесный","Синий","Лавандовый","Фиолетовый","Пурпурный","Розовый","Фуксия","Красный","Коралловый","Оранжевый","Янтарный","Жёлтый","Лайм","Салатовый","Зелёный","Бирюзовый","Морская волна","Аквамарин","Стальной","Белый","Кофейный","Персиковый"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout body; private int accent; private boolean busy; private boolean alive=true; private int page=0; private int modState=0; private ModPanel modPanel; private volatile int renderGeneration; private String modQuery=""; private boolean onlyManaged=false; private int modCategory=0;
    private final Handler ui=new Handler(Looper.getMainLooper());
    @Override public void onCreate(Bundle saved){GarageUi.applyTheme(this);super.onCreate(saved);RetiredWorkshopCleanup.run(this);if(saved!=null){page=saved.getInt("page",0);modQuery=saved.getString("query","");modCategory=saved.getInt("category",0);modState=saved.getInt("filter",0);onlyManaged=saved.getBoolean("managed",false);}rikka.shizuku.Shizuku.addRequestPermissionResultListener(shizukuPermission);render();UpdateWorker.schedule(this);}
    @Override protected void onResume(){super.onResume();if(!busy&&body!=null){if(page==1&&modPanel!=null&&!modPanel.loaded){/* initial load is already queued */}else if(page==1)refreshModList();else render();}if(pendingInstall!=null&&getPackageManager().canRequestPackageInstalls()){File apk=pendingInstall;pendingInstall=null;try{Updates.install(this,apk);}catch(Exception e){alert(message(e));}}}
    @Override protected void onDestroy(){alive=false;rikka.shizuku.Shizuku.removeRequestPermissionResultListener(shizukuPermission);closeSaveService();if(updateControl!=null)updateControl.action=1;worker.shutdown();super.onDestroy();}
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private boolean access(){return Environment.isExternalStorageManager();}
    private ModEngine engine()throws IOException{if(!access())throw new IOException("Выдай доступ ко всем файлам");return paths().engine(version());}
    private GradientDrawable bg(int color,int border){return GarageUi.shape(this,color,border,14);}
    private TextView text(String s,int size,int color){TextView v=GarageUi.text(this,s,size,color,false);v.setPadding(dp(4),dp(5),dp(4),dp(5));return v;}
    private void add(View v){GarageUi.append(body,v,8);}
    private void button(String s,Runnable r){add(GarageUi.action(this,s,OutlineIcon.type(s),accent,false,()->{if(!busy)r.run();}));}
    private void primary(String s,String icon,Runnable r){add(GarageUi.action(this,s,icon,accent,true,()->{if(!busy)r.run();}));}
    private void label(String s){add(GarageUi.caption(this,s));}
    private void title(String s){add(GarageUi.heading(this,s));}
    private String version(){try{PackageInfo info=getPackageManager().getPackageInfo("com.rockstargames.gtasa",0);return info.versionName+" ("+info.getLongVersionCode()+")";}catch(Exception e){return "не обнаружена";}}
    private void go(int target){if(!busy){page=target;render();}}
    private void installMods(){startActivity(new Intent(this,AutoInstallActivity.class).putExtra("pick",true));}
    private void imgEditor(){startActivity(new Intent(this,ImgArchiveActivity.class));}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("page",page);b.putString("query",modQuery);b.putInt("category",modCategory);b.putInt("filter",modState);b.putBoolean("managed",onlyManaged);}
    @Override public void onBackPressed(){if(busy)return;if(page!=0)go(page==4?2:0);else super.onBackPressed();}
    private LinearLayout nav(){
        LinearLayout row=GarageUi.row(this);row.setPadding(dp(10),dp(6),dp(10),dp(6));row.setBackgroundColor(0xff080909);
        String[] names={"Главная","Моды","Файлы","IMG"};String[] icons={"home","layers","folder","archive"};int[] targets={0,1,2,6};
        int selected=page==3||page==5?0:page==4?2:page;
        for(int k=0;k<names.length;k++){final int target=targets[k];boolean active=selected==target;LinearLayout item=GarageUi.column(this);item.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);item.setMinimumHeight(dp(58));
            FrameLayout iconBox=new FrameLayout(this);iconBox.setBackground(GarageUi.shape(this,active?GarageUi.tint(accent,33):Color.TRANSPARENT,0,14));
            ImageView icon=new ImageView(this);icon.setImageDrawable(new OutlineIcon(icons[k],active?accent:GarageUi.MUTED,dp(22)));icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER);iconBox.addView(icon,ip);LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(55),dp(32));iconParams.gravity=Gravity.CENTER_HORIZONTAL;item.addView(iconBox,iconParams);
            TextView label=GarageUi.text(this,names[k],11,active?accent:GarageUi.MUTED,active);label.setPadding(0,dp(4),0,0);label.setGravity(Gravity.CENTER);label.setSingleLine(true);LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);labelParams.gravity=Gravity.CENTER_HORIZONTAL;item.addView(label,labelParams);item.setContentDescription(names[k]);item.setSelected(active);item.setFocusable(true);item.setOnClickListener(v->go(target));GarageUi.press(item);
            row.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }return row;
    }
    private void render(){
        int generation=++renderGeneration;modPanel=null;accent=GarageUi.accent(this);LinearLayout root=GarageUi.shell(this);
        String[] labels={"GTA SA MOD MANAGER","Модификации","Файлы","Резервные копии","Каталог","Настройки","IMG-архивы"};
        root.addView(GarageUi.toolbar(this,labels[page],"INFEND  ·  v"+BuildConfig.VERSION_NAME,accent,page==3||page==4||page==5?()->go(page==4?2:0):null,"back",page==5?null:()->go(5),"settings","Настройки"));
        body=GarageUi.scrollBody(this,root);root.addView(nav());root.setFocusableInTouchMode(true);root.requestFocus();getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        boolean ready=access()&&paths().ready(version());
        if(page==0){home(ready);
        }else if(page==1){
            if(!ready){label("Сначала запусти GTA и предоставь доступ к файлам.");return;}
            label("Нажатие — вкл./выкл. · удержание — информация");
            primary("Установить моды","plus",this::installMods);
            TextView tools=GarageUi.action(this,"Управление модами","more",accent,false,()->{if(!busy)modTools();});add(tools);
            modPanel=new ModPanel(generation);
            modPanel.filters();modPanel.open();
        }else if(page==2){
            primary("Открыть библиотеку модов","folder",this::installMods);button("Автопоиск модов в Download",()->startActivity(new Intent(this,AutoInstallActivity.class).putExtra("scan",true)));button("Каталог и загрузки",()->go(4));title("Ручной импорт");if(!ready){label("Сначала запусти GTA и предоставь доступ к файлам.");return;}
            if(!amlMode())button("Ручной импорт с предпросмотром",()->{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),MIXED_IMPORT);});
            button("Ручной импорт игровых файлов",this::pick);button("Импорт CLEO-файлов и архивов",this::pickCleo);button("Импорт Lua для MonetLoader",this::pickLua);
            button("IMG-редактор · массовая замена и откат",this::imgEditor);button(amlMode()?"Импорт IMG как мод":"Извлечь DFF/TXD из PC IMG",()->{if(amlMode())installMods();else chooseSpecial(false);});button("Импорт ARM64-плагина (отключён)",()->chooseSpecial(true));button("Проверить .so / ASI / DLL",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),ELF_INSPECT));
            label("RAR5, зашифрованные и многотомные архивы могут не поддерживаться. Нативный код требует проверки автора.");
        }else if(page==3){
            title("Профили и резервные копии");
            if(ready){button("Сохранить профиль активных модов",this::saveProfile);button("Применить профиль",this::applyProfile);button("Экспорт модов в ZIP",()->backupPrompt(false));button("Восстановить моды из ZIP",()->backupPrompt(true));button("Снимок доступных данных GTA",this::snapshotPrompt);button("Восстановить отсутствующие файлы снимка",this::restoreSnapshotPrompt);button("Восстановить конфигурацию загрузчика",this::configRecovery);}
            else label("Для резервирования модов запусти GTA и предоставь доступ к файлам.");
            title("Экспорт игры");button("Резервная копия установленной игры (только чтение)",()->exportGamePrompt(false));button(amlMode()?"Экспорт Android_unprotected и OBB":"Android/data и OBB через Shizuku",this::protectedExportConnect);title("Сохранения");button(amlMode()?"Сохранения GTA 2.10":"Сохранения через Shizuku",this::shizukuSaves);button("Создать копию файла сохранения",this::chooseSave);button("Экспорт резервной копии",this::chooseBackup);
        }else if(page==4){
            title("Каталог модов");button("Поиск модов в GitHub",this::githubSearch);button("Каталог по категориям",this::catalog);button("Поиск в каталоге источников",this::catalogSearch);button("Скачать архив по HTTPS-ссылке",this::downloadPrompt);button("Скачанные архивы",this::downloadList);label("Результаты поиска не являются гарантией совместимости.");
        }else if(page==6){
            imgHub();
        }else{
            title("Персонализация");button("Проверка обновлений",this::checkUpdate);button("Фоновая проверка · "+UpdateWorker.label(this),this::updateSettings);button("Цвет акцента · "+NAMES[Math.max(0,Math.min(NAMES.length-1,getPreferences(0).getInt("accent",0)))],this::pickAccent);
            label("В 2.10 AML сохранения находятся в Android_unprotected/data. Обновления менеджера устанавливаются отдельно.");
        }
    }
    private static final class ModSnapshot {
        final List<String> active=new ArrayList<>(),off=new ArrayList<>();
        final Map<String,Integer> categories=new HashMap<>();
        final Map<String,Long> sizes=new HashMap<>();
        final Map<String,android.graphics.Bitmap> thumbnails=new HashMap<>();
    }
    private ModSnapshot readModSnapshot(ModEngine e,Set<String> known)throws IOException{
        ModSnapshot snapshot=new ModSnapshot();
        snapshot.active.addAll(e.list(false));snapshot.off.addAll(e.list(true));
        for(boolean disabled:new boolean[]{false,true})for(String name:disabled?snapshot.off:snapshot.active){
            if(known.contains(name))continue;
            try{
                ModVisuals.Info details=ModVisuals.inspect((disabled?e.disabled:e.mods).resolve(name),name);
                snapshot.categories.put(name,details.category);
                if(details.complete)snapshot.sizes.put(name,details.bytes);
                if(snapshot.thumbnails.size()<250&&name.startsWith(ModEngine.PREFIX)){
                    android.graphics.Bitmap image=ModPreviews.read(this,name);if(image!=null)snapshot.thumbnails.put(name,image);
                }
            }catch(Exception ignored){}
        }
        if(e.aml!=null)for(AmlExternal.Entry x:new AmlExternal(e).list()){
            (x.disabled?snapshot.off:snapshot.active).add(x.name);
            snapshot.categories.put(x.name,x.category);snapshot.sizes.put(x.name,Files.size(x.file));
        }
        return snapshot;
    }

    /** Retains the screen, row views and scroll position across state updates. */
    private final class ModPanel {
        final int generation;final ModListModel model=new ModListModel();
        final ModListPanelViews views;
        final Map<ModListModel.Entry,ModRow> rows=new IdentityHashMap<>();
        final Map<String,List<String>> conflicts=new HashMap<>();
        final Map<String,Integer> categories=new HashMap<>();
        final Map<String,Long> sizes=new HashMap<>();
        final Map<String,android.graphics.Bitmap> thumbnails=new HashMap<>();
        ModListModel.Entry pending;long revision;boolean loaded,auditing;String listError,auditError;
        ModPanel(int generation){this.generation=generation;views=new ModListPanelViews();}
        boolean current(){return alive&&modPanel==this&&renderGeneration==generation&&views.list.isAttachedToWindow();}
        Set<String> known(){Set<String> result=new HashSet<>();for(ModListModel.Entry entry:model.entries())result.add(entry.name);return result;}
        void apply(ModSnapshot data){
            model.reconcile(data.active,data.off);
            Set<String> existing=known();
            categories.keySet().retainAll(existing);sizes.keySet().retainAll(existing);thumbnails.keySet().retainAll(existing);
            categories.putAll(data.categories);sizes.putAll(data.sizes);thumbnails.putAll(data.thumbnails);
            loaded=true;
        }
        void open(){
            final long token=++revision;auditing=true;refresh(true);
            worker.execute(()->{
                try{
                    if(renderGeneration!=generation)return;
                    ModEngine e=engine();ModSnapshot state=readModSnapshot(e,Collections.emptySet());
                    ui.post(()->{if(current()&&token==revision){categories.clear();sizes.clear();thumbnails.clear();apply(state);listError=null;refresh(true);}});
                    audit(e,token);
                }catch(Exception ex){ui.post(()->{if(current()&&token==revision){auditing=false;listError=message(ex);loaded=true;refresh(true);}});}
            });
        }
        void audit(ModEngine e,long token){
            try{
                Map<String,List<String>> result=ConflictGuard.audit(e);
                ui.post(()->{if(current()&&token==revision){conflicts.clear();conflicts.putAll(result);auditError=null;auditing=false;refresh(true);}});
            }catch(Exception ex){auditFailed(token,message(ex));}
        }
        void auditFailed(long token,String error){
            ui.post(()->{if(current()&&token==revision){conflicts.clear();auditError=error;auditing=false;refresh(true);}});
        }
        void filters(){
            views.filters.removeAllViews();String[] labels={"Все","Активные","Выкл.","Конфликты"};
            for(int k=0;k<labels.length;k++){
                final int target=k;TextView chip=GarageUi.chip(MainActivity.this,labels[k],accent,modState==k,()->{modState=target;filters();refresh(false);});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),0,dp(2),0);chip.setPadding(dp(4),dp(8),dp(4),dp(8));views.filters.addView(chip,lp);
            }
        }
        void refresh(boolean preserveScroll){
            if(!current()||!loaded)return;
            String query=modQuery.trim().toLowerCase(Locale.ROOT);
            List<ModListModel.Entry> desired=new ArrayList<>();int count=0;
            for(ModListModel.Entry entry:model.entries()){
                String name=entry.name;int kind=categories.getOrDefault(name,10);
                if(!ModListModel.matchesState(entry,modState,conflicts)||(onlyManaged&&!name.startsWith(ModEngine.PREFIX))||(modCategory!=0&&kind!=modCategory)||!name.toLowerCase(Locale.ROOT).contains(query))continue;
                count++;if(desired.size()<250)desired.add(entry);
            }
            Set<ModListModel.Entry> wanted=new HashSet<>(desired);LinearLayout list=views.list;
            // Keep the same top visible row anchored if filtering or changes to external ownership
            // remove/insert other rows before it. No scroll request for a plain status change.
            ScrollView scroll=views.scroll;ModRow anchor=null;int offset=0;boolean structure=false;
            if(preserveScroll&&scroll!=null){
                for(int i=0;i<list.getChildCount();i++){
                    ModRow r=(ModRow)list.getChildAt(i);
                    if(wanted.contains(r.entry)&&list.getTop()+r.getBottom()>scroll.getScrollY()){
                        anchor=r;offset=list.getTop()+r.getTop()-scroll.getScrollY();break;
                    }
                }
            }
            for(int i=list.getChildCount()-1;i>=0;i--){
                ModRow row=(ModRow)list.getChildAt(i);
                if(!wanted.contains(row.entry)){list.removeViewAt(i);rows.remove(row.entry);structure=true;}
            }
            for(int i=0;i<desired.size();i++){
                ModListModel.Entry entry=desired.get(i);ModRow row=rows.get(entry);
                if(row==null){
                    row=new ModRow(entry);rows.put(entry,row);
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(4);list.addView(row,i,lp);structure=true;
                }else if(list.getChildAt(i)!=row){
                    // Only applies when the actual set/order changes, never on a normal toggle.
                    list.removeView(row);list.addView(row,i);structure=true;
                }
                row.bind();
            }
            String countText="Моды: "+count+(auditing?" · проверка конфликтов…":"");setTextIfChanged(views.count,countText);
            String footer=count==0?(auditing&&modState==3?"Проверка конфликтов…":"Нет совпадений"):count>250?"Показано 250 из "+count+"; уточни поиск.":"";
            if(listError!=null)footer=(footer.isEmpty()?"":footer+"\n")+"Не удалось обновить список: "+listError;
            if(auditError!=null)footer=(footer.isEmpty()?"":footer+"\n")+"Аудит конфликтов не завершён: "+auditError;
            setTextIfChanged(views.footer,footer);int visibility=footer.isEmpty()?View.GONE:View.VISIBLE;if(views.footer.getVisibility()!=visibility)views.footer.setVisibility(visibility);
            if(structure&&anchor!=null){
                final ModRow keep=anchor;final int yOffset=offset,oldY=scroll.getScrollY();
                list.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                    public boolean onPreDraw(){
                        if(list.getViewTreeObserver().isAlive())list.getViewTreeObserver().removeOnPreDrawListener(this);
                        if(current()&&keep.getParent()==list&&scroll.getScrollY()==oldY)
                            scroll.scrollTo(0,Math.max(0,list.getTop()+keep.getTop()-yOffset));
                        return true;
                    }
                });
            }
        }
        final class ModListPanelViews {
            final LinearLayout list,filters;
            final TextView count,footer;
            final ScrollView scroll;
            ModListPanelViews(){
                scroll=(ScrollView)body.getParent();
                CheckBox managed=new CheckBox(MainActivity.this);managed.setText("Только моды менеджера");managed.setChecked(onlyManaged);GarageUi.checkTint(managed,accent);add(managed);
                EditText search=new EditText(MainActivity.this);search.setSingleLine(true);search.setHint("Поиск по имени мода");search.setText(modQuery);GarageUi.styleInput(search,accent);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);add(search);
                Spinner category=new Spinner(MainActivity.this);category.setAdapter(new ArrayAdapter<String>(MainActivity.this,android.R.layout.simple_spinner_dropdown_item,ModVisuals.CATEGORIES));category.setSelection(modCategory);add(category);
                filters=GarageUi.row(MainActivity.this);add(filters);count=GarageUi.caption(MainActivity.this,"Чтение модов…");count.setSingleLine(true);count.setEllipsize(android.text.TextUtils.TruncateAt.END);add(count);
                list=GarageUi.column(MainActivity.this);add(list);footer=text("",13,GarageUi.MUTED);footer.setVisibility(View.GONE);add(footer);
                search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){modQuery=s.toString();refresh(false);}public void afterTextChanged(android.text.Editable e){}});
                managed.setOnCheckedChangeListener((b,v)->{onlyManaged=v;refresh(false);});
                category.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){modCategory=position;refresh(false);}public void onNothingSelected(android.widget.AdapterView<?> p){}});
            }
        }
        final class ModRow extends LinearLayout {
            final ModListModel.Entry entry;final ImageView thumb;final TextView meta,status,warning;
            Boolean lastOff;int lastKind=-1;android.graphics.Bitmap lastImage;List<String> reasons=Collections.emptyList();
            ModRow(ModListModel.Entry entry){
                super(MainActivity.this);this.entry=entry;
                setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(11),dp(8),dp(5),dp(8));setMinimumHeight(dp(72));setBackground(GarageUi.ripple(MainActivity.this,GarageUi.PANEL,GarageUi.BORDER,14,accent));
                thumb=new ImageView(MainActivity.this);thumb.setClipToOutline(true);addView(thumb,new LinearLayout.LayoutParams(dp(46),dp(46)));
                LinearLayout info=GarageUi.column(MainActivity.this);info.setPadding(dp(11),0,dp(3),0);
                TextView name=GarageUi.text(MainActivity.this,entry.name,15,GarageUi.TEXT,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);
                meta=GarageUi.text(MainActivity.this,"",12,GarageUi.MUTED,false);meta.setPadding(0,dp(4),0,dp(4));meta.setMaxLines(2);info.addView(meta);
                status=GarageUi.text(MainActivity.this,"",12,GarageUi.MUTED,true);status.setSingleLine(true);info.addView(status);addView(info,new LinearLayout.LayoutParams(0,-2,1));
                if(AmlExternal.isId(entry.name)||ConflictGuard.switchable(entry.name)){
                    setFocusable(true);setOnClickListener(v->{if(!busy)quickToggle(entry);});setOnLongClickListener(v->{if(!busy)modMenu(entry);return true;});
                    // The ripple supplies feedback. Do not scale/animate a row that is also changing status.
                }
                warning=text("!",23,GarageUi.WARN);warning.setBackground(GarageUi.ripple(MainActivity.this,0xff30291a,0,12,GarageUi.WARN));warning.setTypeface(null,Typeface.BOLD);warning.setGravity(Gravity.CENTER);warning.setContentDescription("Конфликт мода "+entry.name);warning.setPadding(dp(8),dp(6),dp(8),dp(6));addView(warning,new LinearLayout.LayoutParams(dp(44),dp(44)));
                warning.setVisibility(View.INVISIBLE);warning.setOnClickListener(v->{if(!reasons.isEmpty())new AlertDialog.Builder(MainActivity.this).setTitle("Конфликт · "+entry.name).setMessage("Совпадающие целевые ресурсы с разным содержимым:\n\n"+String.join("\n",reasons)+"\n\nОба мода могут быть активны. Для AML применяется последний включённый пакет; в старом Mod Loader — приоритет загрузчика.").setPositiveButton("Закрыть",null).show();});
            }
            void bind(){
                String name=entry.name;boolean off=entry.disabled,waiting=pending==entry;int kind=categories.getOrDefault(name,10);android.graphics.Bitmap image=thumbnails.get(name);
                if(lastOff==null||lastOff!=off||lastKind!=kind||lastImage!=image){
                    if(image!=null){if(lastImage!=image)thumb.setImageBitmap(image);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);}
                    else{thumb.setImageDrawable(new OutlineIcon(ModVisuals.icon(kind),off?GarageUi.MUTED:accent,dp(24)));thumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);}
                    thumb.setBackground(GarageUi.shape(MainActivity.this,GarageUi.tint(accent,off?14:29),0,11));lastOff=off;lastKind=kind;lastImage=image;
                }
                setTextIfChanged(meta,ModVisuals.CATEGORIES[kind]+(sizes.containsKey(name)?" · "+formatBytes(sizes.get(name)):"")+(name.startsWith(ModEngine.PREFIX)?"":" · внешний"));
                String label=waiting?(off?"Включение…":"Отключение…"):(off?"○  Отключён":"●  Активен");setTextIfChanged(status,label);
                int color=waiting?accent:off?GarageUi.MUTED:GarageUi.GREEN;if(status.getCurrentTextColor()!=color)status.setTextColor(color);
                reasons=off?Collections.emptyList():conflicts.getOrDefault(name,Collections.emptyList());
                int visible=reasons.isEmpty()?View.INVISIBLE:View.VISIBLE;if(warning.getVisibility()!=visible)warning.setVisibility(visible);
                warning.setClickable(!reasons.isEmpty());warning.setFocusable(!reasons.isEmpty());
            }
        }
    }
    private static void setTextIfChanged(TextView view,String text){if(!text.contentEquals(view.getText()))view.setText(text);}
    private void home(boolean ready){
        FrameLayout hero=new FrameLayout(this);hero.setBackground(GarageUi.shape(this,0xff111919,GarageUi.BORDER,22));hero.setClipToOutline(true);
        int art=getResources().getIdentifier("garage_hero","drawable",getPackageName());if(art!=0){ImageView image=new ImageView(this);image.setImageResource(art);image.setScaleType(ImageView.ScaleType.CENTER_CROP);hero.addView(image,new FrameLayout.LayoutParams(-1,-1));}
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xf0000000,0x99000000,0x20000000});
        View overlay=new View(this);overlay.setBackground(shade);hero.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout h=GarageUi.column(this);h.setPadding(dp(18),dp(17),dp(18),dp(17));h.setGravity(Gravity.BOTTOM);hero.addView(h,new FrameLayout.LayoutParams(-1,-1));
        TextView tag=GarageUi.text(this,"OBSIDIAN GARAGE",11,accent,true);tag.setLetterSpacing(.12f);h.addView(tag);
        TextView name=GarageUi.text(this,"San Andreas",27,Color.WHITE,true);name.setPadding(0,dp(7),0,dp(4));h.addView(name);
        TextView sub=GarageUi.text(this,"Версия "+version(),13,0xffd5dadd,false);h.addView(sub);
        TextView state=GarageUi.text(this,ready?(amlMode()?"●  GTA 2.10 AML · пути найдены":"●  Mod Loader найден"):access()?"●  Каталог GTA не найден":"●  Нет доступа к файлам",12,ready?GarageUi.GREEN:GarageUi.WARN,true);state.setPadding(0,dp(12),0,0);h.addView(state);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,dp(156));hp.bottomMargin=dp(12);body.addView(hero,hp);
        LinearLayout stats=GarageUi.row(this);TextView[] numbers=new TextView[3];String[] names={"Активные","Отключены","Конфликты"};int[] colors={GarageUi.GREEN,GarageUi.MUTED,GarageUi.WARN};
        for(int i=0;i<3;i++){final int filter=i+1;LinearLayout card=GarageUi.card(this);numbers[i]=GarageUi.text(this,"—",26,colors[i],true);card.addView(numbers[i]);TextView caption=GarageUi.text(this,names[i],11,GarageUi.MUTED,false);caption.setPadding(0,dp(7),0,0);card.addView(caption);card.setOnClickListener(v->{modState=filter;go(1);});GarageUi.press(card);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);stats.addView(card,p);}add(stats);
        final int generation=renderGeneration;if(ready)worker.execute(()->{try{if(renderGeneration!=generation)return;ModEngine e=engine();int active=e.list(false).size(),disabled=e.list(true).size();if(e.aml!=null)for(AmlExternal.Entry x:new AmlExternal(e).list()){if(x.disabled)disabled++;else active++;}final int a=active,b=disabled;ui.post(()->{if(alive&&stats.isAttachedToWindow()){numbers[0].setText(""+a);numbers[1].setText(""+b);}});if(renderGeneration!=generation)return;int c=ConflictGuard.audit(e).size();ui.post(()->{if(alive&&stats.isAttachedToWindow())numbers[2].setText(""+c);});}catch(Exception ignored){}});
        if(!access()){label("Нужен доступ ко всем файлам для работы с GTASA.");primary("Разрешить доступ","shield",()->{try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception ex){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}});}
        else if(!ready)label("Каталог GTA не найден. Запусти игру один раз: "+(amlMode()?paths().files:paths().legacy.resolve("modloader")));
        if(access())primary("Установить моды","plus",this::installMods);
        button("Открыть GTA SA",()->{Intent i=getPackageManager().getLaunchIntentForPackage("com.rockstargames.gtasa");if(i!=null)startActivity(i);else alert("GTA не найдена");});
        title("Инструменты");button("Профили и резервные копии",()->go(3));button("Каталог модов",()->go(4));if(ready){button("Полная диагностика",this::diagnostics);button(amlMode()?"Логи AML / Fastman92":"Лог Mod Loader",this::log);button("Безопасный режим",this::safeModeMenu);}
        label("Закрой GTA перед изменением модов. "+(amlMode()?paths().root:paths().legacy.resolve("modloader")));
    }
    private void refreshModList(){
        if(page==1&&modPanel!=null&&modPanel.current()&&access()&&paths().ready(version()))modPanel.open();else render();
    }
    private void modTools(){
        String[] names={"Обновить список","Массовое управление","История автоустановок","Корзина модов","Приоритеты модов","Аудит конфликтов","Безопасный режим","Управление CLEO","Управление Lua"};
        Runnable[] actions={this::refreshModList,this::bulkMods,this::installHistory,this::trash,this::priorityMenu,()->run("Проверка модов",()->engine().conflictAudit()),this::safeModeMenu,this::cleoList,this::luaList};
        new AlertDialog.Builder(this).setTitle("Управление модами").setItems(names,(d,i)->{if(!busy)actions[i].run();}).setNegativeButton("Закрыть",null).show();
    }
    private void imgHub(){
        primary("Открыть IMG-редактор","archive",this::imgEditor);
        label("Массовая замена DFF/TXD/IFP/COL и других ресурсов в локальном IMG VER2, поиск, история и выборочный или полный откат.");
        button(amlMode()?"Установить внешний IMG как мод":"Извлечь DFF/TXD из PC IMG",()->{if(amlMode())installMods();else chooseSpecial(false);});
        button("Профили и резервные копии",()->go(3));
    }
    private void pickAccent(){
        LinearLayout swatches=GarageUi.column(this);swatches.setPadding(dp(16),dp(8),dp(16),dp(8));AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Цвет акцента").setView(swatches).setNegativeButton("Закрыть",null).create();
        for(int i=0;i<NAMES.length;i+=4){LinearLayout r=GarageUi.row(this);for(int j=i;j<Math.min(i+4,NAMES.length);j++){final int index=j;int color=Color.parseColor(COLORS[j]);LinearLayout cell=GarageUi.column(this);cell.setGravity(Gravity.CENTER);
            TextView circle=GarageUi.text(this,j==getPreferences(0).getInt("accent",0)?"✓":"",20,GarageUi.onAccent(color),true);circle.setGravity(Gravity.CENTER);circle.setBackground(GarageUi.shape(this,color,0,22));cell.addView(circle,new LinearLayout.LayoutParams(dp(40),dp(40)));TextView name=GarageUi.text(this,NAMES[j],10,GarageUi.MUTED,false);name.setGravity(Gravity.CENTER);name.setPadding(0,dp(5),0,dp(9));cell.addView(name);cell.setContentDescription(NAMES[j]);cell.setFocusable(true);cell.setOnClickListener(v->{getPreferences(0).edit().putInt("accent",index).apply();dialog.dismiss();recreate();});r.addView(cell,new LinearLayout.LayoutParams(0,-2,1));}swatches.addView(r);}dialog.show();
    }
    private CleoManager cleo()throws IOException{if(!access())throw new IOException("Нет доступа к файлам");return new CleoManager(gameRoot());}
    private void pickCleo(){
        try{cleo();}catch(Exception e){alert(message(e));return;}
        new AlertDialog.Builder(this).setTitle("Установка CLEO").setMessage("Используй только доверенные скрипты для твоей GTA "+(amlMode()?"2.10 AML":"2.11")+" ARM64. Они исполняют код в игре, могут вызывать вылеты и менять сохранения. Совместимость опкодов не проверяется. Сохрани резервную копию и полностью закрой GTA. Продолжить?")
        .setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),CLEO_IMPORT)).show();
    }
    private void cleoResult(int result,Intent data){
        if(result!=RESULT_OK||data==null||busy)return;
        ArrayList<Uri> selected=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)selected.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)selected.add(data.getData());if(selected.isEmpty())return;
        if(selected.size()>100){alert("Выбери не более 100 файлов за раз");return;}
        run("Импорт CLEO",()->{
            CleoManager manager=cleo();StringBuilder report=new StringBuilder();int success=0;
            for(Uri uri:selected){String name=null;try{try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}
                try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет доступа к файлу");String ext=ModEngine.extension(name==null?"":name);if(Set.of("zip","rar","7z").contains(ext)){List<String> installed=manager.importArchive(name,in);report.append("  ").append(String.join(", ",installed)).append('\n');}else manager.importFile(name,in);}success++;report.append("✓ ").append(name).append('\n');
            }catch(Exception e){report.append("✕ ").append(name==null?"Файл":name).append(": ").append(message(e)).append('\n');}}
            return "Установлено: "+success+"/"+selected.size()+"\n"+report+"\nПерезапусти GTA. При проблемах отключи импортированные скрипты.";
        });
    }
    private void cleoList(){
        busy=true;worker.execute(()->{try{CleoManager manager=cleo();List<String> names=manager.list();String[] labels=new String[names.size()];for(int i=0;i<names.size();i++){int state=manager.state(names.get(i));labels[i]=names.get(i)+" · "+(state==1?"включён":state==0?"отключён":"изменён извне");}ui.post(()->{if(!alive)return;busy=false;if(names.isEmpty()){alert("Нет скриптов, установленных менеджером");return;}new AlertDialog.Builder(this).setTitle("CLEO · управляемые файлы").setItems(labels,(d,w)->cleoActions(names.get(w))).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});
    }
    private void cleoActions(String name){
        new AlertDialog.Builder(this).setTitle(name)
        .setItems(new String[]{"Включить","Отключить","Удалить управляемую копию"},(d,w)->new AlertDialog.Builder(this).setTitle("GTA закрыта?").setMessage("Изменённые извне файлы не перезаписываются.").setNegativeButton("Отмена",null).setPositiveButton("Подтвердить",(q,k)->run("CLEO",()->{CleoManager m=cleo();if(w==0)m.enable(name);else if(w==1)m.disable(name);else m.remove(name);return "Готово. Перезапусти GTA.";})).show()).show();
    }
    private void saveProfile(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Название профиля");
        new AlertDialog.Builder(this).setTitle("Сохранить активные моды").setView(field).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{String name=field.getText().toString().trim();run("Сохранение профиля",()->{new ModProfiles(engine()).save(name);return "Профиль сохранён: "+name;});}).show();
    }
    private void applyProfile(){
        busy=true;worker.execute(()->{try{List<String> names=new ModProfiles(engine()).list();ui.post(()->{if(!alive)return;busy=false;if(names.isEmpty()){alert("Нет профилей");return;}new AlertDialog.Builder(this).setTitle("Профили модов").setItems(names.toArray(new String[0]),(d,w)->new AlertDialog.Builder(this).setTitle("GTA закрыта?").setMessage("Изменить состояние управляемых модов по профилю "+names.get(w)+"? CLEO и внешние моды не затрагиваются.").setNegativeButton("Отмена",null).setPositiveButton("Применить",(q,k)->run("Применение профиля",()->new ModProfiles(engine()).apply(names.get(w)))).show()).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});
    }
    private void backupPrompt(boolean restore){
        new AlertDialog.Builder(this).setTitle(restore?"Восстановление модов":"Резервная копия модов")
        .setMessage(restore?"Восстановленные моды появятся в отключённых под новыми именами. Существующие файлы не заменяются. Закрой GTA.":"Сохраняются управляемые активные и отключённые моды в ZIP. Не APK, OBB, внешние моды, CLEO или сохранения. Закрой GTA перед копированием.")
        .setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->{
            Intent i=new Intent(restore?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(restore?"*/*":"application/zip");
            if(!restore)i.putExtra(Intent.EXTRA_TITLE,"GMM-backup-"+System.currentTimeMillis()+".zip");
            startActivityForResult(i,restore?MOD_RESTORE:MOD_BACKUP);
        }).show();
    }
    private void modBackupResult(int request,int result,Intent data){
        if(result!=RESULT_OK||data==null||data.getData()==null||busy)return;Uri uri=data.getData();
        run(request==MOD_RESTORE?"Восстановление ZIP":"Резервная копия ZIP",()->{
            ModEngine e=engine();
            if(request==MOD_RESTORE){try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Файл недоступен");return ModBackup.restore(e,in);}}
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");return ModBackup.exportMods(e,out);}
            catch(IOException ex){throw new IOException("Копия не завершена. Удали неполный ZIP. "+ex.getMessage(),ex);}
        });
    }
    private void priorityMenu(){
        if(amlMode()){alert("В AML прямые замены применяются по порядку включения: последним включённым модом. Чтобы повысить приоритет, выключи и включи нужный мод. Конфигурация ModLoaderCore.ini не подменяется настройками старого загрузчика.");return;}
        busy=true;worker.execute(()->{try{List<String> names=new ArrayList<>();for(String n:engine().list(false))if(n.startsWith(ModEngine.PREFIX))names.add(n);ui.post(()->{if(!alive)return;busy=false;if(names.isEmpty()){alert("Нет активных модов GMM");return;}new AlertDialog.Builder(this).setTitle("Выбери мод").setItems(names.toArray(new String[0]),(d,w)->priorityValue(names.get(w))).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});
    }
    private void priorityValue(String name){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));TextView value=text("Приоритет: 50",16,Color.WHITE);l.addView(value);SeekBar s=new SeekBar(this);s.setMax(99);s.setProgress(49);l.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){value.setText("Приоритет: "+(p+1));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        new AlertDialog.Builder(this).setTitle(name).setView(l).setMessage("Новый приоритет 1–100, не текущее значение. Закрой GTA. INI будет сохранён в резервную копию.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->run("Приоритет",()->new ModPriority(engine()).set(name,s.getProgress()+1))).show();
    }
    private LuaManager lua()throws IOException{if(!access())throw new IOException("Нет доступа");return new LuaManager(Environment.getExternalStorageDirectory().toPath(),gameRoot());}
    private void pickLua(){try{lua();}catch(Exception e){alert(message(e));return;}new AlertDialog.Builder(this).setTitle("MonetLoader").setMessage("Только для уже установленного и работающего MonetLoader. Проверка совместимости API MoonLoader не выполняется. Используй доверенный Lua; закрой игру и сделай копию сохранений.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),LUA_IMPORT)).show();}
    private void luaList(){busy=true;worker.execute(()->{try{LuaManager m=lua();List<String> names=m.list();String[] rows=new String[names.size()];for(int i=0;i<rows.length;i++){int s=m.state(names.get(i));rows[i]=names.get(i)+" · "+(s==0?"отключён":s==1?"включён":"изменён извне");}ui.post(()->{if(!alive)return;busy=false;if(rows.length==0){alert("Нет управляемых Lua");return;}new AlertDialog.Builder(this).setTitle("Lua").setItems(rows,(d,w)->new AlertDialog.Builder(this).setTitle(names.get(w)+" · закрой GTA").setItems(new String[]{"Включить","Отключить","Удалить"},(q,k)->run("Lua",()->{LuaManager lm=lua();if(k==0)lm.enable(names.get(w));else if(k==1)lm.disable(names.get(w));else lm.remove(names.get(w));return "Готово. Перезапусти GTA.";})).show()).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});}
    private void catalog(){
        String[] titles={"Загрузчики · Android Mod Loader","Загрузчики · CLEO Android","Загрузчики · MonetLoader","Модели, транспорт, скины, графика · LibertyCity Android","Модификации · GTAInside"};
        String[] urls={"https://github.com/RAZORRZR0/modloader-android","https://github.com/cleolibrary/CLEO-ANDROID","https://github.com/x1y2z/monetloadeross","https://libertycity.net/files/gta-san-andreas-ios-android/","https://www.gtainside.com/en/sanandreas/"};
        new AlertDialog.Builder(this).setTitle("Каталог источников").setItems(titles,(d,w)->new AlertDialog.Builder(this).setTitle(titles[w]).setMessage("Скачай подходящий мод с сайта автора. Используй нативные моды именно для установленной версии GTA ARM64; PC-скрипты не всегда совместимы. После скачивания импортируй файл в менеджер.").setNegativeButton("Закрыть",null).setPositiveButton("Открыть источник",(q,k)->browser(urls[w])).show()).setNegativeButton("Закрыть",null).show();
    }
    private IGtaSaves saveService;private boolean saveBound;private boolean protectedExportRequested;
    private rikka.shizuku.Shizuku.UserServiceArgs saveArgs;
    private final rikka.shizuku.Shizuku.OnRequestPermissionResultListener shizukuPermission=(code,result)->{if(code==209)ui.post(()->{if(alive){if(result==android.content.pm.PackageManager.PERMISSION_GRANTED)shizukuSaves();else alert("Доступ Shizuku не предоставлен");}});};
    private final ServiceConnection saveConnection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName n,IBinder binder){ui.post(()->{if(!alive||!saveBound)return;saveService=IGtaSaves.Stub.asInterface(binder);remoteSaveMenu();});}
        @Override public void onServiceDisconnected(ComponentName n){ui.post(()->{saveService=null;saveBound=false;});}
    };
    private void closeSaveService(){if(saveBound&&saveArgs!=null){try{rikka.shizuku.Shizuku.unbindUserService(saveArgs,saveConnection,true);}catch(Exception ignored){}saveBound=false;}saveService=null;}
    private void shizukuSaves(){
        if(amlMode()){if(!access()){alert("Разреши доступ ко всем файлам на главной.");return;}directSaves();return;}
        try{if(!rikka.shizuku.Shizuku.pingBinder()){alert("Запусти Shizuku через беспроводную отладку, затем открой этот раздел снова.");return;}
            if(rikka.shizuku.Shizuku.isPreV11()){alert("Обнови Shizuku");return;}
            if(rikka.shizuku.Shizuku.checkSelfPermission()!=android.content.pm.PackageManager.PERMISSION_GRANTED){rikka.shizuku.Shizuku.requestPermission(209);return;}
            if(saveService!=null){showRemoteSaves();return;}if(saveBound){alert("Подключение ещё выполняется");return;}
            saveArgs=new rikka.shizuku.Shizuku.UserServiceArgs(new ComponentName(this,GtaSaveService.class)).daemon(false).processNameSuffix("gmm_saves").version(BuildConfig.VERSION_CODE);
            saveBound=true;rikka.shizuku.Shizuku.bindUserService(saveArgs,saveConnection);
            ui.postDelayed(()->{if(alive&&saveBound&&saveService==null){closeSaveService();alert("Shizuku не подключился. Проверь службу и разрешения.");}},12000);
        }catch(Exception e){closeSaveService();alert(message(e));}
    }
    private void directSaves(){
        if(!GamePaths.directory(paths().files)){alert("Не найден "+paths().files);return;}
        new AlertDialog.Builder(this).setTitle("Сохранения GTA 2.10").setItems(new String[]{"Копировать сохранение из GTA","Восстановить локальную копию"},(d,w)->{if(w==0)directSaveCopy();else directSaveRestore();}).setNegativeButton("Закрыть",null).show();
    }
    private void directSaveCopy(){
        try{File[] files=paths().files.toFile().listFiles(x->SaveRestore.valid(x.getName())&&x.isFile()&&x.length()>0&&x.length()<=SaveRestore.LIMIT);
            if(files==null||files.length==0){alert("Сохранения не найдены в "+paths().files);return;}Arrays.sort(files,Comparator.comparing(File::getName));String[] names=Arrays.stream(files).map(File::getName).toArray(String[]::new);
            new AlertDialog.Builder(this).setTitle("Выбери сохранение").setItems(names,(d,w)->new AlertDialog.Builder(this).setTitle("GTA закрыта?").setMessage(names[w]).setNegativeButton("Отмена",null).setPositiveButton("Копировать",(q,k)->run("Копирование сохранения",()->{Path src=files[w].toPath();if(!Files.isRegularFile(src,LinkOption.NOFOLLOW_LINKS))throw new IOException("Файл недоступен");Path dest=backupDir().toPath().resolve(System.currentTimeMillis()+"_"+names[w]);Files.copy(src,dest);if(!Arrays.equals(SaveRestore.digest(src),SaveRestore.digest(dest))){Files.deleteIfExists(dest);throw new IOException("Сохранение изменилось");}return "Копия создана: "+names[w];})).show()).setNegativeButton("Закрыть",null).show();
        }catch(Exception e){alert(message(e));}
    }
    private void directSaveRestore(){
        try{File[] files=backupDir().listFiles(x->x.isFile()&&x.getName().matches("[0-9]+_(?i:GTASAsf[0-9]{1,3}\\.b)")&&x.length()>0&&x.length()<=SaveRestore.LIMIT);
            if(files==null||files.length==0){alert("Нет локальных копий");return;}Arrays.sort(files,Comparator.comparing(File::getName).reversed());String[] names=Arrays.stream(files).map(File::getName).toArray(String[]::new);
            new AlertDialog.Builder(this).setTitle("Выбери копию").setItems(names,(d,w)->{File file=files[w];String n=file.getName().substring(file.getName().indexOf('_')+1);new AlertDialog.Builder(this).setTitle("Восстановить "+n+"?").setMessage("Закрой игру. При замене предыдущий слот будет сохранён рядом.").setNegativeButton("Отмена",null).setNeutralButton("Свободный слот",(q,k)->directRestore(file,n,false)).setPositiveButton("С резервной копией",(q,k)->directRestore(file,n,true)).show();}).setNegativeButton("Закрыть",null).show();
        }catch(Exception e){alert(message(e));}
    }
    private void directRestore(File file,String n,boolean replace){run("Восстановление сохранения",()->{try(InputStream in=new FileInputStream(file)){return SaveRestore.restore(paths().files,n,in,replace);}});}
    private void remoteSaveMenu(){if(protectedExportRequested){protectedExportRequested=false;exportGamePrompt(true);return;}
        new AlertDialog.Builder(this).setTitle("Shizuku · сохранения").setItems(new String[]{"Копировать из GTA","Восстановить локальную копию"},(d,w)->{if(w==0)showRemoteSaves();else restoreRemoteSave();}).setNegativeButton("Закрыть",null).show();
    }
    private void restoreRemoteSave(){
        if(saveService==null)return;
        try{File[] files=backupDir().listFiles(x->x.isFile()&&x.getName().matches("[0-9]+_(?i:GTASAsf[0-9]{1,3}\\.b)")&&x.length()>0&&x.length()<=SaveRestore.LIMIT);
            if(files==null||files.length==0){alert("Нет локальных копий сохранений. Сначала создай или импортируй копию.");return;}
            Arrays.sort(files,Comparator.comparing(File::getName).reversed());String[] rows=Arrays.stream(files).map(File::getName).toArray(String[]::new);
            new AlertDialog.Builder(this).setTitle("Выбери копию").setItems(rows,(d,w)->{
                File file=files[w];String name=file.getName().substring(file.getName().indexOf('_')+1);IGtaSaves service=saveService;
                new AlertDialog.Builder(this).setTitle("Восстановить "+name+"?").setMessage("Полностью закрой GTA. Выбери восстановление свободного слота либо замену с резервной копией старого сохранения. Формат файла не проверяется.")
                .setNegativeButton("Отмена",null).setNeutralButton("Только свободный",(q,k)->restoreSaveFile(service,file,name,false))
                .setPositiveButton("С резервной копией",(q,k)->restoreSaveFile(service,file,name,true)).show();
            }).setNegativeButton("Закрыть",null).show();
        }catch(Exception e){alert(message(e));}
    }
    private void restoreSaveFile(IGtaSaves service,File file,String name,boolean replace){
        run("Восстановление сохранения",()->{if(service==null)throw new IOException("Shizuku отключён");try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)){return service.restoreSave(name,fd,replace);}});
    }
    private void showRemoteSaves(){
        if(busy||saveService==null)return;IGtaSaves service=saveService;busy=true;worker.execute(()->{try{String[] names=service.listSaves();ui.post(()->{if(!alive)return;busy=false;if(names==null||names.length==0){alert("Сохранения не найдены в Android/data GTA. Проверь путь или выбери файл вручную.");return;}new AlertDialog.Builder(this).setTitle("Shizuku · сохранения").setItems(names,(d,w)->new AlertDialog.Builder(this).setTitle("Копировать "+names[w]+"?").setMessage("Полностью закрой GTA. Исходный файл не меняется.").setNegativeButton("Отмена",null).setPositiveButton("Копировать",(q,k)->run("Копирование",()->{String name=names[w];if(!name.matches("(?i)GTASAsf[0-9]{1,3}\\.b"))throw new IOException("Недопустимое имя");File f=new File(backupDir(),System.currentTimeMillis()+"_"+name);try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(service.readSave(name));OutputStream out=new FileOutputStream(f)){ArchiveSupport.copy(in,out,16L*1024*1024);}catch(Exception e){f.delete();throw e;}if(f.length()==0){f.delete();throw new IOException("Пустой файл");}return "Копия создана. Экспортируй через раздел сохранений.";})).show()).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e)+"\nOriginOS может ограничивать доступ ADB. Используй ручное копирование.");}});}});
    }
    private void analyzeMixed(Uri uri){
        busy=true;ProgressDialog loading=ProgressDialog.show(this,"Анализ архива","Определение компонентов…",true,false);
        worker.execute(()->{MixedImport m=null;MixedImport.Plan p=null;try{
            String name=null;try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}if(name==null)throw new IOException("Нет имени архива");
            m=new MixedImport(engine(),Environment.getExternalStorageDirectory().toPath());try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет доступа");p=m.analyze(in,name);}
            MixedImport manager=m;MixedImport.Plan plan=p;ui.post(()->{if(!alive){new Thread(()->{try{manager.discard(plan);}catch(Exception ignored){}}).start();return;}loading.dismiss();mixedPreview(manager,plan);});
        }catch(Exception e){if(m!=null&&p!=null)try{m.discard(p);}catch(Exception ignored){}ui.post(()->{if(alive){loading.dismiss();busy=false;alert(message(e));}});}});
    }
    private void mixedPreview(MixedImport m,MixedImport.Plan p){
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(16),dp(8),dp(16),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(form);
        form.addView(text(p.report(),13,0xffdddddd));
        CheckBox assets=new CheckBox(this),cleo=new CheckBox(this),lua=new CheckBox(this);CheckBox[] boxes={assets,cleo,lua};
        int[] sizes={p.assets.size(),p.cleo.size(),p.lua.size()};String[] labels={"Игровые файлы","CLEO (доверенный код)","Lua (доверенный код)"};
        for(int i=0;i<3;i++){boxes[i].setText(labels[i]+" · "+sizes[i]);boxes[i].setEnabled(sizes[i]>0);boxes[i].setChecked(i==0&&sizes[i]>0);form.addView(boxes[i]);}
        form.addView(text("Компоненты импортируются отключёнными. Нативные библиотеки не устанавливаются. Перед импортом закрой GTA.",13,0xffaaaaaa));
        Runnable discard=()->run("Очистка",()->{m.discard(p);return null;});
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Смешанный архив").setView(scroll).setNegativeButton("Отмена",(d,w)->discard.run()).setOnCancelListener(d->discard.run());
        if(p.available())b.setPositiveButton("GTA закрыта, импорт",(d,w)->run("Импорт компонентов",()->{try{return m.install(p,assets.isChecked(),cleo.isChecked(),lua.isChecked());}finally{m.discard(p);}}));
        b.show();
    }
    private File downloads(){return new File(getFilesDir(),"mod-downloads");}
    private void downloadPrompt(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(16),dp(8),dp(16),dp(8));
        EditText url=new EditText(this),name=new EditText(this),sha=new EditText(this);url.setHint("Прямая HTTPS-ссылка");url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);name.setHint("Имя архива, например skins.zip");sha.setHint("SHA-256 (необязательно)");sha.setSingleLine(true);
        l.addView(url);l.addView(name);l.addView(sha);l.addView(text("До 1 ГиБ. Только ZIP/RAR/7Z; страницы сайтов не скачиваются как моды. Без SHA-256 происхождение не проверено.",13,0xffaaaaaa));
        new AlertDialog.Builder(this).setTitle("Загрузить мод").setView(l).setNegativeButton("Отмена",null).setPositiveButton("Скачать",(d,w)->downloadMod(url.getText().toString(),name.getText().toString(),sha.getText().toString())).show();
    }
    private void downloadMod(String url,String name,String sha){
        try{ModDownloads.url(url);ModDownloads.archiveName(name);ModDownloads.hash(sha);}catch(Exception e){alert(message(e));return;}
        busy=true;Updates.Control c=new Updates.Control();updateControl=c;ProgressDialog p=new ProgressDialog(this);p.setTitle("Загрузка мода");p.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);p.setMax(100);p.setCancelable(false);p.setMessage("Подключение…");p.setButton(DialogInterface.BUTTON_NEGATIVE,"Отменить",(DialogInterface.OnClickListener)null);p.show();p.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{c.action=2;p.setMessage("Отмена…");p.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);});
        worker.execute(()->{try{long[] last={0};File file=ModDownloads.download(downloads(),url,name,sha,c,(done,total)->{long now=SystemClock.elapsedRealtime();if(now-last[0]<200&&done!=total)return;last[0]=now;ui.post(()->{if(alive&&c.action==0){p.setIndeterminate(total<=0);if(total>0)p.setProgress((int)(done*100/total));p.setMessage(formatBytes(done)+(total>0?" / "+formatBytes(total):""));}});});
            ui.post(()->{if(!alive)return;p.dismiss();busy=false;updateControl=null;new AlertDialog.Builder(this).setTitle("Архив скачан").setMessage(file.getName()+" · "+formatBytes(file.length())+"\n"+(sha.trim().isEmpty()?"SHA-256 источника не указан.":"SHA-256 совпадает.")).setNegativeButton("Закрыть",null).setPositiveButton("Установить",(d,w)->analyzeDownloaded(file)).show();});
        }catch(Exception e){ui.post(()->{if(alive){p.dismiss();busy=false;updateControl=null;alert(c.action==2?"Загрузка отменена":message(e));}});}});
    }
    private void downloadList(){List<File> files=ModDownloads.list(downloads());if(files.isEmpty()){alert("Нет скачанных архивов");return;}String[] names=files.stream().map(x->x.getName()+" · "+formatBytes(x.length())).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Скачанные архивы").setItems(names,(d,w)->new AlertDialog.Builder(this).setTitle(files.get(w).getName()).setItems(new String[]{"Автоматически установить","Удалить архив"},(q,k)->{if(k==0)analyzeDownloaded(files.get(w));else new AlertDialog.Builder(this).setTitle("Удалить архив?").setMessage("Установленные моды не затрагиваются.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(z,t)->{if(!files.get(w).delete())alert("Не удалось удалить");else downloadList();}).show();}).show()).setNegativeButton("Закрыть",null).show();
    }
    private void analyzeDownloaded(File file){
        startActivity(new Intent(this,AutoInstallActivity.class).putExtra("download",file.getAbsolutePath()));
    }
    private void snapshotPrompt(){
        new AlertDialog.Builder(this).setTitle("Снимок доступных данных").setMessage((amlMode()?"Экспорт Android_unprotected/data GTA и cleo/sa. APK и OBB не включены.":"Экспорт GTASA и Android/media. APK и OBB не включены.")+" До 16 ГиБ. Закрой игру и сохрани ZIP вне этих папок.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"GMM-snapshot-"+System.currentTimeMillis()+".zip"),GAME_SNAPSHOT)).show();
    }
    private void snapshot(Uri uri){
        run("Снимок GTA",()->{if(!access())throw new IOException("Нет доступа ко всем файлам");Map<String,Path> roots=amlMode()?paths().snapshotRoots():new LinkedHashMap<>();if(!amlMode()){roots.put("GTASA",gameRoot().toRealPath());roots.put("Android-media-GTA",paths().storage.resolve("Android/media/com.rockstargames.gtasa"));}
            List<GameSnapshot.Entry> entries=GameSnapshot.scan(roots);
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Нет доступа к файлу");return GameSnapshot.write(entries,out);}catch(IOException e){throw new IOException("Снимок не завершён. Удали неполный ZIP. "+e.getMessage(),e);}
        });
    }
    private void chooseSpecial(boolean nativeCode){
        new AlertDialog.Builder(this).setTitle(nativeCode?(amlMode()?"ARM64-плагин AML":"ARM64-плагин для std.asi"):"Извлечение из PC IMG VER2").setMessage(nativeCode?"Только доверенный .so, предназначенный для установленной версии GTA ARM64 и её загрузчика. Файл будет добавлен в отключённые моды. Несовместимый код способен вызвать вылеты или изменить сохранения. Не устанавливает DLL/ASI Windows.":"Извлечение DFF/TXD в отключённый мод, без изменения IMG. До 4 ГиБ исходного архива и 1 ГиБ извлечённых файлов. Не портирует исполняемый код.").setNegativeButton("Отмена",null).setPositiveButton("Выбрать",(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),nativeCode?NATIVE_IMPORT:IMG_IMPORT)).show();
    }
    private void importSpecial(Uri uri,boolean nativeCode){
        run(nativeCode?"Проверка ARM64":"Извлечение IMG",()->{String name=null;try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}if(name==null)throw new IOException("Нет имени файла");try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет доступа");return nativeCode?NativeImport.installDisabled(engine(),name,in):ImgImport.importAssets(engine(),in,name);}});
    }
    private void restoreSnapshotPrompt(){
        new AlertDialog.Builder(this).setTitle("Восстановить снимок GMM").setMessage("Восстанавливаются только отсутствующие файлы текущего формата GTA. Скрипты, библиотеки и служебное состояние менеджера пропускаются. Закрой игру.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),SNAPSHOT_RESTORE)).show();
    }
    private void analyzeSnapshot(Uri uri){
        busy=true;ProgressDialog dialog=ProgressDialog.show(this,"Анализ снимка","Проверка и распаковка…",true,false);
        worker.execute(()->{try{ModEngine e=engine();Map<String,Path> roots=e.aml!=null?paths().snapshotRoots():new LinkedHashMap<>();if(e.aml==null){roots.put("GTASA",e.root);Path media=paths().storage.resolve("Android/media/com.rockstargames.gtasa");Files.createDirectories(media);roots.put("Android-media-GTA",media);}
            SnapshotRestore.Plan p;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет доступа");p=SnapshotRestore.analyze(e.staging,roots,in);}
            ui.post(()->{if(!alive){new Thread(()->{try{SnapshotRestore.discard(p);}catch(Exception ignored){}}).start();return;}dialog.dismiss();Runnable discard=()->run("Очистка",()->{SnapshotRestore.discard(p);return null;});AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("План восстановления").setMessage(p.report()).setNegativeButton("Отмена",(d,w)->discard.run()).setOnCancelListener(d->discard.run());if(!p.files.isEmpty())b.setPositiveButton("Восстановить",(d,w)->run("Восстановление",()->{try{return SnapshotRestore.restore(p);}finally{SnapshotRestore.discard(p);}}));b.show();});
        }catch(Exception e){ui.post(()->{if(alive){dialog.dismiss();busy=false;alert(message(e));}});}});
    }
    private void catalogSearch(){
        EditText q=new EditText(this);q.setSingleLine(true);q.setHint("Например: скины, транспорт, CLEO");
        new AlertDialog.Builder(this).setTitle("Поиск источников").setView(q).setNegativeButton("Отмена",null).setPositiveButton("Найти",(d,w)->{
            String query=q.getText().toString().trim();if(query.isEmpty()){catalog();return;}
            List<String[]> rows=CatalogIndex.search(query);if(rows.isEmpty()){alert("В локальном каталоге нет совпадений. Используй категории или прямую ссылку.");return;}
            String[] names=rows.stream().map(x->x[0]+"\n"+x[1]).toArray(String[]::new);
            new AlertDialog.Builder(this).setTitle("Источники · "+rows.size()).setItems(names,(x,i)->browser(rows.get(i)[2])).setNegativeButton("Закрыть",null).show();
        }).show();
    }
    private void githubSearch(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Например: modloader, radar, cleo");
        new AlertDialog.Builder(this).setTitle("Поиск модов в GitHub").setView(field).setMessage("Поиск публичных репозиториев GTA Android. Совместимость модов не подтверждается автоматически.").setNegativeButton("Отмена",null).setPositiveButton("Найти",(d,w)->{
            String query=field.getText().toString();busy=true;ProgressDialog progress=ProgressDialog.show(this,"GitHub","Поиск репозиториев…",true,false);
            worker.execute(()->{try{List<GithubCatalog.Repo> repos=GithubCatalog.search(query);ui.post(()->{if(!alive)return;progress.dismiss();busy=false;if(repos.isEmpty()){alert("Ничего не найдено");return;}String[] rows=repos.stream().map(r->r.name+" · ★ "+r.stars+"\n"+r.description).toArray(String[]::new);new AlertDialog.Builder(this).setTitle("Репозитории · "+rows.length).setItems(rows,(q,k)->githubRepo(repos.get(k).name)).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){progress.dismiss();busy=false;alert(message(e));}});}});
        }).show();
    }
    private void githubRepo(String repo){
        new AlertDialog.Builder(this).setTitle(repo).setItems(new String[]{"Архивы стабильных релизов","Открыть репозиторий"},(d,w)->{if(w==1){browser("https://github.com/"+repo);return;}
            busy=true;ProgressDialog p=ProgressDialog.show(this,"GitHub","Чтение релизов…",true,false);
            worker.execute(()->{try{List<GithubCatalog.Asset> assets=GithubCatalog.assets(repo);ui.post(()->{if(!alive)return;p.dismiss();busy=false;if(assets.isEmpty()){alert("В последних стабильных релизах нет ZIP/RAR/7Z до 1 ГиБ");return;}String[] rows=assets.stream().map(x->x.tag+" · "+x.name+" · "+formatBytes(x.size)).toArray(String[]::new);
                new AlertDialog.Builder(this).setTitle("Архивы").setItems(rows,(q,k)->{GithubCatalog.Asset x=assets.get(k);new AlertDialog.Builder(this).setTitle(x.name).setMessage("Источник: "+repo+"\n"+formatBytes(x.size)+"\n"+(x.sha.isEmpty()?"SHA-256 источника отсутствует.":"SHA-256 будет проверен.")+"\nПосле загрузки проверь состав архива.").setNegativeButton("Отмена",null).setPositiveButton("Скачать",(z,t)->downloadMod(x.url,x.name,x.sha)).show();}).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){p.dismiss();busy=false;alert(message(e));}});}});
        }).setNegativeButton("Закрыть",null).show();
    }
    private void protectedExportConnect(){if(amlMode()){if(!access()){alert("Разреши доступ ко всем файлам на главной.");return;}exportGamePrompt(true);return;}protectedExportRequested=true;shizukuSaves();}
    private void exportGamePrompt(boolean protectedFiles){
        new AlertDialog.Builder(this).setTitle(protectedFiles?(amlMode()?"Экспорт Android_unprotected и OBB":"Экспорт Android/data и OBB"):"Экспорт установленной GTA")
            .setMessage(protectedFiles?(amlMode()?"Прямое чтение Android_unprotected/data, OBB и CLEO. Shizuku не требуется. Закрой GTA; ZIP сохрани вне папок игры. До 16 ГиБ.":"Shizuku читает только внешние каталоги GTA. Внутренний /data/data не включён. Закрой GTA. Сохраняй ZIP вне каталогов игры. До 16 ГиБ."):"Копия установленного base.apk и всех split APK без изменения подписи. Не включает данные или OBB. Храни для личного резервирования; восстановление вручную.")
            .setNegativeButton("Отмена",null).setPositiveButton("Выбрать место",(d,w)->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,(protectedFiles?"GTA-protected-":"GTA-apk-")+System.currentTimeMillis()+".zip"),protectedFiles?PROTECTED_EXPORT:APK_EXPORT)).show();
    }
    private void exportGame(Uri uri,boolean protectedFiles){
        IGtaSaves service=saveService;
        run("Экспорт игры",()->{try{
            if(protectedFiles){if(amlMode()){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Нет доступа к файлу");return GameExport.unprotectedFiles(paths(),out);}}if(service==null)throw new IOException("Shizuku не подключён");try(ParcelFileDescriptor output=getContentResolver().openFileDescriptor(uri,"wt")){if(output==null)throw new IOException("Нет доступа к файлу");return service.exportProtected(output);}}
            android.content.pm.ApplicationInfo info=getPackageManager().getApplicationInfo("com.rockstargames.gtasa",0);
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Нет доступа к файлу");return GameExport.apks(info.sourceDir,info.splitSourceDirs,version(),out);}
        }catch(Exception e){throw new IOException("Экспорт не завершён. Удали неполный ZIP. "+message(e),e);}});
    }
    private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,PICK);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==APK_EXPORT||request==PROTECTED_EXPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy)exportGame(data.getData(),request==PROTECTED_EXPORT);return;}if(request==SNAPSHOT_RESTORE||request==IMG_IMPORT||request==NATIVE_IMPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){if(request==SNAPSHOT_RESTORE)analyzeSnapshot(data.getData());else importSpecial(data.getData(),request==NATIVE_IMPORT);}return;}if(request==GAME_SNAPSHOT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy)snapshot(data.getData());return;}if(request==MIXED_IMPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy)analyzeMixed(data.getData());return;}if(request==LUA_IMPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){Uri uri=data.getData();run("Импорт Lua",()->{String name=null;try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет файла");lua().add(name,in);}return "Lua установлен. Перезапусти GTA; совместимость не гарантирована.";});}return;}if(request==MOD_BACKUP||request==MOD_RESTORE){modBackupResult(request,result,data);return;}if(request==ELF_INSPECT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){Uri uri=data.getData();run("Проверка заголовка",()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Файл недоступен");return BinaryInspector.inspect(in);}});}return;}if(request==CLEO_IMPORT){cleoResult(result,data);return;}if(request==SAVE_IMPORT||request==SAVE_EXPORT){saveResult(request,result,data);return;}if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null||busy)return;Uri u=data.getData();busy=true;ProgressDialog progress=ProgressDialog.show(this,"Анализ","Чтение и проверка файлов…",true,false);worker.execute(()->{ModEngine e=null;ModEngine.Plan p=null;try{String name="mod";try(android.database.Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}if(name==null)throw new IOException("Не удалось определить имя файла");e=engine();try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Файл недоступен");p=ArchiveSupport.analyze(e,in,name);}ModEngine f=e;ModEngine.Plan plan=p;ui.post(()->{if(!alive){workerCleanup(f,plan);return;}progress.dismiss();preview(f,plan);});}catch(Exception ex){if(e!=null&&p!=null)try{e.discard(p);}catch(Exception ignored){}ui.post(()->{if(alive){progress.dismiss();busy=false;alert(message(ex));}});}});}
    private void workerCleanup(ModEngine e,ModEngine.Plan p){new Thread(()->{try{e.discard(p);}catch(Exception ignored){}}).start();}
    private void preview(ModEngine e,ModEngine.Plan p){AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(p.name).setMessage(p.report()+"\nПеред установкой полностью закрой игру. Прямой перенос файлов не гарантирует их совместимость.").setNegativeButton("Отмена",(d,w)->discard(e,p));if(p.canInstall())b.setPositiveButton("Установить",(d,w)->{new AlertDialog.Builder(this).setTitle("GTA полностью закрыта?").setMessage("Подтверди, что игра остановлена. Файлы будут установлены по подтверждённым путям с резервированием.").setPositiveButton("Да, установить",(q,k)->run("Установка",()->{try{if(e.aml!=null)ConflictGuard.check(e,p,null);String id=e.install(p);return "Установлено: "+id+"\nПерезапусти GTA.";}catch(IOException ex){try{e.discard(p);}catch(IOException cleanup){ex.addSuppressed(cleanup);}throw ex;}})).setNegativeButton("Отмена",(q,k)->discard(e,p)).setOnCancelListener(q->discard(e,p)).show();});b.setOnCancelListener(d->discard(e,p)).show();}
    private void discard(ModEngine e,ModEngine.Plan p){run("Очистка",()->{e.discard(p);return null;});}
    private void browser(String url){startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
    private void diagnostics(){
        run("Диагностика",()->{String dir=null;try{dir=getPackageManager().getApplicationInfo("com.rockstargames.gtasa",0).nativeLibraryDir;}catch(Exception ignored){}
            return LoaderDiagnostics.report(engine(),Environment.getExternalStorageDirectory().toPath(),dir,version(),String.join(", ",Build.SUPPORTED_ABIS));
        });
    }
    private void safeModeMenu(){
        new AlertDialog.Builder(this).setTitle("Безопасный режим").setItems(new String[]{"Отключить моды, CLEO и Lua менеджера","Восстановить предыдущий набор"},(d,w)->new AlertDialog.Builder(this).setTitle("GTA полностью закрыта?").setMessage(w==0?"Будет создан журнал активных компонентов GMM. Сторонние файлы не меняются.":"Будут включены только компоненты, записанные в журнал до отключения.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(q,k)->run("Безопасный режим",()->{SafeMode m=new SafeMode(engine(),Environment.getExternalStorageDirectory().toPath());return w==0?m.enter():m.restore();})).show()).setNegativeButton("Закрыть",null).show();
    }
    private void configRecovery(){
        if(amlMode()){alert("В AML конфигурации находятся в "+paths().configs+". Отключение управляемого пакета восстанавливает исходные файлы. Для внешних конфигураций используй снимок данных.");return;}
        busy=true;worker.execute(()->{try{List<String> names=new ModPriority(engine()).backups();ui.post(()->{if(!alive)return;busy=false;if(names.isEmpty()){alert("Нет резервных копий INI");return;}new AlertDialog.Builder(this).setTitle("Копии modloader.ini").setItems(names.toArray(new String[0]),(d,w)->new AlertDialog.Builder(this).setTitle("Вернуть конфигурацию?").setMessage("Полностью закрой GTA. Текущая конфигурация сохранится в отдельной копии. Все изменения INI после выбранной копии будут отменены.").setNegativeButton("Отмена",null).setPositiveButton("Восстановить",(q,k)->run("Восстановление INI",()->new ModPriority(engine()).restore(names.get(w)))).show()).setNegativeButton("Закрыть",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});
    }
    private void quickToggle(ModListModel.Entry entry){
        ModPanel panel=modPanel;
        if(busy||panel==null||!panel.current()||!panel.model.contains(entry))return;
        final String name=entry.name;final boolean off=entry.disabled;
        final long revision=++panel.revision;
        Set<String> known=panel.known();
        busy=true;panel.pending=entry;panel.auditing=true;panel.refresh(true);
        worker.execute(()->{
            ModEngine e=null;String failure=null,readError=null;boolean changed=false;ModSnapshot state=null;
            try{
                e=engine();
                if(e.aml!=null&&AmlExternal.isId(name))new AmlExternal(e).toggle(name,off);
                else{if(off)NativeImport.checkActivation(e,e.disabled.resolve(name));ConflictGuard.moveState(e,name,off);}
                changed=true;
            }catch(Exception ex){failure=message(ex);}
            try{if(e==null)e=engine();state=readModSnapshot(e,known);}
            catch(Exception ex){readError=message(ex);}
            final ModSnapshot snapshot=state;final String error=failure,listError=readError;final boolean committed=changed;
            ui.post(()->{
                if(!alive)return;busy=false;
                if(!panel.current()||revision!=panel.revision)return;
                panel.pending=null;
                if(snapshot!=null)panel.apply(snapshot);
                else if(committed)entry.disabled=!off;
                panel.listError=listError;panel.refresh(true);
                if(error!=null)alert(error);
                else if(listError!=null)alert("Мод переключён, но список не удалось проверить: "+listError);
            });
            if(e!=null)panel.audit(e,revision);
            else panel.auditFailed(revision,"Каталог игры недоступен");
        });
    }
    private void modMenu(ModListModel.Entry entry){
        String n=entry.name;boolean state=entry.disabled;
        boolean own=n.startsWith(ModEngine.PREFIX);List<String> actions=new ArrayList<>();actions.add("Состав и размер");actions.add(state?"Включить":"Отключить");if(own)actions.add("В корзину (обратимо)");
        new AlertDialog.Builder(this).setTitle(n).setItems(actions.toArray(new String[0]),(d,w)->{
            if(w==0)run("Состав мода",()->modDetails(n,state));else if(w==1)quickToggle(entry);
            else new AlertDialog.Builder(this).setTitle("Переместить в корзину?").setMessage("Закрой GTA. Мод можно восстановить в отключённые.").setNegativeButton("Отмена",null).setPositiveButton("Переместить",(q,k)->run("Корзина",()->{engine().remove(n,state);return "Мод в корзине";})).show();
        }).show();
    }
    private String modDetails(String n,boolean state)throws IOException{
        ModEngine e=engine();if(e.aml!=null&&AmlExternal.isId(n)){AmlExternal.Entry x=new AmlExternal(e).find(n,state);return x.name+"\n"+x.file+"\n"+formatBytes(Files.size(x.file))+"\n"+(state?"Отключён":"Активен");}if(!ConflictGuard.switchable(n))throw new IOException("Служебный каталог");Path p=(state?e.disabled:e.mods).resolve(n);if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Мод не найден");
        long bytes=0;int count=0;List<String> names=new ArrayList<>();try(var files=Files.walk(p)){for(Path x:(Iterable<Path>)files::iterator){if(!Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS))continue;if(++count>100000)throw new IOException("Лимит 100000 файлов");bytes+=Files.size(x);if(names.size()<100)names.add(p.relativize(x).toString());}}
        return n+"\n"+(state?"Отключён":"Активен")+"\nФайлов: "+count+"\nРазмер: "+formatBytes(bytes)+"\n\n"+String.join("\n",names)+(count>100?"\n… показано 100 файлов":"");
    }
    private void bulkMods(){
        busy=true;worker.execute(()->{try{ModEngine e=engine();List<InstallHistory.Item> items=new ArrayList<>();List<String> labels=new ArrayList<>();Set<String> seen=new HashSet<>();
            ModListModel order=new ModListModel();order.reconcile(e.list(false),e.list(true));
            for(ModListModel.Entry item:order.entries()){String n=item.name;if(n.startsWith(ModEngine.PREFIX)&&seen.add(n)){items.add(new InstallHistory.Item("mod",n));labels.add(n+" · "+(item.disabled?"отключён":"активен"));}}
            ui.post(()->{if(!alive)return;busy=false;if(items.isEmpty()){alert("Нет управляемых модов");return;}
                boolean[] chosen=new boolean[items.size()];AlertDialog d=new AlertDialog.Builder(this).setTitle("Выбери моды").setMultiChoiceItems(labels.toArray(new String[0]),chosen,(q,k,v)->chosen[k]=v)
                    .setNegativeButton("Отмена",null).setNeutralButton("Все",null).setPositiveButton("Действие",(q,k)->{List<InstallHistory.Item> selected=new ArrayList<>();for(int i=0;i<chosen.length;i++)if(chosen[i])selected.add(items.get(i));if(selected.isEmpty()){alert("Ничего не выбрано");return;}bulkAction(selected);}).create();
                d.show();d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{Arrays.fill(chosen,true);for(int i=0;i<chosen.length;i++)d.getListView().setItemChecked(i,true);});
            });
        }catch(Exception ex){ui.post(()->{if(alive){busy=false;alert(message(ex));}});}});
    }
    private void bulkAction(List<InstallHistory.Item> items){
        new AlertDialog.Builder(this).setTitle("Выбрано: "+items.size()).setItems(new String[]{"Включить","Отключить","В корзину"},(d,w)->new AlertDialog.Builder(this).setTitle("GTA закрыта?").setMessage("Действие затронет только выбранные папки GMM. Удаление обратимо через корзину.").setNegativeButton("Отмена",null).setPositiveButton("Выполнить",(q,k)->run("Массовое управление",()->w==2?InstallHistory.trash(engine(),items):InstallHistory.change(engine(),Environment.getExternalStorageDirectory().toPath(),items,w==0))).show()).setNegativeButton("Закрыть",null).show();
    }
    private void installHistory(){
        busy=true;worker.execute(()->{try{List<InstallHistory.Receipt> rows=new InstallHistory(historyDir().toPath()).list();
            ui.post(()->{if(!alive)return;busy=false;if(rows.isEmpty()){alert("История пуста. Здесь появятся новые автоустановки.");return;}
                String[] names=rows.stream().map(x->x.title+" · "+x.items.size()+" компонентов").toArray(String[]::new);
                new AlertDialog.Builder(this).setTitle("История (до 300 последних пакетов)").setItems(names,(d,w)->{InstallHistory.Receipt receipt=rows.get(w);StringBuilder s=new StringBuilder("Компонентов: "+receipt.items.size()+"\n");for(int i=0;i<Math.min(80,receipt.items.size());i++){InstallHistory.Item item=receipt.items.get(i);s.append(item.type).append(" / ").append(item.name).append('\n');}
                    s.append("\nЗакрой GTA. Откат отключает компоненты этого пакета, не удаляет их.");
                    new AlertDialog.Builder(this).setTitle(receipt.title).setMessage(s.toString()).setNegativeButton("Закрыть",null).setNeutralButton("Откат",(q,k)->run("Откат пакета",()->InstallHistory.change(engine(),Environment.getExternalStorageDirectory().toPath(),receipt.items,false))).setPositiveButton("Включить",(q,k)->run("Включение пакета",()->InstallHistory.change(engine(),Environment.getExternalStorageDirectory().toPath(),receipt.items,true))).show();
                }).setNegativeButton("Закрыть",null).show();
            });
        }catch(Exception ex){ui.post(()->{if(alive){busy=false;alert(message(ex));}});}});
    }
    private void trash(){
        busy=true;worker.execute(()->{try{List<String> list=engine().trashList();ui.post(()->{if(!alive)return;busy=false;if(list.isEmpty()){alert("Корзина пуста");return;}new AlertDialog.Builder(this).setTitle("Восстановить в отключённые").setItems(list.toArray(new String[0]),(d,w)->run("Восстановление",()->"Восстановлено: "+engine().restoreTrash(list.get(w)))).setNegativeButton("Отмена",null).show();});}catch(Exception e){ui.post(()->{if(alive){busy=false;alert(message(e));}});}});
    }
    private void chooseSave(){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),SAVE_IMPORT);}
    private File backupDir()throws IOException{File d=new File(getFilesDir(),amlMode()?"saves-210":"saves");if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Нет папки");return d;}
    private void chooseBackup(){
        try{File[] files=backupDir().listFiles();if(files==null||files.length==0){alert("Резервных копий нет");return;}Arrays.sort(files,Comparator.comparing(File::getName).reversed());String[] names=Arrays.stream(files).map(File::getName).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Выбери копию для экспорта").setItems(names,(d,w)->{exportSave=files[w];String name=exportSave.getName();name=name.substring(name.indexOf('_')+1);startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,name),SAVE_EXPORT);}).show();
        }catch(Exception e){alert(message(e));}
    }
    private void saveResult(int request,int result,Intent data){
        if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==SAVE_IMPORT)run("Копирование сохранения",()->{
            String name=null;try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}
            if(name==null||!name.matches("(?i)GTASAsf[0-9]+\\.b"))throw new IOException("Выбери GTASAsf*.b");
            File f=new File(backupDir(),System.currentTimeMillis()+"_"+name);try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){if(in==null)throw new IOException("Нет доступа");ArchiveSupport.copy(in,out,16L*1024*1024);}catch(Exception ex){f.delete();throw ex;}
            if(f.length()==0){f.delete();throw new IOException("Пустой файл");}return "Копия создана: "+f.getName()+"\nДля восстановления экспортируй и перенеси файл в папку сохранений при закрытой игре.";
        });else if(exportSave!=null){File f=exportSave;exportSave=null;run("Экспорт",()->{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Нет доступа");ArchiveSupport.copy(in,out,16L*1024*1024);}return "Копия экспортирована";});}
    }
    private void updateSettings(){
        String[] names={"Выключена","1 час","3 часа","6 часов","12 часов","24 часа","3 дня","7 дней"};
        new AlertDialog.Builder(this).setTitle("Фоновая проверка обновлений").setSingleChoiceItems(names,UpdateWorker.selection(this),(d,n)->{
            UpdateWorker.configure(this,n);d.dismiss();render();
            if(n>0&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},103);
        }).setNegativeButton("Закрыть",null).show();
    }
    private void checkUpdate(){
        busy=true;ProgressDialog p=ProgressDialog.show(this,"Обновления","Проверка GitHub…",true,false);worker.execute(()->{try{Updates.Release r=Updates.latest();ui.post(()->{if(!alive)return;p.dismiss();busy=false;if(r==null){alert("Подписанных релизов пока нет");return;}if(!Updates.newer(r.tag,BuildConfig.VERSION_NAME)){alert("Установлена актуальная версия");return;}new AlertDialog.Builder(this).setTitle("Доступно "+r.tag).setMessage("Размер: "+formatBytes(r.size)+"\nСкачано ранее: "+formatBytes(Updates.saved(this,r))+"\nПроверяются SHA-256, пакет и подпись APK.").setNegativeButton("Отмена",null).setPositiveButton("Скачать",(d,w)->downloadUpdate(r)).show();});}catch(Exception e){ui.post(()->{if(alive){p.dismiss();busy=false;alert(message(e));}});}});
    }
    private String formatBytes(long size){return String.format(Locale.ROOT,"%.2f МБ",size/1048576.0);}
    private void downloadUpdate(Updates.Release r){
        if(busy)return;
        busy=true;Updates.Control control=new Updates.Control();updateControl=control;
        ProgressDialog p=new ProgressDialog(this);p.setTitle("Обновление "+r.tag);p.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);p.setMax(100);p.setCancelable(false);p.setMessage("Подключение…");
        p.setButton(DialogInterface.BUTTON_NEGATIVE,"Пауза",(DialogInterface.OnClickListener)null);
        p.setButton(DialogInterface.BUTTON_NEUTRAL,"Отменить",(DialogInterface.OnClickListener)null);p.show();
        p.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{control.action=1;p.setMessage("Приостановка…");p.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);});
        p.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{control.action=2;p.setMessage("Отмена…");p.getButton(DialogInterface.BUTTON_NEUTRAL).setEnabled(false);p.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);});
        worker.execute(()->{
            long[] last={0};try{
                File apk=Updates.download(this,r,control,(done,total,stage)->{
                    long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]<200&&done<total)return;last[0]=now;
                    ui.post(()->{if(alive&&control.action==0){p.setProgress((int)(done*100/total));p.setMessage(stage+"\n"+formatBytes(done)+" / "+formatBytes(total));}});
                });
                ui.post(()->{if(!alive)return;p.dismiss();busy=false;updateControl=null;if(control.action==0)installUpdate(apk);else alert("Загрузка остановлена");});
            }catch(Exception e){ui.post(()->{if(!alive)return;p.dismiss();busy=false;updateControl=null;
                if(control.action==2){alert("Загрузка отменена");return;}
                String status=control.action==1?"Загрузка приостановлена":message(e);
                new AlertDialog.Builder(this).setTitle(status).setMessage("Сохранено: "+formatBytes(Updates.saved(this,r))).setNegativeButton("Закрыть",null).setNeutralButton("Удалить загрузку",(d,w)->{try{Updates.discard(this,r);}catch(Exception ex){alert(message(ex));}}).setPositiveButton("Продолжить",(d,w)->downloadUpdate(r)).show();
            });}
        });
    }
    private void installUpdate(File apk){
        if(!getPackageManager().canRequestPackageInstalls()){
            pendingInstall=apk;
            try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){pendingInstall=null;alert(message(e));}
        }else try{Updates.install(this,apk);}catch(Exception e){alert(message(e));}
    }
    private void confirmToggle(String n,boolean state){new AlertDialog.Builder(this).setTitle(state?"Включить мод?":"Отключить мод?").setMessage(n+"\nПеред изменением полностью закрой GTA.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->run("Перемещение",()->{ModEngine e=engine();if(state)NativeImport.checkActivation(e,e.disabled.resolve(n));e.toggle(n,state);return "Готово. Перезапусти GTA.";})).show();}
    private interface Job{String execute()throws Exception;}
    private void run(String label,Job job){busy=true;ProgressDialog p=ProgressDialog.show(this,label,"Выполняется…",true,false);worker.execute(()->{String result;try{result=job.execute();}catch(Exception e){result=message(e);}String s=result;ui.post(()->{if(!alive)return;p.dismiss();busy=false;if(page==1)refreshModList();else render();if(s!=null)alert(s);});});}
    private void log(){run("Чтение лога",()->{Path path=amlMode()?paths().files.resolve("fastman92limitAdjuster.log"):paths().legacy.resolve("modloader/modloader.log");if(amlMode()&&!Files.isRegularFile(path))path=paths().root.resolve("aml.log");if(!Files.isRegularFile(path))return "Лог загрузчика не найден: "+path;try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"r")){int n=(int)Math.min(f.length(),65536);byte[] b=new byte[n];f.seek(f.length()-n);f.readFully(b);String s=new String(b,java.nio.charset.StandardCharsets.UTF_8);String[] lines=s.split("\n");StringBuilder warnings=new StringBuilder();int count=0;for(String line:lines){String lo=line.toLowerCase(Locale.ROOT);if((lo.contains("error")||lo.contains("failed")||lo.contains("crash")||lo.contains("no handler"))&&count++<30)warnings.append(line).append('\n');}return "Подозрительные строки: "+count+"\n"+warnings+"\nПоследние строки:\n"+s.substring(Math.max(0,s.length()-9000));}});}
    private String message(Exception e){return "Ошибка: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
    private void alert(String s){new AlertDialog.Builder(this).setTitle("GTA SA MOD MANAGER").setMessage(s).setPositiveButton("OK",null).setNeutralButton("Копировать",(d,w)->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GMM",s))).show();}
}
