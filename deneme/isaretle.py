# Gecici: surecin yedekleme kipinde olup olmadigini loglar.
f='app/src/main/java/io/github/tekno5005/ecreader/MainActivity.kt'
s=open(f).read()
a='        if (savedInstanceState == null) handle(intent)\n'
assert s.count(a)==1
s=s.replace(a,a+'''        run {
            val at = Class.forName("android.app.ActivityThread")
            val thread = at.getMethod("currentActivityThread").invoke(null)
            val bound = at.getDeclaredField("mBoundApplication").apply { isAccessible = true }.get(thread)
            val mode = bound!!.javaClass.getDeclaredField("restrictedBackupMode").apply { isAccessible = true }.get(bound)
            android.util.Log.i("YEDEKKIPI", "kisitli=$mode app=${application.javaClass.name}")
        }
''')
open(f,'w').write(s)
