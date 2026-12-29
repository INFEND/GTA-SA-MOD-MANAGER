package com.infend.gtamodmanager;
import java.util.*;
final class CatalogIndex {
 static final String[][] ROWS={
 {"Android Mod Loader","загрузчик loader arm64 asi so 2.11","https://github.com/RAZORRZR0/modloader-android"},
 {"CLEO Android","cleo скрипты csa csi cs fxt","https://github.com/cleolibrary/CLEO-ANDROID"},
 {"MonetLoader","lua скрипты moonloader monetloader","https://github.com/x1y2z/monetloadeross"},
 {"LibertyCity Android","скины одежда персонажи модели транспорт машины оружие графика текстуры радар cleo dff txd android gta 5 gta 6","https://libertycity.net/files/gta-san-andreas-ios-android/"},
 {"GTAInside San Andreas","скины одежда персонажи транспорт машины оружие графика текстуры радар pc dff txd","https://www.gtainside.com/en/sanandreas/"},
 {"AML","android mod loader arm64 нативные плагины","https://github.com/RusJJ/AndroidModLoader"},
 {"Morphe patches","патчи mod loader 2.11.311 arm64 графика","https://github.com/RAZORRZR0/gtasa-de-morphe-patches"}
 };
 static List<String[]> search(String q){String[] words=q.toLowerCase(Locale.ROOT).trim().split("\\s+");List<String[]> r=new ArrayList<>();for(String[] row:ROWS){String text=(row[0]+" "+row[1]).toLowerCase(Locale.ROOT);boolean match=true;for(String w:words)if(!text.contains(w)){match=false;break;}if(match)r.add(row.clone());}return r;}
}
