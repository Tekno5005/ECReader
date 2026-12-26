# seri ve rafin yeni gorunusu: ayni kutuphane once eski, sonra yeni surumle
from ortak import *
K=ilk('eski' if KISIM=='a' else 'yeni')
def kur_veri():
    paketle(anahtarlar=[K[f] for f in H5]); paketle('Dünya Tarihi',[K[f] for f in ('dunya 1.epub','dunya 2.epub','dunya 10.epub')])
    def s(c):
        c.execute("insert into shelves(id,name,createdAt) values(50,'Klasikler',1)"); [c.execute('insert into shelf_books values(50,?)',(K[f],)) for f in ('dracula.epub','emma.epub','alice.epub')]
        c.execute("update books set coverPath=null where fileName in ('oz-2.epub','tarzan.epub','dunya 1.epub','emma.epub')")
        c.execute("update books set progress=1,page=5,pageCount=5 where fileName='holmes-1.epub'"); c.execute("update books set progress=0.4,page=2,pageCount=5 where fileName='holmes-2.epub'")
    edit(s)
def ust():
    for _ in range(4): sh(f'input swipe {W//2} {int(H*.35)} {W//2} {int(H*.8)} 150')
    time.sleep(5)
def cek(ad):
    gorunum('Izgara görünümü'); ust(); shot(ad+'-izgara'); swipe(); shot(ad+'-izgara2'); gorunum('Liste görünümü'); ust(); shot(ad+'-liste'); swipe(); shot(ad+'-liste2')
kur_veri(); sh('logcat -c'); start(6)
if KISIM=='a':
    cek('50-eski'); kur('yeni'); start(6); cek('51-yeni')
    find('Klasikler'); t=texts(); ok('raf ve sayisi',all(x in t for x in ('Klasikler','Oz','3 kitap','2 kitap')) or '3 kitap' in t,t)
    tap('Klasikler',exact=True); t=texts(); ok('raf acildi','Rafı düzenle' in t and 'Dracula' in t,t); geri(); find('Sherlock Holmes'); t=texts(); ok('seri karti','Seri, 5 kitap' in t and '1 / 5 okundu' in t,t)
    tap('Sherlock Holmes',exact=True); t=texts(); ok('seri secimi',sira(HSIRA,t)==HSIRA,t); shot('52-secim'); geri()
    gorunum('Izgara görünümü'); find('Sherlock Holmes'); t=texts(); ok('izgarada seri sayisi','5 kitap' in t,t); tap('Sherlock Holmes',exact=True,long=True); ok('uzun basinca islemler',has('Seriyi dağıt')); shot('53-kart'); geri()
    stop(); edit(lambda c:([c.execute('insert into shelf_books values(50,?)',(K[f],)) for f in ('dunya 1.epub','dunya 2.epub','dunya 10.epub','tarzan.epub')],c.execute('delete from shelf_books where bookKey=?',(K['oz-2.epub'],)))); start(6); cek('54-bes-ve-bir')
if KISIM=='b':
    for tm in ('Gece','Sepya'): ust(); tap('Diğer'); tap('Tema',exact=True); tap(tm,exact=True); cek('60-'+tm)
    sh('settings put system font_scale 1.5'); time.sleep(3); start(3); cek('61-buyuk-yazi'); sh('settings put system font_scale 1.0')
    size(1812,2176,420); start(3); cek('62-fold'); size(1600,2560,320); start(3); cek('63-tablet'); size(0,0,0)
if KISIM=='c':
    for t in ('piksel','ai1','neo-skeuo','devre-dalgasi-canli'): tema(t); cek('70-'+t)
bitir()
