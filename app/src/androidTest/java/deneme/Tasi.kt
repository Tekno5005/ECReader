package deneme
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo as Node
class Tasi : Instrumentation() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); start() }
    private fun all(n: Node?): List<Node> = if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { all(n.getChild(it)) }
    private fun nodes(): List<Node> { uiAutomation.clearCache(); return all(uiAutomation.rootInActiveWindow) }
    private fun find(t: String) = nodes().last { it.text?.toString() == t }
    private fun actions(t: String): Pair<Node, List<Node.AccessibilityAction>> {
        var n: Node? = find(t)
        while (n != null) { val a = n.actionList.filter { it.label?.endsWith("taşı") == true }; if (a.isNotEmpty()) return n to a; n = n.parent }
        error("islem yok: $t")
    }
    override fun onStart() {
        val b = listOf("Kızıl Dosya", "Dörtlerin İmzası", "Baskerville Tazısı", "Korku Vadisi", "Holmes Anıları")
        uiAutomation
        targetContext.startActivity(targetContext.packageManager.getLaunchIntentForPackage(targetContext.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(8000)
        try {
            repeat(8) { if (nodes().none { it.text?.toString() == "Sherlock Holmes" }) { nodes().last { it.isScrollable && it.actionList.contains(Node.AccessibilityAction.ACTION_SCROLL_DOWN) }.performAction(Node.ACTION_SCROLL_FORWARD); Thread.sleep(800) } }
            val r = android.graphics.Rect(); find("Sherlock Holmes").getBoundsInScreen(r); Log.i("DENEME", "yer $r")
            uiAutomation.executeShellCommand("input tap ${r.centerX()} ${r.centerY()}").close(); Thread.sleep(2000); Thread.sleep(3000)
            b.forEach { t -> Log.i("DENEME", "$t: " + actions(t).second.map { it.label }) }
            val (row, a) = actions(b[1]); Log.i("DENEME", "yapildi " + row.performAction(a.first { it.label == "Yukarı taşı" }.id)); Thread.sleep(3000)
            Log.i("DENEME", "sonra: " + nodes().mapNotNull { it.text?.toString() }.filter { it in b }.joinToString())
        } catch (e: Exception) { Log.i("DENEME", "HATA $e " + nodes().mapNotNull { it.text }) }
        finish(0, Bundle())
    }
}
