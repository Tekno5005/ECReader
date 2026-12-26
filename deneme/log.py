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
