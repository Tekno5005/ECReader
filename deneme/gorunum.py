# izgara, temalar, katlanir ve tablet boyu, kurulu tema
from ortak import *
K=ilk('yeni'); T=int(time.time()*1000)
paketle(anahtarlar=[K[f] for f in H5]); paketle('Dünya Tarihi',[K[f] for f in ('dunya 1.epub','dunya 2.epub','dunya 10.epub')])
def s(c):
    c.execute("insert into shelves(id,name,createdAt) values(50,'Klasikler',1)"); [c.execute('insert into shelf_books values(50,?)',(K[f],)) for f in ['dracula.epub','emma.epub']]
    c.execute("update books set progress=1,page=5,pageCount=5,lastOpenedAt=1 where fileName='holmes-1.epub'"); c.execute("update books set progress=0.4,page=2,pageCount=5,lastOpenedAt=2 where fileName='holmes-2.epub'")
edit(s); sh('logcat -c'); start(6); gorunum('Izgara görünümü'); time.sleep(1)
def bul(ad): sh(f'input swipe {W//2} {int(H*.35)} {W//2} {int(H*.8)} 150'); return find(ad)
if KISIM=='a':
    bul('Sherlock Holmes'); t=texts(); print(t); shot('30-izgara'); ok('izgarada tek kapak ve sayi','5 kitap' in t and not sira(['Baskerville Tazısı','Korku Vadisi'],t),t)
    tap('Sherlock Holmes',exact=True); t=texts(); shot('31-secim'); ok('secim acildi',sira(HSIRA,t)==HSIRA,t); ok('sayfa bilgisi','Sayfa 5 / 5' in t and 'Sayfa 2 / 5' in t,t); geri()
    tap('Sherlock Holmes',exact=True,long=True); t=texts(); print(t); shot('32-kart'); ok('islem karti',all(x in t for x in ('Favori','Okundu','Raflar','Seriyi dağıt','Seriyi düzenle','1 / 5 okundu')),t)
    tap('Raflar'); tap('Klasikler'); tap('Tamam'); time.sleep(1); bul('Klasikler'); tap('Klasikler',exact=True); time.sleep(1); t=texts(); shot('33-raf'); ok('rafa girince kart kendiliginden acilmadi','Seriyi dağıt' not in t and 'Sherlock Holmes' in t,t); geri(); sh('input keyevent 4') if has('Rafı düzenle') else None
    stop(); edit(lambda c:c.execute("delete from shelf_books where bookKey not in (?,?)",(K['dracula.epub'],K['emma.epub']))); start(5)
if KISIM=='b':
    for tm in ('Gece','Sepya','Açık'):
        find('Sırala'); tap('Diğer'); tap('Tema',exact=True); tap(tm,exact=True); bul('Sherlock Holmes'); shot('34-izgara-'+tm); tap('Sherlock Holmes',exact=True); shot('35-secim-'+tm); geri()
    size(1812,2176,420); start(3); bul('Sherlock Holmes'); shot('36-fold-izgara'); tap('Sherlock Holmes',exact=True); shot('37-fold-secim'); geri(); gorunum('Liste görünümü'); bul('Sherlock Holmes'); shot('38-fold-liste')
    size(1600,2560,320); start(3); bul('Sherlock Holmes'); shot('39-tablet-liste'); gorunum('Izgara görünümü'); shot('40-tablet-izgara'); size(0,0,0)
if KISIM=='c':
    for t in ('piksel','ai1'):
        tema(t); gorunum('Izgara görünümü'); bul('Sherlock Holmes'); shot('41-kurulu-'+t); tap('Sherlock Holmes',exact=True); shot('42-kurulu-secim-'+t); geri(); gorunum('Liste görünümü'); bul('Sherlock Holmes'); shot('43-kurulu-liste-'+t); kart('Sherlock Holmes','Seriyi dağıt'); shot('44-kurulu-dagit-'+t); tap('Vazgeç'); find('Moby Dick'); kart('Moby Dick','Seri'); shot('45-kurulu-pencere-'+t); geri()
    stop(); prefs(installed_theme=''); sh(f"run-as {P} rm files/datastore/settings.preferences_pb"); start(5)
bitir()
