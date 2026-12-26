# Sayfali gorunumde cubuk: kayan dikdortgen
from ortak import *
import shutil, random; shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); api=setup(['/tmp/k/alice.epub'])
open_book('alice.epub','LIGHT','HORIZONTAL',['Rabbit'],loc(A%2,0.3)); random.seed(3)
v=visible(current()); print(len(v))
for w in random.sample(v,14):
    p=current(); sh('logcat -c'); press(w); s=selected(p); b=bar(); print(w[0],'istenen ham y',round(w[2]-p['d']['screenY']),'secim',s,'cubuk',b)
    print(sh("logcat -d -s CUBUK -v time")[-2500:]); sh('input keyevent 4'); time.sleep(1)
print(sh('dumpsys activity top | grep -i webview | head')); end()
