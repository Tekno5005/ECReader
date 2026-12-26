f='app/src/main/java/io/github/tekno5005/ecreader/MainActivity.kt'; s=open(f).read(); a='        enableEdgeToEdge()\n'; assert s.count(a)==1
open(f,'w').write(s.replace(a,a+'        android.webkit.WebView.setWebContentsDebuggingEnabled(true)\n'))
f='app/src/main/java/io/github/tekno5005/ecreader/reader/SelectionBar.kt'; s=open(f).read()
def sub(a,b):
    global s
    assert s.count(a)==1,a; s=s.replace(a,b)
sub('        selection = rect\n','''        selection = rect
        val all = (page.rootView as ViewGroup).descendants.filterIsInstance<WebView>().toList().joinToString { w -> val o = IntArray(2).also(w::getLocationInWindow); "${if (w === page) "*" else ""}${o[0]},${o[1]} ${w.width}x${w.height} gorunur=${w.getGlobalVisibleRect(Rect())} odak=${w.hasFocus()}" }
        android.util.Log.i("CUBUK", "kaydirma=${page.scrollX},${page.scrollY} rect=$rect origin=${origin.toList()} webler=[$all]")
''')
sub('        current = mode\n        return mode\n','''        current = mode
        for (ms in listOf(100L, 400L, 1000L)) page.postDelayed({ val r = Rect(); (callback as? ActionMode.Callback2)?.onGetContentRect(mode, page, r); android.util.Log.i("CUBUK", "$ms ms sonra ham=$r") }, ms)
        return mode
''')
sub('        page.removeCallbacks(show)\n        shown = false\n','        android.util.Log.i("CUBUK", "hide $duration")\n        page.removeCallbacks(show)\n        shown = false\n')
sub('            if (!Rect.intersects(area, target)) return@layout\n','            android.util.Log.i("CUBUK", "yer origin=$origin area=$area target=$target bar=${bar.width}x${bar.height}")\n            if (!Rect.intersects(area, target)) return@layout\n')
open(f,'w').write(s)
