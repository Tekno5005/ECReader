package test.izleyici

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.TextView

class ViewActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val r = try { "boyut=" + contentResolver.openInputStream(intent.data!!)!!.use { it.readBytes().size } } catch (e: Exception) { e.toString() }
        Log.i("IzleyiciTest", r)
        setContentView(TextView(this).apply { text = r })
    }
}
