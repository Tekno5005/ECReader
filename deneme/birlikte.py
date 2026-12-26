# Okuma ekrani ayarlari; tema, kelime cizgisi ve menusu, raf, okuma suresi ile birlikte.
from sozortak import *
import sozortak as O, shutil, hashlib, uuid
KISIM=sys.argv[1]
os.makedirs('/tmp/k',exist_ok=True); shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); shutil.copy('samples/alice-ch1-2.pdf','/tmp/k/alice.pdf')
sh('svc power stayon true'); api=setup(['/tmp/k/alice.epub','/tmp/k/alice.pdf']); V=['Rabbit','curious','sister','book','very tired','conversations','daisies','pictures']
A='OEBPS/8620333367427747180_11-h-%d.htm.xhtml'
ALL=dict(reading_status_bar=True,reading_navigation_bar=True,reading_header=True,reading_footer=True)
Z='NEXT,NEXT,NEXT,PREVIOUS,MENU,NONE,PREVIOUS,PREVIOUS,NONE'
def xy(x,y,s=2): sh(f'input tap {int(x)} {int(y)}'); time.sleep(s)
def sayfa():
    for t in texts():
        m=re.match(r'Sayfa (\d+) / (\d+)$',t)
        if m: return int(m[1])
def tema(t):
    f=f'deneme/tema/{t}.json'; d=bytearray(hashlib.md5(json.load(open(f))['name'].encode()).digest()); d[6]=d[6]&0x0f|0x30; d[8]=d[8]&0x3f|0x80; i=str(uuid.UUID(bytes=bytes(d)))
    stop(); adb('push',f,'/data/local/tmp/t'); sh('chmod 644 /data/local/tmp/t'); sh(f"run-as {P} sh -c 'mkdir -p files/themes; cp /data/local/tmp/t files/themes/{i}'"); return i
def cubuk(ad,en_ust=False):
    """Uzun basilan kelimenin yaninda menu cikiyor mu; sayfa degismiyor mu."""
    p=current(); v=[x for x in visible(p) if x[2]>H*.12 and x[2]+x[4]<H*.88]; w=min(v,key=lambda x:x[2]) if en_ust else min(v,key=lambda x:abs(x[2]-H/2)); a=sayfa(); press(w); s=selected(p); b=bar(); shot('sec-'+ad); print('  ',w[0],s,b)
    ok(ad+': menu secimin yaninda',s and s[0]==w[0] and b and (b[3]<=s[1][1]+2 or b[1]>=s[1][3]) and min(abs(s[1][1]-b[3]),abs(b[1]-s[1][3]))<180 and b[1]>=0,(s,b)); ok(ad+': sayfa degismedi',sayfa()==a,(a,sayfa()))
    sh('input keyevent 4'); time.sleep(1.5)
if KISIM=='tema':
    for t in ('piksel','ai1'):
        i=tema(t); print('\n#',t); O.EK=dict(ALL,installed_theme=i,tap_zones=Z)
        for turn,th in (('HORIZONTAL','LIGHT'),('CONTINUOUS','NIGHT'),('VERTICAL','SEPIA')):
            open_book('alice.epub',th,turn,V,loc(A%1)); shot(f'{t}-{turn}-{th}'); x=texts(); ok(f'{t} {turn} bilgi satirlari',any(re.match(r'Sayfa \d+ / \d+',y) for y in x) and any(y.startswith('CHAPTER I.') for y in x),x)
            if api>=30: m=counts(marked(current())); ok(f'{t} {turn} cizgi',m.get('rabbit',0)>=3,m)
            cubuk(f'{t}-{turn}')
        open_book('alice.pdf','NIGHT','HORIZONTAL',V,'pdf:3:0.0'); shot(f'{t}-pdf'); xy(W/2,H/2)
        open_book('alice.epub','LIGHT','HORIZONTAL',V,loc(A%1)); xy(W/2,H/2); tap('Görünüm ayarları'); time.sleep(1)
        if 'mInputShown=true' in sh('dumpsys input_method'): sh('input keyevent 4'); time.sleep(1.5)
        tap('Okuma ekranı'); shot(f'{t}-panel-1')
        for _ in range(4): sh(f'input swipe {W//2} {int(H*.8)} {W//2} {int(H*.3)} 500'); time.sleep(1.2)
        shot(f'{t}-panel-2'); tap('Menü',True); shot(f'{t}-panel-3'); sh('input keyevent 4')
        O.EK=dict(external_pdf='ALWAYS',installed_theme=i); [sh('pm disable-user '+l.split('/')[0]) for l in sh('cmd package query-activities --brief -a android.intent.action.VIEW -d content://x/y -t application/pdf').split() if '/' in l and P not in l]
        stop(); prefs(auto_open_last=False,**O.EK); start(5); tap('Diğer'); shot(f'{t}-menu'); sh('input keyevent 4'); time.sleep(1); tap('alice.pdf') if nodes('alice.pdf') else tap('alice',True); shot(f'{t}-uyari'); ok(t+' uyari',bool(nodes('Başka uygulamada açılamadı')),texts())
if KISIM=='kelime':
    for ad,ek in (('cubuklu',dict(ALL,tap_zones=Z)),('yalniz-bilgi',dict(reading_header=True,reading_footer=True,tap_zones=Z))):
        O.EK=ek
        for turn in ('HORIZONTAL','CONTINUOUS','VERTICAL'):
            print('\n#',ad,turn); open_book('alice.epub','LIGHT',turn,V,loc(A%2,0.3)); shot(f'{ad}-{turn}')
            if api>=30: m=counts(marked(current())); print(m); ok(f'{ad} {turn} cizgi',len(m)>1,m)
            cubuk(f'{ad}-{turn}-orta'); cubuk(f'{ad}-{turn}-ust',True)
            if turn=='HORIZONTAL':
                a=sayfa(); xy(W/2,H*.15); b=sayfa(); print('  sayfa',a,b); xy(W*.95,H/2); c=sayfa(); ok(ad+' orta ust ileri, sag orta bos',b>=a and c==b and not nodes('Görünüm ayarları'),(a,b,c)); l0=db('select locator from reading_positions'); xy(W/2,H*.15); time.sleep(1.5); l1=db('select locator from reading_positions'); ok(ad+' alan sayfayi cevirdi',l0!=l1,(l0,l1)); xy(W/2,H/2); ok(ad+' orta menu',bool(nodes('Görünüm ayarları')))
        open_book('alice.pdf','LIGHT','HORIZONTAL',V,'pdf:3:0.0'); shot(f'{ad}-pdf',720); a=sayfa(); x,y=W//2,H//2; xy(W/2,H/2); sh(f'input swipe {x} {y} {x} {y} 900'); time.sleep(3); shot(f'{ad}-pdf-uzun'); print(texts()[:25])
    print('\n# kelime ekleme, ayarlar acikken'); O.EK=dict(ALL,tap_zones=Z); open_book('alice.epub','LIGHT','HORIZONTAL',V,loc(A%1)); p=current(); v=[x for x in visible(p) if x[0].islower() and H*.3<x[2]<H*.8]; w=v[len(v)//2]; press(w); tap('Sözlüğe ekle',True); time.sleep(2)
    if api>=30: ok('eklenen kelime cizildi',bool(wait(lambda: w[0].lower() in counts(marked(p)),10)),w)
    ok('sozluge yazildi',any(x==w[0] for x, in db('select word from vocabulary')),w)
if KISIM=='raf':
    print(adb('install','-r','-g','/tmp/izleyici.apk').strip()[-20:]); [sh('pm disable-user '+l.split('/')[0]) for l in sh('cmd package query-activities --brief -a android.intent.action.VIEW -d content://x/y -t application/pdf').split() if '/' in l and P not in l and 'izleyici' not in l]
    def raf(c):
        c.execute("insert into shelves(id,name,createdAt) values(7,'Deneme rafi',1)"); print([r[1] for r in c.execute('pragma table_info(shelf_books)')])
        n=[r[1] for r in c.execute('pragma table_info(shelf_books)')]
        for k, in c.execute('select fingerprint from books').fetchall(): c.execute(f"insert into shelf_books({','.join(n)}) values({','.join('?'*len(n))})",[7 if x=='shelfId' else k if x=='bookKey' else 1 for x in n])
    stop(); prefs(auto_open_last=False,external_pdf='ALWAYS'); edit(raf); start(6); print(texts()); shot('raf-kutuphane'); tap('Deneme rafi'); time.sleep(1.5); shot('raf-ici'); print(texts()); sh('logcat -c')
    tap('alice.pdf') if nodes('alice.pdf') else tap('alice',True); time.sleep(3)
    if nodes('Just once') or nodes('JUST ONCE'): tap('IzleyiciTest'); [tap(b) for b in ('Just once','JUST ONCE') if nodes(b)]
    time.sleep(3); l=sh('logcat -d -s IzleyiciTest'); print(l); ok('raftan acilan PDF baska uygulamada','boyut=156533' in l,l); shot('raf-pdf')
    for _ in range(3):
        if nodes('Deneme rafi'): break
        sh('input keyevent 4'); time.sleep(2)
    print(texts()); tap("Alice's"); time.sleep(5); ok('raftan EPUB ECReaderda',current() is not None or bool(nodes('Yer imleri ve notlar')),texts())
    stop(); prefs(auto_open_last=True,external_pdf='ALWAYS'); edit(lambda c:(c.execute('update books set lastOpenedAt=1'),c.execute("update books set lastOpenedAt=9 where fileName='alice.pdf'"))); start(6); ok('acilista kutuphanede kalir',bool(nodes('Deneme rafi')),texts())
    print('\n# okuma suresi, ayarlar acikken')
    def total(): return sum(m for m,in db('select millis from reading_days'))
    O.EK=dict(ALL,keep_screen_on=True,tap_zones=Z)
    for f,turn,at in (('alice.epub','HORIZONTAL',loc(A%1)),('alice.epub','CONTINUOUS',loc(A%1)),('alice.pdf','VERTICAL','pdf:1:0.2')):
        a=total(); t0=time.time(); open_book(f,'LIGHT',turn,V,at,t=4); t1=time.time(); time.sleep(20); t2=time.time(); sh('input keyevent 3'); time.sleep(2); d=(total()-a)/1000; print(f,turn,d); ok(f'{f} {turn} sure sayildi',t2-t1<=d<=time.time()-t0,(d,t2-t1,time.time()-t0))
end()
