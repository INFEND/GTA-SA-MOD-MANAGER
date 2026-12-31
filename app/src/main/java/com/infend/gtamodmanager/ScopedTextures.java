package com.infend.gtamodmanager;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** XkiLoader PNG overrides use global names. Isolate differing same-name PNGs
 * by changing only verified RenderWare material texture names in supplied DFFs.
 * Never edit the installed game or infer a texture-to-model mapping from names. */
final class ScopedTextures {
 static String scope(String path){
   String[] parts=path.split("/");StringJoiner j=new StringJoiner("/");String nested=null;
   for(int i=0;i<parts.length-1;i++){j.add(parts[i]);if(RecursiveArchives.FORMATS.contains(ModEngine.extension(parts[i])))nested=j.toString();}
   if(nested!=null)return nested.toLowerCase(Locale.ROOT);
   int slash=path.lastIndexOf('/');if(slash<0)return "";
   String parent=path.substring(0,slash);String dir=parent.substring(parent.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
   if(dir.contains("alpha")||dir.contains("gta3.txt")||dir.contains("gta3.tzt")){int at=parent.lastIndexOf('/');parent=at<0?"":parent.substring(0,at);}
   return parent.toLowerCase(Locale.ROOT);
 }
 static String modelName(String path,String leaf){
   // Known packaging typo: only normalize if the actor folder/archive confirms the stem.
   if(!leaf.endsWith("..dff"))return leaf;
   String stem=leaf.substring(0,leaf.length()-5);
   for(String part:path.toLowerCase(Locale.ROOT).split("/"))if(part.equals(stem)||part.equals(stem+".zip"))return stem+".dff";
   return leaf;
 }
 static String alias(String title,String scope,String name){
   return "gmm_"+AutoVersions.hex(AutoVersions.sha().digest((title.toLowerCase(Locale.ROOT)+"\n"+scope+"\n"+name).getBytes(StandardCharsets.UTF_8))).substring(0,24);
 }
 static boolean candidate(RecursiveArchives.Item i)throws IOException{
   String leaf=i.leaf().toLowerCase(Locale.ROOT);if(FontRoutes.route(i.path)!=null||LuaRoutes.context(i.path)||i.path.toLowerCase(Locale.ROOT).contains("/menu/")||!AmlRoutes.pngName(leaf)||!AmlRoutes.allowedSource(i.path))return false;
   String rel=AmlRoutes.route(i.path);
   return rel==null||rel.startsWith("files/textures/")&&!i.path.toLowerCase(Locale.ROOT).contains("files/textures/");
 }
 static List<RecursiveArchives.Item> prepare(List<RecursiveArchives.Item> input,Path work,String title,AutoRouter.Result result)throws IOException{
   Map<String,List<RecursiveArchives.Item>> pngs=new TreeMap<>(),models=new HashMap<>();
   for(var i:input){if(candidate(i))pngs.computeIfAbsent(i.leaf().toLowerCase(Locale.ROOT),k->new ArrayList<>()).add(i);
     else if(ModEngine.extension(i.leaf()).equals("dff")&&AmlRoutes.allowedSource(i.path))models.computeIfAbsent(scope(i.path),k->new ArrayList<>()).add(i);}
   Map<String,Map<String,String>> requests=new HashMap<>();
   Map<String,List<RecursiveArchives.Item>> conflicts=new HashMap<>();
   Set<RecursiveArchives.Item> omit=Collections.newSetFromMap(new IdentityHashMap<>());
   Map<RecursiveArchives.Item,RecursiveArchives.Item> replacements=new IdentityHashMap<>();
   Set<String> reserved=new HashSet<>(pngs.keySet());
   for(var entry:pngs.entrySet()){
     List<RecursiveArchives.Item> all=entry.getValue();if(all.size()<2)continue;
     String leaf=entry.getKey(),name=leaf.substring(0,leaf.length()-4);
     boolean same=true;for(int k=1;k<all.size();k++)if(!ConflictGuard.same(all.get(0).file.toPath(),all.get(k).file.toPath())){same=false;break;}
     if(same){for(int k=1;k<all.size();k++){omit.add(all.get(k));result.line("• Повтор одинаковой текстуры: "+all.get(k).path);}continue;}
     Map<String,List<RecursiveArchives.Item>> perScope=new TreeMap<>();
     for(var i:all)perScope.computeIfAbsent(scope(i.path),k->new ArrayList<>()).add(i);
     for(var part:perScope.entrySet()){
       String context=part.getKey(),key=context+"\n"+name;List<RecursiveArchives.Item> group=part.getValue();boolean valid=true;
       try{for(var i:group){AmlRoutes.validateContent(AmlRoutes.XKI_TEXTURES+leaf,i.file.toPath());if(!ConflictGuard.same(group.get(0).file.toPath(),i.file.toPath()))valid=false;}}
       catch(IOException ex){valid=false;}
       if(!valid){for(var i:group){omit.add(i);result.skip(i.path+" · разные/некорректные PNG внутри одной группы NPC");}continue;}
       String newName=alias(title,context,name);
       if(!reserved.add(newName+".png")){for(var i:group){omit.add(i);result.skip(i.path+" · совпадение имени изолированной текстуры");}continue;}
       requests.computeIfAbsent(context,k->new TreeMap<>()).put(name,newName);conflicts.put(key,group);
     }
   }
   for(var context:requests.entrySet()){
     String scope=context.getKey();Map<String,String> names=context.getValue();Set<String> applied=new HashSet<>();
     Map<RecursiveArchives.Item,RecursiveArchives.Item> staged=new IdentityHashMap<>();String failure=null;
     try{
       List<RecursiveArchives.Item> dffs=models.getOrDefault(scope,List.of());
       for(var dff:dffs){
         if(dff.file.length()>64L*1024*1024)throw new IOException("DFF превышает лимит безопасной обработки 64 МиБ");
         byte[] data=Files.readAllBytes(dff.file.toPath());Set<String> found=new HashSet<>();byte[] changed=rewrite(data,names,found);
         if(found.isEmpty())continue;
         Files.createDirectories(work);Path tmp=Files.createTempFile(work,"dff-",".bin");Files.write(tmp,changed);ImgEditor.validate(tmp.toFile(),dff.leaf());
         staged.put(dff,new RecursiveArchives.Item(dff.path,tmp.toFile()));applied.addAll(found);
       }
     }catch(IOException|RuntimeException ex){failure=ex.getMessage();applied.clear();}
     if(failure==null)replacements.putAll(staged);
     for(var name:names.entrySet()){
       List<RecursiveArchives.Item> group=conflicts.get(scope+"\n"+name.getKey());
       if(applied.contains(name.getKey())){
         var first=group.get(0);String newPath=first.path.substring(0,first.path.lastIndexOf('/')+1)+name.getValue()+".png";
         replacements.put(first,new RecursiveArchives.Item(newPath,first.file));
         result.line("• Изолирована текстура "+first.path+" → "+name.getValue()+".png (ссылка обновлена в DFF)");
         for(int i=1;i<group.size();i++){omit.add(group.get(i));result.line("• Повтор одинаковой текстуры: "+group.get(i).path);}
       }else for(var i:group){omit.add(i);result.skip(i.path+" · конфликт имени PNG; "+(failure==null?"в DFF этой группы нет подтверждённой ссылки":failure));}
     }
   }
   List<RecursiveArchives.Item> out=new ArrayList<>();for(var i:input)if(!omit.contains(i))out.add(replacements.getOrDefault(i,i));return out;
 }
 // RenderWare header: type, payload length, library ID/version (little endian).
 // Only known chunk containers are traversed. All opaque/plugin data stays byte-identical.
 static final Set<Integer> CONTAINERS=Set.of(0x10,0x1a,0x0f,0x08,0x07,0x06);
 static byte[] rewrite(byte[] in,Map<String,String> names,Set<String> found)throws IOException{
   if(in.length<12||get(in,0)!=0x10)throw new IOException("DFF: не поддерживаемая структура Clump");
   return chunks(in,0,in.length,0,false,names,found);
 }
 static int get(byte[] b,int at){return (b[at]&255)|(b[at+1]&255)<<8|(b[at+2]&255)<<16|(b[at+3]&255)<<24;}
 static void put(ByteArrayOutputStream out,int v){out.write(v);out.write(v>>>8);out.write(v>>>16);out.write(v>>>24);}
 static byte[] chunks(byte[] in,int from,int end,int depth,boolean texture,Map<String,String> names,Set<String> found)throws IOException{
   if(depth>16)throw new IOException("DFF: слишком глубокие чанки");
   ByteArrayOutputStream out=new ByteArrayOutputStream(end-from);boolean firstString=true;
   for(int at=from;at<end;){
     if(end-at<12)throw new IOException("DFF: обрезанный заголовок чанка");
     int type=get(in,at),len=get(in,at+4),start=at+12;if(len<0||len>end-start)throw new IOException("DFF: неверный размер чанка");
     int next=start+len;byte[] payload=null;
     if(texture&&type==2&&firstString){
       firstString=false;int zero=start;while(zero<next&&in[zero]!=0)zero++;
       String name=new String(in,start,zero-start,StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT),replacement=names.get(name);
       if(replacement!=null){byte[] bytes=replacement.getBytes(StandardCharsets.US_ASCII);payload=Arrays.copyOf(bytes,(bytes.length+4)&~3);found.add(name);}
     }else if(CONTAINERS.contains(type))payload=chunks(in,start,next,depth+1,type==0x06,names,found);
     if(payload==null)out.write(in,at,12+len);else{put(out,type);put(out,payload.length);put(out,get(in,at+8));out.write(payload,0,payload.length);}
     at=next;
   }return out.toByteArray();
 }
}
