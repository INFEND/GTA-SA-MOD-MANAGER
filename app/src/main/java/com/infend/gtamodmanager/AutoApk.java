package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
final class AutoApk {
 static final class Plan{
   final Map<String,File> files=new LinkedHashMap<>();
   final Map<String,Map<String,File>> inner=new LinkedHashMap<>();
   final Map<String,File> images=new LinkedHashMap<>();
 }
 static String leaf(String n){return n.substring(n.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);}
 static Map<String,List<String>> index(List<String> targets){Map<String,List<String>> out=new HashMap<>();for(String n:targets)out.computeIfAbsent(leaf(n),k->new ArrayList<>()).add(n);return out;}
 static Plan plan(File apk,Path work,List<RecursiveArchives.Item> items,AutoRouter.Result report,ApkEditor.Progress progress)throws Exception{
   List<String> targets=ApkEditor.entries(apk);Map<String,List<String>> byLeaf=index(targets);Plan p=new Plan();List<RecursiveArchives.Item> unresolved=new ArrayList<>();
   for(RecursiveArchives.Item item:items){
     try{String match=AutoRouter.match(item.path,byLeaf.getOrDefault(leaf(item.path),List.of()));if(match==null){unresolved.add(item);continue;}
       if(p.files.containsKey(match)){report.skip(item.path+" · ресурс APK уже выбран: "+match);continue;}
       if(AutoRouter.isImg(match)){
         try(RandomAccessFile f=new RandomAccessFile(item.file,"r")){ImgImport.table(f);}
       }else if(ImgEditor.supported(match))ImgEditor.validate(item.file,match);
       if(item.file.length()==0)throw new IOException("Пустой ресурс");
       p.files.put(match,item.file);report.line("→ APK / "+match);
     }catch(Exception e){report.skip(item.path+" · "+e.getMessage());}
   }
   List<RecursiveArchives.Item> models=new ArrayList<>();for(var x:unresolved)if(ImgEditor.supported(x.leaf()))models.add(x);else report.skip(x.path+" · нет точного ресурса APK");
   if(models.isEmpty())return p;
   Map<String,List<String>> catalog=new LinkedHashMap<>();
   for(String img:targets)if(AutoRouter.isImg(img)&&!p.files.containsKey(img)){
     File temp=Files.createTempFile(work,"apk-img-",".img").toFile();
     try{progress.step("Индексирование "+img);ApkEditor.extract(apk,img,temp);List<String> names=ImgEditor.list(temp);p.images.put(img,temp);catalog.put(img,names);}
     catch(IOException e){Files.deleteIfExists(temp.toPath());report.line("! IMG недоступен: "+img+" · "+e.getMessage());}
   }
   Map<String,List<String>> modelIndex=new HashMap<>();
   for(var group:catalog.entrySet())for(String n:group.getValue())modelIndex.computeIfAbsent(leaf(n),k->new ArrayList<>()).add(group.getKey()+"/"+n);
   for(var x:models){
     try{
       String target=AutoRouter.match(x.path,modelIndex.getOrDefault(leaf(x.path),List.of()));if(target==null)throw new IOException("Модель не найдена внутри IMG");
       int slash=target.lastIndexOf('/');String img=target.substring(0,slash),name=target.substring(slash+1);ImgEditor.validate(x.file,name);
       Map<String,File> group=p.inner.computeIfAbsent(img,k->new LinkedHashMap<>());if(group.putIfAbsent(name,x.file)!=null)throw new IOException("Повтор замены");
       report.line("→ "+img+" / "+name);
     }catch(Exception e){report.skip(x.path+" · "+e.getMessage());}
   }
   return p;
 }
 static int materialize(Plan p,Path work,ApkEditor.Progress progress)throws IOException{
   int count=p.files.size();
   for(var group:p.inner.entrySet()){File src=p.images.get(group.getKey());File dst=Files.createTempFile(work,"img-result-",".img").toFile();ImgEditor.rebuild(src,dst,group.getValue(),progress);p.files.put(group.getKey(),dst);count+=group.getValue().size();}
   return count;
 }
}
