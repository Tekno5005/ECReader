# kelimeye basip Cevir: uygulama one arada kapaniyor mu
from yardim import *
turn=sys.argv[1]; api=setup(['/tmp/k/alice.epub']); print('motor',sh('dumpsys package com.google.android.webview | grep versionName').strip()[:80])
for k in range(14):
    open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3),t=6 if k%2 else 9); p=wait(current,20)
    if not p: ok(f'{k} acildi',False,(onde(),texts()[:5])); continue
    w=orta(p,'(?<![A-Za-z])[a-z]{5,}(?![a-z])'); press(w); a=onde(); c=cubuk(); tap('Çevir',True); time.sleep(2); t=texts(); print(k,w[0],'menude',a,c,'sonra',onde(),'panel',paneli(t))
    if not ok(f'{k} ceviri',paneli(t),t[:6]): print(sh('logcat -d | grep -iE "ActivityManager|ActivityTaskManager|libc|DEBUG|tombstone|chromium|ecreader|am_" | tail -60'))
end()
