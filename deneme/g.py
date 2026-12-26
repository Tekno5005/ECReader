# Temiz kurulumda ilk acilis: sozlukte kelime varken ve yokken
from ortak import *
import ortak, shutil; shutil.copy('samples/alice.epub','/tmp/k/alice.epub')
R={0:[],1:[]}
for i in range(8):
    k=i%2; sh(f'pm clear {P}'); api=setup(['/tmp/k/alice.epub']); t0=time.time(); open_book('alice.epub','LIGHT','HORIZONTAL',['Rabbit'] if k else [],loc(A%2,0.3),t=0); t1=time.time()
    p=wait(ortak._current,40); R[k].append(round(time.time()-t1,1)); ok(f'{i} kelime={k} acildi',bool(p) and len(visible(p) or [])>50,texts()[:6])
    print('SURE kelime=%d %.1f sn'%(k,R[k][-1])); print(sh('logcat -d | grep -iE "ilk sayfa|okuyucu kurulumu|ANR in|Displayed io.github" | tail -5'))
print('OZET kelimesiz',R[0],'kelimeli',R[1]); end()
