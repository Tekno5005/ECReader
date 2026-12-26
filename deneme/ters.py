# Sagdan sola kitap ilk acilista bastan basliyor mu? Her surum temiz kurulur, uc kez acilir.
from ortak import *
r={}
for ad in ('yeni','eski','yeni2','eski2'):
    adb('uninstall',P); setup(f'/tmp/{ad[:4]}.apk'); W,H=size(); s=[]
    for n in range(3):
        book('ters.epub',epub_page_turn='HORIZONTAL'); i=img(); show(f'{ad}-{n}',i,220); time.sleep(6); j=img(); s.append((diff(i,j,top=150),i)); print(ad,n,'bekleyince degisen',s[-1][0],pos()); xy(W/2,H/2); print([t for t in texts() if 'Sayfa' in t or 'Bölüm' in t])
    r[ad]=s
b=r['yeni'][2][1]
for ad,s in r.items(): print(ad,[diff(b,i,top=150) for _,i in s])
done()
