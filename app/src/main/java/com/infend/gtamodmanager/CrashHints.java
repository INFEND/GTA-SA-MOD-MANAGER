package com.infend.gtamodmanager;
import java.util.*;
/** Evidence-based log classification, not a claim to identify a crash cause. */
final class CrashHints {
 static String analyze(String log){
   String low=log.toLowerCase(Locale.ROOT);List<String> hints=new ArrayList<>();
   if(low.contains("no handler or callme"))hints.add("CLEO: найдено No handler or callme. Проверь совместимость CSI/CSA и опкоды; отключи недавно добавленные скрипты.");
   if(low.contains("undefined symbol")||low.contains("cannot locate symbol")||low.contains("dlopen failed"))hints.add("Нативные плагины: ошибка загрузки или отсутствующий символ. Проверь ABI и версию библиотеки игры.");
   if(low.contains("wrong elf class")||low.contains("elfclass32")||low.contains("is 32-bit instead of 64-bit"))hints.add("Архитектура: признаки 32-битной библиотеки в 64-битном процессе.");
   if(low.contains("out of memory")||low.contains("bad_alloc")||low.contains("failed to allocate"))hints.add("Память: проверь тяжёлые модели, текстуры и большие пакеты.");
   if(low.contains("permission denied")||low.contains("eacces"))hints.add("Доступ к файлам: проверь разрешения и фактический путь загрузчика.");
   if(low.contains("sigsegv")||low.contains("fatal signal 11"))hints.add("SIGSEGV: ошибка обращения к памяти. Сам по себе сигнал не указывает виновный мод.");
   if(low.contains("integrity error"))hints.add("Integrity Error: проверь целостность игры и соответствие файлов установленной версии.");
   if(hints.isEmpty())return "Известные сигнатуры ошибок не найдены. Это не доказывает отсутствие вылета.";
   return String.join("\n",hints)+"\nРекомендации основаны только на найденных строках; причина вылета не подтверждена.";
 }
}
