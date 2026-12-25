# Gecici: EPUB sayfa cevirme turu ayar ekranina girmeden secilsin.
f='app/src/main/java/io/github/tekno5005/ecreader/settings/SettingsRepository.kt'
s=open(f).read(); a='enumPref(KEY_EPUB_TURN, PageTurn.HORIZONTAL)'; assert s.count(a)==1
open(f,'w').write(s.replace(a,'enumPref(KEY_EPUB_TURN, java.io.File(context.filesDir, "turn").let { if (it.exists()) PageTurn.valueOf(it.readText().trim()) else PageTurn.HORIZONTAL })'))
