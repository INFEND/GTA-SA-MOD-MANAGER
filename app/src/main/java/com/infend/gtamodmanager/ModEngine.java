package com.infend.gtamodmanager;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Filesystem-only engine, no Android dependency. Never modifies original GTA assets. */
public final class ModEngine {
    public static final long LIMIT = 1024L * 1024 * 1024;
    static final int MAX_FILES = 10000;
    static final String PREFIX = "GMM_";
    static final Set<String> BLOCKED = Set.of("asi","dll","exe","apk","bat","cmd","sh","jar","dex","so","cs","csi","csa","cleo","lua","luac","scm","img","obb","zip","rar","7z","pwn","js","py","ps1","vbs","msi","com");
    static final Set<String> SAFE = Set.of("dff","txd","png","col","ifp","ipl","ide","cfg","dat","fxt","gxt","fxp","rrr","ini","txt","wav","mp3");
    final Path root, mods, staging, disabled; final AmlDeployment aml;
    public ModEngine(Path gtaRoot) throws IOException {
        root = gtaRoot.toRealPath(); mods = root.resolve("modloader");
        if (!Files.isDirectory(mods, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Папка modloader не найдена. Сначала запусти GTA с загрузчиком.");
        staging = directory(root.resolve("GMM-staging")); disabled = directory(root.resolve("GMM-disabled")); aml=null;
    }
    ModEngine(GamePaths g)throws IOException {
        if(!g.ready())throw new IOException("Не найден каталог GTA 2.10: "+g.files);
        root=g.root.toRealPath();mods=directory(root.resolve("GMM-active"));staging=directory(root.resolve("GMM-staging"));disabled=directory(root.resolve("GMM-disabled"));aml=new AmlDeployment(this,g);
    }
    static Path directory(Path p) throws IOException { Files.createDirectories(p); if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Небезопасная папка: "+p); return p; }
    public static final class Plan {
        final Path dir; public final String name; public final List<String> files=new ArrayList<>(), warnings=new ArrayList<>(), conflicts=new ArrayList<>(), blocked=new ArrayList<>();
        public long bytes; public int entries;
        Plan(Path dir,String name){this.dir=dir;this.name=name;}
        public boolean canInstall(){return !files.isEmpty() && blocked.isEmpty();}
        public String report(){return "Файлов к установке: "+files.size()+"\nРазмер: "+(bytes/1024)+" КБ\n\n"+part("Блокировки",blocked)+part("Предупреждения",warnings)+part("Возможные конфликты",conflicts)+part("Файлы",files);}
        static String part(String title,List<String> a){ if(a.isEmpty())return ""; StringBuilder s=new StringBuilder(title+" ("+a.size()+"):\n"); for(int i=0;i<Math.min(60,a.size());i++)s.append("• ").append(a.get(i)).append('\n'); if(a.size()>60)s.append("… ещё ").append(a.size()-60).append('\n'); return s.append('\n').toString(); }
    }
    static String cleanName(String s){String t=s.replaceFirst("(?i)\\.zip$","").replaceAll("[^\\p{L}\\p{N}_. -]","_").trim(); if(t.isEmpty()||t.equals(".")||t.equals(".."))t="mod";return t.substring(0,Math.min(48,t.length()));}
    static String safePath(String raw) throws IOException {
        String s=raw.replace('\\','/'); if(s.startsWith("/")||s.contains(":")||s.length()>800||s.chars().anyMatch(c->c<32))throw new IOException("Недопустимый путь: "+raw);
        StringJoiner j=new StringJoiner("/"); for(String p:s.split("/")){if(p.isEmpty()||p.equals("."))continue; if(p.equals("..")||p.length()>180||p.startsWith(".")||p.endsWith(" ")||p.endsWith("."))throw new IOException("Недопустимый путь: "+raw);j.add(p);} if(j.length()==0)throw new IOException("Пустой путь");return j.toString();
    }
    /** Known non-game metadata: discard, never create on disk. Validate traversal even for ignored entries. */
    static boolean archiveMetadata(String raw)throws IOException{
        String s=raw.replace('\\','/');
        if(s.startsWith("/")||s.contains(":")||s.length()>800||s.chars().anyMatch(c->c<32))throw new IOException("Недопустимый путь: "+raw);
        boolean metadata=false;
        for(String p:s.split("/")){
            if(p.isEmpty()||p.equals("."))continue;
            if(p.equals("..")||p.length()>180||p.endsWith(" ")||p.endsWith("."))throw new IOException("Недопустимый путь: "+raw);
            String low=p.toLowerCase(Locale.ROOT);
            if(low.equals(".nomedia")||low.equals(".ds_store")||low.equals("__macosx")||low.startsWith("._")||low.equals("thumbs.db")||low.equals("desktop.ini"))metadata=true;
        }
        return metadata;
    }
    static long drainMetadata(InputStream in,long max)throws IOException{
        byte[] b=new byte[8192];long total=0;int n;
        while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Лимит распаковки служебных файлов");}
        return total;
    }
    static String extension(String name){int k=name.lastIndexOf('.');return k<0?"":name.substring(k+1).toLowerCase(Locale.ROOT);}
    static boolean docs(String p){String f=p.substring(p.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);return f.startsWith("readme")||f.startsWith("license")||f.startsWith("changelog")||f.startsWith("credits")||f.startsWith("установка")||f.startsWith("описание");}
    public Plan analyze(InputStream input,String original) throws IOException {
        Path d=Files.createTempDirectory(staging,"import-"); Plan p=new Plan(d,cleanName(original)); Set<String> seen=new HashSet<>();
        try {
            if(original.toLowerCase(Locale.ROOT).endsWith(".zip")){
                try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(input))){ZipEntry e;while((e=z.getNextEntry())!=null){if(++p.entries>MAX_FILES)throw new IOException("Слишком много записей"); if(archiveMetadata(e.getName())){p.bytes+=drainMetadata(z,LIMIT-p.bytes);z.closeEntry();continue;} if(e.isDirectory()){safePath(e.getName());if(z.read()!=-1)throw new IOException("Запись каталога содержит данные");z.closeEntry();continue;} entry(p,seen,e.getName(),z);z.closeEntry();}}
            } else {p.entries=1;entry(p,seen,original,input);}
            if(p.files.isEmpty())p.warnings.add("Нет поддерживаемых игровых файлов");
            findConflicts(p);return p;
        } catch(IOException|RuntimeException e){try{deleteTree(d);}catch(IOException cleanup){e.addSuppressed(cleanup);}throw e;}
    }
    void entry(Plan p,Set<String> seen,String original,InputStream in)throws IOException{
        if(archiveMetadata(original)){p.bytes+=drainMetadata(in,LIMIT-p.bytes);return;}
        String rel=safePath(original);if(aml!=null){String target=AmlRoutes.route(rel,aml.g,ModEngine.extension(rel).equals("ifp")&&AmlRoutes.xkiAnimations(aml.g));if(target==null){p.blocked.add(rel+" (не найден точный путь AML; используй автоустановку)");p.bytes+=drainMetadata(in,LIMIT-p.bytes);return;}rel=target;}String low=rel.toLowerCase(Locale.ROOT);String ext=extension(rel);
        if(!seen.add(low))throw new IOException("Повторяющийся путь: "+rel);
        boolean install=false;
        if(low.startsWith("android/")||low.contains("/android/data/")||low.contains("/android/obb/")||low.contains("/modloader/.data/")||low.endsWith("modloader.ini")||low.endsWith("plugins.ini"))p.blocked.add(rel+" (системный путь)");
        else if(BLOCKED.contains(ext)&&aml==null)p.blocked.add(rel+" (требует ручной проверки/портирования)");
        else if(docs(rel))p.warnings.add(rel+" (документация пропущена)");
        else if(aml==null&&!SAFE.contains(ext))p.blocked.add(rel+" (неизвестный формат)");
        else {install=true; if(Set.of("dat","cfg","ide","ipl","ini","txt","gxt","ifp","txd").contains(ext))p.warnings.add(rel+" (проверить версию/структуру в игре)");}
        Path out=p.dir.resolve(rel).normalize(); if(!out.startsWith(p.dir))throw new IOException("Выход из каталога");
        if(install)Files.createDirectories(out.getParent());
        try(OutputStream o=install?Files.newOutputStream(out,StandardOpenOption.CREATE_NEW):new OutputStream(){public void write(int b){} public void write(byte[] b,int off,int len){}}){
            byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){p.bytes+=n;if(p.bytes>LIMIT)throw new IOException("Лимит распаковки 1 ГиБ");o.write(buf,0,n);}
        }
        if(install){if(aml!=null)AmlRoutes.validateContent(rel,out);p.files.add(rel);if(aml==null&&ext.equals("txd"))p.warnings.add(rel+" (PC TXD: преобразование выполняет std.stream; совместимость не гарантирована)");}
    }
    void findConflicts(Plan p)throws IOException{
        if(aml!=null){for(ConflictGuard.Hit hit:aml.hits(p,null))p.conflicts.add(hit.text());return;}
        Set<String> names=new HashSet<>();for(String file:p.files){String n=Paths.get(file).getFileName().toString().toLowerCase(Locale.ROOT);if(!names.add(n))p.conflicts.add("Повтор имени внутри архива: "+file);}
        try(var paths=Files.walk(mods)){Iterator<Path> it=paths.iterator();while(it.hasNext()){Path x=it.next();Path r=mods.relativize(x);if(r.getNameCount()<2||r.getName(0).toString().startsWith("."))continue;if(Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS)&&names.contains(x.getFileName().toString().toLowerCase(Locale.ROOT)))p.conflicts.add(r.toString());}}
    }
    public String conflictAudit()throws IOException{
        if(aml!=null){Map<String,List<String>> m=aml.audit();StringBuilder r=new StringBuilder("Пакетов с конфликтами/изменениями: "+m.size()+"\n");for(var x:m.entrySet())r.append(x.getKey()).append("\n").append(String.join("\n",x.getValue())).append("\n");return r.toString();}
        Map<String,List<String>> map=new TreeMap<>();int count=0;
        try(var paths=Files.walk(mods)){for(Path x:(Iterable<Path>)paths::iterator){Path rel=mods.relativize(x);if(rel.getNameCount()<2||rel.getName(0).toString().startsWith(".")||rel.getName(0).toString().equalsIgnoreCase("CLEO")||!Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS))continue;
          if(++count>100000)throw new IOException("Лимит проверки 100000 файлов");
          String name=x.getFileName().toString();if(!SAFE.contains(extension(name))||docs(name))continue;
          map.computeIfAbsent(name.toLowerCase(Locale.ROOT),k->new ArrayList<>()).add(rel.toString());}}
        StringBuilder report=new StringBuilder();int groups=0;
        for(var entry:map.entrySet()){if(entry.getValue().size()<2)continue;groups++;if(groups<=100){report.append(entry.getKey()).append(" (").append(entry.getValue().size()).append(")\n");int n=0;for(String x:entry.getValue()){if(n++>=10){report.append("  …\n");break;}report.append("  ").append(x).append('\n');}report.append('\n');}}
        return "Проверено файлов: "+count+"\nСовпадающих имён: "+groups+"\nСовпадение имени не всегда означает конфликт. Приоритет загрузчика не определяется.\n\n"+report+(groups>100?"… показаны первые 100 групп":"");
    }
    public String disableManaged()throws IOException{
        int done=0;List<String> errors=new ArrayList<>();
        for(String n:list(false)){if(!n.startsWith(PREFIX))continue;try{toggle(n,false);done++;}catch(IOException e){errors.add(n+": "+e.getMessage());}}
        return "Отключено управляемых модов: "+done+"\nВнешние моды и CLEO не затронуты.\n"+String.join("\n",errors);
    }
    public String install(Plan p)throws IOException{
        if(!p.canInstall()||!p.dir.getParent().equals(staging)||!Files.isDirectory(p.dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Установка заблокирована");
        String id=PREFIX+p.name+"_"+UUID.randomUUID().toString().substring(0,8);if(aml!=null){Path target=disabled.resolve(id);move(p.dir,target);try{aml.change(id,true);}catch(IOException e){if(!Files.exists(aml.journal,LinkOption.NOFOLLOW_LINKS))try{deleteTree(target);}catch(IOException cleanup){e.addSuppressed(cleanup);}throw e;}return id;}Path target=mods.resolve(id);move(p.dir,target);return id;
    }
    static void move(Path a,Path b)throws IOException{if(Files.exists(b,LinkOption.NOFOLLOW_LINKS))throw new IOException("Папка назначения уже существует");Files.move(a,b,StandardCopyOption.ATOMIC_MOVE);}
    public void discard(Plan p)throws IOException{if(p.dir.getParent().equals(staging))deleteTree(p.dir);}
    public List<String> list(boolean inactive)throws IOException{Path dir=inactive?disabled:mods;List<String> result=new ArrayList<>();try(var items=Files.list(dir)){items.filter(x->Files.isDirectory(x,LinkOption.NOFOLLOW_LINKS)&&!x.getFileName().toString().startsWith(".")).forEach(x->result.add(x.getFileName().toString()));}Collections.sort(result,String.CASE_INSENSITIVE_ORDER);return result;}
    public void toggle(String name,boolean inactive)throws IOException{if(aml!=null){aml.change(name,inactive);return;}if(!name.startsWith(PREFIX)||!safePath(name).equals(name)||name.contains("/"))throw new IOException("Можно управлять только модами GMM");Path from=(inactive?disabled:mods).resolve(name),to=(inactive?mods:disabled).resolve(name);if(!Files.isDirectory(from,LinkOption.NOFOLLOW_LINKS))throw new IOException("Мод не найден");move(from,to);}
    public void remove(String name,boolean inactive)throws IOException{
        if(!name.startsWith(PREFIX)||!safePath(name).equals(name)||name.contains("/"))throw new IOException("Можно удалять только моды GMM");
        if(aml!=null&&!inactive){aml.change(name,false);inactive=true;}Path p=(inactive?disabled:mods).resolve(name);
        if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Мод не найден");
        move(p,directory(root.resolve("GMM-trash")).resolve(name+"_"+UUID.randomUUID()));
    }
    public List<String> trashList()throws IOException{
        List<String> r=new ArrayList<>();try(var items=Files.list(directory(root.resolve("GMM-trash")))){items.filter(x->Files.isDirectory(x,LinkOption.NOFOLLOW_LINKS)).forEach(x->r.add(x.getFileName().toString()));}Collections.sort(r);return r;
    }
    public String restoreTrash(String name)throws IOException{
        if(!name.startsWith(PREFIX)||!safePath(name).equals(name)||name.contains("/")||name.length()<37)throw new IOException("Неверное имя");
        String id=name.substring(0,name.length()-37);
        if(!name.substring(name.length()-37).matches("_[0-9a-f-]{36}"))throw new IOException("Неверное имя");
        Path p=directory(root.resolve("GMM-trash")).resolve(name);if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Мод не найден");
        move(p,disabled.resolve(id));return id;
    }
    static void deleteTree(Path d)throws IOException{if(!Files.exists(d,LinkOption.NOFOLLOW_LINKS))return;try(var paths=Files.walk(d)){for(Path p:(Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
}
