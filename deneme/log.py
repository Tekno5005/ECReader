# Deneme derlemesine gecici log satirlari
B='app/src/main/java/io/github/tekno5005/ecreader/reader/pdf/'
def r(f,a,b):
    s=open(B+f).read(); assert s.count(a)==1,(f,a,s.count(a)); open(B+f,'w').write(s.replace(a,b))
L='android.util.Log.i("SECIM", '
r('PdfText.kt','        return occurrences(pageText, written).min','        '+L+'"kelime=$written once=$before yerler=${occurrences(pageText, written).take(9).toList()} nokta=$point metin=${pageText.length}")\n        return occurrences(pageText, written).min')
r('PdfReaderScreen.kt','            val hit = doc.wordAt(press.from.page','            '+L+'"basildi ${press.from.page} ${press.from.x} ${press.from.y}")\n            val hit = doc.wordAt(press.from.page')
r('PdfReaderScreen.kt','            selecting = false\n','            selecting = false\n            '+L+'"birakildi surukle=${press.dragged} secim=${nav.selection?.range}")\n')
r('PdfReaderScreen.kt','    fun scrolled() {\n','    fun scrolled() {\n        '+L+'"kaydi")\n')
r('PdfReaderScreen.kt','    fun tapText(at: PagePoint?): Boolean {\n','    fun tapText(at: PagePoint?): Boolean {\n        '+L+'"dokunus $at ${nav.selection?.range}")\n')
r('PdfSelection.kt','        if (!heldStill(down)) return@awaitEachGesture\n','        '+L+'"parmak ${down.position}")\n        if (!heldStill(down)) { '+L+'"uzun degil"); return@awaitEachGesture }\n')
B='app/src/main/java/io/github/tekno5005/ecreader/reader/'
r('SelectionBar.kt','        touching = event.actionMasked','        if (event.actionMasked != MotionEvent.ACTION_MOVE) '+L+'"parmak ${event.actionMasked}")\n        touching = event.actionMasked')
r('SelectionBar.kt','        LaunchedEffect(key, ready) { if (ready)','        LaunchedEffect(key, ready) { '+L+'"hazir=$ready"); if (ready)')
r("SelectionBar.kt","        current = mode\n","        current = mode\n        "+L+"\"mod acildi\")\n        page.setOnTouchListener { v, e -> var c: Class<*>? = v.javaClass; val d = mutableListOf<String>(); while (c != null && c != WebView::class.java) { c.declaredFields.filter { it.name in setOf(\"mIsBeingDragged\", \"isSelecting\", \"mGutterSize\", \"mLastMotionX\") }.forEach { it.isAccessible = true; d += it.name + \"=\" + it.get(v) }; c = c.superclass }; "+L+"\"sayfaya ${e.actionMasked} ${e.x.toInt()},${e.y.toInt()} scroll=${v.scrollX} $d\"); false }\n")
r('SelectionBar.kt','        finished = true\n','        finished = true\n        '+L+'"mod kapandi")\n')
r('SelectionBar.kt','    override fun hide(duration: Long) =\n','    override fun hide(duration: Long) =\n        '+L+'"gizle $duration").let {\n')
r('SelectionBar.kt','ViewConfiguration.getDefaultActionModeHideDuration() else duration)\n','ViewConfiguration.getDefaultActionModeHideDuration() else duration) }\n')
r('epub/EpubReaderScreen.kt','            val selected = flow?.currentSelection()','            '+L+'"istek ${request.action}")\n            val selected = flow?.currentSelection()')
r('epub/EpubReaderScreen.kt','            request.mode.finish()\n','            '+L+'"secili ${selected?.text?.highlight}")\n            request.mode.finish()\n')
