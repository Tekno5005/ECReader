import os,sys; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from ortak import *
import ortak
D=os.path.dirname(os.path.abspath(__file__)); fails=ortak.fails
sh('settings put global hidden_api_policy 1'); sh('settings put secure immersive_mode_confirmations confirmed')
sh('settings put system screen_off_timeout 1800000'); sh('settings put global auto_time 0'); print(adb('root')); time.sleep(3); adb('wait-for-device')
sh('setprop persist.sys.timezone Europe/Istanbul'); sh('cmd time_zone_detector set_auto_detection_enabled false'); sh('service call alarm 3 s16 Europe/Istanbul'); print(sh('date'))
api=sh('getprop ro.build.version.sdk').strip(); print('API',api)
subprocess.run(['python3',D+'/kitap.py','/tmp/ornek'],check=True)
from PIL import Image
pages=[Image.new('RGB',(600,900),(200+i*4,210,220)) for i in range(8)]
pages[0].save('/tmp/ornek/belge.pdf',save_all=True,append_images=pages[1:])
import zipfile
with zipfile.ZipFile('/tmp/ornek/cizgi.cbz','w') as z:
    for i,p in enumerate(pages): p.save('/tmp/p.png'); z.write('/tmp/p.png',f'{i:02}.png')
B=[f'/tmp/ornek/ilk/{n}' for n in ('alice.epub','dracula.epub','emma.epub')]+['/tmp/ornek/belge.pdf','/tmp/ornek/cizgi.cbz']
def rows(): return dict(db('select day,millis from reading_days'))
def total(): return sum(rows().values())
def fresh(apk):
    sh(f'pm uninstall {P}'); print(adb('install',f'/tmp/{apk}.apk').strip()[-60:]); start(5); stop()
    for f in B: put(f)
    sh(f'chown -R $(stat -c %u:%g /data/data/{P}) /data/data/{P}/no_backup'); sh(f'restorecon -R /data/data/{P}/no_backup')
    edit(lambda c: c.execute("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Açılan dosyalar',1)"))
    start(6); ok(f'{apk}: 5 kitap tarandi',wait(lambda: db('select count(*) from books')[0][0]==5 and db('select count(*) from books where coverState=0')[0][0]==0,90),db('select fileName,coverState from books'))
def openbook(f):
    i=db(f"select id,title from books where fileName='{f}'")[0]; find(i[1]); return i[1]
def seconds(name,enter,leave,secs=20):
    before=total(); t0=time.time(); enter(); t1=time.time(); time.sleep(secs); t2=time.time(); leave(); time.sleep(1.5); t3=time.time()
    d=(total()-before)/1000; ok(f'{name}: {d:.1f} sn sayildi ({t2-t1:.0f}..{t3-t0:.0f})',t2-t1-1<=d<=t3-t0); return d
def turn(m): stop(); sh(f"run-as {P} sh -c 'echo {m} > files/turn'"); start(5)
back=lambda: (sh('input keyevent 4'),time.sleep(1.5))
home=lambda: (sh('input keyevent 3'),time.sleep(1.5))
def stats():
    tap('Diğer'); tap('Okuma istatistikleri'); time.sleep(1)
def crashcheck():
    c=sh('logcat -d -b crash'); ok('cokme yok','Process: '+P not in c,c[-3000:])
def daynow(): return int(sh('echo $(( ($(date +%s) + 10800) / 86400 ))').strip())

K=sys.argv[1]
if K=='goc':
    TAB={'books':'id,folderId,documentUri,fileName,title,author,format,sizeBytes,lastModified,fingerprint,progress,page,pageCount,addedAt,lastOpenedAt','folders':'*','reading_positions':'*','vocabulary':'*','annotations':'*','shelves':'*','shelf_books':'*','book_marks':'bookKey,favorite,toRead,finished,hidden,customTitle,customAuthor'}
    for v,apk in ((6,'v6'),(7,'v7')):
        print(f'\n# surum {v} -> 8'); fresh(apk); stop(); ok(f'baslangic surum {v}',db('pragma user_version')[0][0]==v)
        KEY=dict(db('select fileName,fingerprint from books'))
        def seed(c):
            c.execute("insert into shelves(id,name,createdAt) values(9,'Raf',1)"); c.execute('insert into shelf_books values(9,?)',(KEY['emma.epub'],))
            for n in ('alice.epub','dracula.epub'): c.execute("insert or replace into book_marks(bookKey,favorite,toRead,finished,hidden,updatedAt) values(?,1,0,1,?,5)",(KEY[n],int(n=='dracula.epub')))
            c.execute("insert into reading_positions values(?,'{}',0.4,99,2,5)",(KEY['alice.epub'],)); c.execute("update books set progress=0.4,page=2,pageCount=5,lastOpenedAt=99 where fileName='alice.epub'")
            c.execute("insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values('u1','run','run','x',1,1,0)")
            c.execute("insert into annotations(uid,bookKey,kind,locator,progress,note,createdAt,updatedAt,deleted) values('a1',?,1,'{}',0.4,'not',1,1,0)",(KEY['alice.epub'],))
        edit(seed); before={t:db(f'select {c} from {t} order by 1,2') for t,c in TAB.items()}
        print(adb('install','-r','/tmp/yeni.apk').strip()[-60:]); start(8); time.sleep(4)
        ok('surum 8',db('pragma user_version')[0][0]==8); ok('reading_days bos',rows()=={})
        for t,c in TAB.items():
            a=db(f'select {c} from {t} order by 1,2'); ok(f'{t}: satirlar duruyor',set(before[t])<=set(a) if t=='book_marks' else before[t]==a,(before[t],a))
        stats(); t=texts(); print(t); ok('okundu isaretli kitap sayisi (kaldirilan dahil)','2' in t); ok('bos sayfa aciklamasi',has('Henüz kayıtlı okuma süresi yok'))
        if v==6: shot('00-bos')
        back()
    print('\n# temiz kurulum'); sh(f'pm uninstall {P}'); adb('install','/tmp/yeni.apk'); start(6); ok('temiz kurulum surum 8',db('pragma user_version')[0][0]==8)

if K=='sure':
    fresh('yeni'); ok('kitap acilmadan kayit yok',rows()=={})
    if has('Izgara görünümü'): tap('Izgara görünümü')
    time.sleep(5); ok('kutuphanede sure sayilmaz',rows()=={})
    for m,f in (('HORIZONTAL','alice.epub'),('VERTICAL','alice.epub'),('CONTINUOUS','dracula.epub'),(None,'belge.pdf'),(None,'cizgi.cbz')):
        if m: turn(m)
        ti=openbook(f); n=nodes(ti)[0]; x1,y1,x2,y2=box(n)
        seconds(f'{f} {m or ""}',lambda: (sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'),time.sleep(3)),back)
    print('\n# ekran kapali'); ti=openbook('alice.epub'); b=total(); tap(ti); time.sleep(10); sh('input keyevent 26'); time.sleep(2); a=total(); time.sleep(40); ok('ekran kapaliyken sayilmaz',total()==a,(a,total())); print('okunan',(a-b)/1000)
    sh('input keyevent 224'); sh('wm dismiss-keyguard'); time.sleep(12); home(); d=(total()-a)/1000; ok(f'ekran acilinca surer {d:.0f}',9<=d<=22)
    c=total(); time.sleep(15); ok('ana ekranda sayilmaz',total()==c)
    start(3); time.sleep(10); d=(total()-c)/1000; back(); time.sleep(1); d=(total()-c)/1000; ok(f'geri donunce surer {d:.0f}',10<=d<=30)
    print('\n# ses tusu'); print('\n# eklenti'); print(adb('install','/tmp/ornek-eklenti.apk').strip()[-40:]); tap('Diğer'); tap('Eklentiler'); print(texts())
    for n in dump().iter():
        if n.get('checkable')=='true': x1,y1,x2,y2=box(n); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}')
    time.sleep(2); tap('Etkinleştir',exact=True); tap('Açmak için dokunun'); time.sleep(2); print(texts())
    for q,ti,ch in (('alice',"Alice's Adventures",'CHAPTER II'),('rnek','Örnek çizgi roman','Bölüm 1')):
        if not nodes(ti):
            e=[n for n in dump().iter() if n.get('class')=='android.widget.EditText']; x1,y1,x2,y2=box(e[0]); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); sh('input keyevent 123; for i in 1 2 3 4 5 6 7 8; do input keyevent 67; done'); sh(f'input text {q}'); sh('input keyevent 66'); time.sleep(3)
        tap(ti,last=True); time.sleep(3); print(texts()[:12]); f=[n for n in nodes(ch)]; print(len(f))
        if ch=='Bölüm 1': f=[n for n in nodes(ch,True)]
        x1,y1,x2,y2=box(f[-1] if ch=='Bölüm 1' else f[0]); seconds('eklenti '+ti,lambda: (sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'),time.sleep(6)),lambda: (shot('30-eklenti'),back()))
        if 'Alice' in ti:
            f=nodes(ch); x1,y1,x2,y2=box(f[0])
            sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(3); b=total(); t0=time.time()
            for _ in range(3): tap('Sonraki bölüm'); time.sleep(4)
            home(); d=(total()-b)/1000; e=time.time()-t0; ok(f'bolum degistirirken kesilmez {d:.0f}/{e:.0f}',e-6<=d<=e+8); start(2); back()
        back()
    print(rows()); stop(); start(5); stats(); print(texts()); shot('01-ilk-gun')

if K=='bosta':
    fresh('yeni'); ti=openbook('alice.epub'); turn('CONTINUOUS'); openbook('alice.epub'); b=total(); t0=time.time(); tap(ti); time.sleep(5)
    print('\n# oldurulme'); time.sleep(75); r=total(); sh(f'kill -9 $(pidof {P})'); time.sleep(2); a=total(); e=time.time()-t0
    ok(f'surec oldurulunce en cok bir dakika kaybolur {a/1000:.0f}/{e:.0f}',a>=60000 and a<=e*1000,(r,a)); start(5)
    print('\n# dokunmadan bekleme (4,5 dk + dokunus + 6,5 dk)'); openbook('alice.epub'); b=total(); tap(ti); t0=time.time(); time.sleep(270); sh('input tap 540 1000'); t1=time.time(); time.sleep(390)
    d=(total()-b)/1000; w=t1-t0+300; ok(f'dokunus sayaci uzatir, sonra 5. dakikada durur {d:.0f} (beklenen {w:.0f})',abs(d-w)<8)
    sh('input keyevent 25'); t2=time.time(); time.sleep(30); home(); d2=(total()-b)/1000-d; e=time.time()-t2; ok(f'ses tusu sayaci yeniden baslatir {d2:.0f}/{e:.0f}',29<=d2<=e+3)
    print('\n# gece yarisi'); start(3); back(); stop(); edit(lambda c: c.execute('delete from reading_days')); sh('date 122623592026.15'); print(sh('date')); start(5); openbook('alice.epub'); tap(ti); time.sleep(75); home(); print(sh('date')); r=rows(); print(r,daynow())
    n=daynow(); ok('iki gune bolundu',set(r)=={n-1,n} and all(5000<v<80000 for v in r.values()),r); ok('toplam dogru',72000<=sum(r.values())<=100000,r)
    sh('date 122700102026.00'); stop(); start(5); stats(); print(texts()); back()

if K=='ekran':
    fresh('yeni'); stop(); n=daynow(); r=random.Random(4)
    def fill(days,first):
        def f(c):
            c.execute('delete from reading_days')
            for i in range(first,-1,-1):
                m=0 if (r.random()<.3 and i>5) or i in (9,10,11) else int(r.choice([8,12,22,25,34,41,55,72,95])*r.uniform(.7,1.3))
                if days and i<7: m=days[6-i]
                if m: c.execute('insert into reading_days values(?,?)',(n-i,m*60000))
            for (k,) in c.execute("select fingerprint from books where fileName like '%.epub'").fetchall(): c.execute("insert or ignore into book_marks(bookKey,favorite,toRead,finished,hidden,updatedAt) values(?,0,0,0,0,5)",(k,)); c.execute('update book_marks set finished=1 where bookKey=?',(k,))
        return f
    edit(fill([34,0,52,18,75,41,23],120)); start(5); tap('Diğer'); shot('10-menu'); tap('Okuma istatistikleri'); time.sleep(1); t=texts(); print(t); print(db('select sum(millis)/60000,count(*),min(day) from reading_days'),n); shot('11-dolu'); swipe(); shot('11b-dolu-alt'); back()
    ok('grafik gunleri',[x.split(', ')[-1] for x in t if x.endswith(' dakika')]==['34 dakika','0 dakika','52 dakika','18 dakika','75 dakika','41 dakika','23 dakika'],t); ok('seri 5 gun','5 gün' in t)
    for tema in ('Gece','Sepya'):
        tap('Diğer'); tap('Tema'); tap(tema,exact=True); stats(); shot('12-'+tema); swipe(); shot('12b-'+tema); back()
    tap('Diğer'); tap('Tema'); tap('Açık',exact=True); tap('Diğer'); tap('Vurgu rengi'); tap('Mavi',exact=True); stats(); shot('13-mavi'); back()
    stop(); edit(fill([0,16,40,0,12,65,0],17)); start(5); stats(); t=texts(); print(t); shot('14-yeni-baslamis'); ok('bugun okunmadi, seri 2','2 gün' in t); swipe(); shot('14b-yeni-baslamis'); back()
    sh('settings put system font_scale 1.3'); time.sleep(3); stats(); shot('15-buyuk-yazi'); swipe(); shot('15b-buyuk-yazi'); back(); sh('settings put system font_scale 1.0'); time.sleep(3)
    stop(); edit(fill([34,0,52,18,75,41,23],120))
    for nm,w,h,d in (('20-fold-ic',1812,2176,420),('21-tablet-yatay',2560,1600,320),('22-dar',904,2316,420)):
        size(w,h,d); stop(); start(5); stats(); shot(nm); swipe(); shot(nm+'-alt'); back()
    size(1812,2176,420); stop(); start(4); tap('Diğer'); tap('Tema'); tap('Gece',exact=True); stats(); shot('23-fold-gece'); back(); size(0,0,0)
if K=='yazi':
    fresh('yeni'); stop(); n=daynow()
    edit(lambda c: [c.execute('insert into reading_days values(?,?)',(n-i,(i*37%90)*60000)) for i in range(120)])
    for o in ('1.0','1.3','2.0'):
        sh(f'settings put system font_scale {o}'); stop(); start(5); stats(); t=texts(); print(t); shot('yazi-'+o); swipe(); shot('yazi-alt-'+o); back()
crashcheck(); print('\nSONUC API',api,K,'KALAN:',fails); sys.exit(bool(fails))
