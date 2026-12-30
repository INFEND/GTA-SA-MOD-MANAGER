package com.infend.gtamodmanager;
import java.util.*;

/** Stable identity and ordering for the on-screen combined mod list.
 * Status is mutable; neither status nor the order returned by storage affects sorting.
 */
final class ModListModel {
 static final Comparator<String> NAME_ORDER=String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
 static final class Entry {
   final String name;final long id;boolean disabled;
   Entry(String name,long id,boolean disabled){this.name=name;this.id=id;this.disabled=disabled;}
 }
 private final List<Entry> entries=new ArrayList<>();
 private long nextId;
 List<Entry> entries(){return Collections.unmodifiableList(entries);}
 boolean contains(Entry e){return entries.contains(e);}
 void reconcile(Collection<String> active,Collection<String> disabled){
   Map<String,List<Entry>> old=new HashMap<>();
   for(Entry e:entries)old.computeIfAbsent(e.name,n->new ArrayList<>()).add(e);
   Map<String,boolean[]> wanted=new TreeMap<>(NAME_ORDER);
   for(String n:active)wanted.computeIfAbsent(n,k->new boolean[2])[0]=true;
   for(String n:disabled)wanted.computeIfAbsent(n,k->new boolean[2])[1]=true;
   List<Entry> result=new ArrayList<>();
   for(var item:wanted.entrySet()){
     List<Entry> pool=old.getOrDefault(item.getKey(),Collections.emptyList());
     Entry[] chosen=new Entry[2];boolean[] flags=item.getValue();
     // Prefer matching state for duplicate names; a single moved mod reuses its old identity.
     for(int i=0;i<2;i++)if(flags[i])for(Entry e:pool)if(e.disabled==(i==1)){chosen[i]=e;break;}
     for(int i=0;i<2;i++)if(flags[i]){
       if(chosen[i]==null)for(Entry e:pool)if(e!=chosen[0]&&e!=chosen[1]){chosen[i]=e;break;}
       if(chosen[i]==null)chosen[i]=new Entry(item.getKey(),nextId++,i==1);
       chosen[i].disabled=i==1;result.add(chosen[i]);
     }
   }
   result.sort(Comparator.comparing((Entry e)->e.name,NAME_ORDER).thenComparingLong(e->e.id));
   entries.clear();entries.addAll(result);
 }
 static boolean matchesState(Entry e,int filter,Map<String,List<String>> conflicts){
   if(filter==1)return !e.disabled;
   if(filter==2)return e.disabled;
   if(filter==3)return !e.disabled&&!conflicts.getOrDefault(e.name,Collections.emptyList()).isEmpty();
   return true;
 }
}
