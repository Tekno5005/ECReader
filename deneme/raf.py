import subprocess, time, re, sys, sqlite3, os, base64, glob, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'; fails=[]; W,H=1080,2340; KISIM=sys.argv[1]
def adb(*a, bin=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=180)
    return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
def dump():
    for _ in range(5):
        sh('uiautomator dump /sdcard/d.xml'); x=adb('exec-out','cat','/sdcard/d.xml',bin=True)
        try: return ET.fromstring(x)
        except ET.ParseError: time.sleep(1)
    return ET.Element('x')
def lab(n): return [t for t in (n.get('text'),n.get('content-desc')) if t]
def texts():
    r=[]
    for n in dump().iter():
        for t in lab(n):
            if t not in r: r.append(t)
    return r
def box(n): return tuple(map(int,re.findall(r'\d+',n.get('bounds'))))
def nodes(label,exact=False): return [n for n in dump().iter() if any((label==t if exact else label in t) for t in lab(n))]
def tap(label,long=False,exact=False,last=False,quiet=False):
    f=nodes(label,exact)
    for _ in range(3):
        if f: break
        time.sleep(2); f=nodes(label,exact)
    if not f:
        if not quiet: print('   !! bulunamadi:',label,texts()); fails.append('dokunma: '+label)
        return False
    x1,y1,x2,y2=box(f[-1 if last else 0]); x,y=(x1+x2)//2,(y1+y2)//2
    sh(f'input swipe {x} {y} {x} {y} 900' if long else f'input tap {x} {y}'); time.sleep(2); return True
def swipe(up=True): sh(f'input swipe {W//2} {int(H*(.75 if up else .35))} {W//2} {int(H*(.35 if up else .75))} 400'); time.sleep(1.2)
def find(label,n=5):
    for _ in range(n): sh(f'input swipe {W//2} {int(H*.35)} {W//2} {int(H*.8)} 150')
    time.sleep(5)
    for _ in range(n+4):
        if nodes(label,True): return True
        swipe(); time.sleep(1)
    print('   !! listede yok:',label,texts()); fails.append('liste: '+label); return False
def pull():
    for s in ('','-wal','-shm'):
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        d=adb('exec-out',f'run-as {P} cat databases/ecreader.db{s}',bin=True)
        if d and b'No such file' not in d[:200] and s!='-shm': open(f,'wb').write(d)
def db(q):
    pull(); c=sqlite3.connect('/tmp/t.db'); r=c.execute(q).fetchall(); c.close(); return r
def edit(fn):
    pull(); c=sqlite3.connect('/tmp/t.db'); fn(c); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    adb('push','/tmp/t.db','/data/local/tmp/t.db'); sh('chmod 644 /data/local/tmp/t.db')
    print(sh(f"run-as {P} sh -c 'cp /data/local/tmp/t.db databases/ecreader.db; rm -f databases/ecreader.db-wal databases/ecreader.db-shm'"))
def stop(): sh(f'am force-stop {P}'); time.sleep(1)
def start(t=4): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(t)
def put(f):
    n=os.path.basename(f); adb('push',f,'/data/local/tmp/k.epub'); sh('chmod 644 /data/local/tmp/k.epub')
    sh(f"run-as {P} sh -c 'mkdir -p no_backup/opened; cp /data/local/tmp/k.epub \"no_backup/opened/{n}\"'")
def shot(name):
    sh('screencap -p /sdcard/s.png'); adb('pull','/sdcard/s.png','/tmp/s.png')
    subprocess.run('convert /tmp/s.png -resize 540x540^ -quality 60 /tmp/s.jpg',shell=True)
    print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode())
def ok(name,cond,info=''):
    print(('GECTI ' if cond else 'KALDI ')+name,'' if cond else info)
    if not cond: fails.append(name)
def wait(cond,t=40):
    e=time.time()+t
    while time.time()<e:
        v=cond()
        if v: return v
        time.sleep(2)
    return None
def has(s): return any(s in t for t in texts())
def shelf(name): return sorted(r[0] for r in db(f"select b.fileName from books b join shelf_books x on x.bookKey=b.fingerprint join shelves s on s.id=x.shelfId where s.name='{name}'"))
def shelves(): return {n:shelf(n) for (n,) in db('select name from shelves')}
def pending(): return db('select count(*) from books where coverState=0')[0][0]
def size(w,h,d):
    global W,H
    if w: sh(f'wm size {w}x{h}'); sh(f'wm density {d}'); W,H=w,h
    else: sh('wm size reset'); sh('wm density reset'); W,H=1080,2340
    time.sleep(4)

sh('settings put global hidden_api_policy 1')
sh('settings put secure immersive_mode_confirmations confirmed')
api=sh('getprop ro.build.version.sdk').strip(); print('API',api,sh('wm size').strip(),sh('wm density').strip())
subprocess.run(['python3',os.path.dirname(os.path.abspath(__file__))+'/kitap.py','/tmp/ornek'],check=True)

print('\n# 1. 0.1.2 kurulu, gercek satirlarla')
print(adb('install','-r','/tmp/eski.apk').strip()[-60:]); start(5); stop()
for f in sorted(glob.glob('/tmp/ornek/ilk/*')): put(f)
edit(lambda c: c.execute("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Açılan dosyalar',1)"))
start(6); ok('eski surum 15 kitabi taradi',wait(lambda: db('select count(*) from books')[0][0]==15 and pending()==0,90),db('select fileName,coverState from books'))
stop(); T=int(time.time()*1000)
K=dict(db('select fileName,fingerprint from books'))
def seed(c):
    c.execute("insert into shelves(id,name,createdAt) values(1,'Eskiler',1),(2,'Boş raf',1)")
    for f in ('holmes-3.epub','dracula.epub'): c.execute('insert into shelf_books values(1,?)',(K[f],))
    c.execute("insert into book_marks(bookKey,favorite,toRead,finished,hidden,customTitle,updatedAt) values(?,1,0,0,0,'Emma (benim)',5)",(K['emma.epub'],))
    c.execute("insert into book_marks(bookKey,favorite,toRead,finished,hidden,updatedAt) values(?,0,0,0,1,5)",(K['moby.epub'],))
    c.execute("insert into book_marks(bookKey,favorite,toRead,finished,hidden,updatedAt) values(?,0,1,0,0,5)",(K['dracula.epub'],))
    c.execute("insert into reading_positions values(?,'{}',0.4,?,2,5)",(K['alice.epub'],T))
    c.execute("update books set progress=0.4,page=2,pageCount=5,lastOpenedAt=? where fileName='alice.epub'",(T,))
    c.execute("insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values('u1','run','run','x',1,1,0)")
    c.execute("insert into annotations(uid,bookKey,kind,locator,progress,note,createdAt,updatedAt,deleted) values('a1',?,1,'{}',0.4,'not',1,1,0)",(K['alice.epub'],))
edit(seed)
TAB={'books':'id,folderId,documentUri,fileName,title,author,format,sizeBytes,lastModified,fingerprint,coverPath,progress,page,pageCount,addedAt,lastOpenedAt','folders':'*','reading_positions':'*','vocabulary':'*','annotations':'*','shelves':'*','shelf_books':'*','book_marks':'bookKey,favorite,toRead,finished,hidden,customTitle,customAuthor'}
before={t:db(f'select {c} from {t} order by 1,2') for t,c in TAB.items()}
start(4); shot('00-eski-surum'); stop()

print('\n# 2. ustune yeni surum')
print(adb('install','-r','/tmp/yeni.apk').strip()[-60:]); sh('logcat -c'); start(8)
ok('surum 7',db('pragma user_version')[0][0]==7); ok('EPUBlar yeniden okundu',wait(lambda: pending()==0,90),pending()); time.sleep(3)
after={t:db(f'select {c} from {t} order by 1,2') for t,c in TAB.items()}
for t in TAB:
    if t in ('shelves','shelf_books','book_marks'): ok(f'{t}: eski satirlar duruyor',set(before[t])<=set(after[t]),(set(before[t])-set(after[t])))
    else: ok(f'{t}: satirlar ayni',before[t]==after[t],[(a,b) for a,b in zip(before[t],after[t]) if a!=b][:3])
s=shelves(); print(s)
ok('Sherlock Holmes kendiliginden, elle konan haric',s.get('Sherlock Holmes')==['holmes-1.epub','holmes-2.epub','holmes-4.epub','holmes-5.epub'],s)
ok('Oz (EPUB3 bilgisi)',s.get('Oz')==['oz-1.epub','oz-2.epub'],s); ok('tek kitaplik seri raf olmadi','Tarzan Serisi' not in s,s)
ok('eski raf oldugu gibi',s.get('Eskiler')==['dracula.epub','holmes-3.epub'] and s.get('Boş raf')==[],s)
print(db('select fileName,series,seriesIndex from books'))

if KISIM=='a':
    print('\n# 3. ekranlar')
    print(texts()); shot('01-liste')
    if has('Izgara görünümü'): tap('Izgara görünümü')
    top=texts(); shot('02-izgara'); find('Sherlock Holmes'); t=texts(); print(top,t); shot('02b-izgara')
    ok('raflar ana listede',all(any(x in y for y in t) for x in ('Sherlock Holmes','Eskiler')) and has('4 kitap'),t); ok('icindekiler ayrica listede degil',not any('Kızıl Dosya' in x or 'Drac' in x for x in top+t),t)
    ok('baslikta tum kitaplar sayiliyor',any('Tüm kitaplar (14)' in x for x in top),top)
    tap('Sherlock Holmes',exact=True); t=texts(); print(t); shot('03-raf-izgara')
    order=[x for x in t if x in ('Kızıl Dosya','Dörtlerin İmzası','Korku Vadisi','Holmes Anıları')]
    ok('raf acildi, seri sirasinda',order==['Kızıl Dosya','Dörtlerin İmzası','Korku Vadisi','Holmes Anıları'],t)
    ok('rafta telefon klasoru dugmesi yok','Klasör ekle' not in t,t)
    tap('Liste görünümü'); shot('04-raf-liste'); tap('Izgara görünümü')
    sh('input keyevent 4'); time.sleep(2); ok('geri tusu kutuphaneye doner',has('Kütüphane'),texts())

    print('\n# 4. elle cikarma kalici')
    find('Sherlock Holmes'); tap('Sherlock Holmes',exact=True); tap('Rafı düzenle'); print(texts()); shot('05-raf-duzenle'); tap('Korku Vadisi'); tap('Kaydet'); time.sleep(2)
    ok('elle cikti','holmes-4.epub' not in shelf('Sherlock Holmes'),shelves())
    stop(); edit(lambda c: c.execute("update books set coverState=0")); start(8); wait(lambda: pending()==0,60); time.sleep(3)
    ok('yeniden okununca geri donmedi','holmes-4.epub' not in shelf('Sherlock Holmes') and 'holmes-3.epub' not in shelf('Sherlock Holmes'),shelves())

    print('\n# 5. toplu ekleme')
    tap('Diğer'); print(texts()); shot('06-menu'); tap('Yeni raf'); tap('Raf adı'); sh('input text Tarih'); time.sleep(1); sh('input keyevent 4'); time.sleep(1)
    tap('Kitap ara'); sh('input text tarihi'); time.sleep(1.5); sh('input keyevent 4'); time.sleep(1)
    for b in ('Dünya Tarihi 1','Dünya Tarihi 2','Dünya Tarihi 10'): tap(b,exact=True)
    shot('07-yeni-raf'); ok('3 kitap secildi',has('3 kitap seçildi'),texts()); tap('Kaydet'); time.sleep(2)
    ok('uc kitap birden rafta',shelf('Tarih')==['dunya 1.epub','dunya 10.epub','dunya 2.epub'],shelves())
    tap('Diğer'); tap('Yeni raf'); tap('Raf adı'); sh('input text oz'); time.sleep(1); ok('ayni ad kabul edilmez',has('Bu adda bir raf var'),texts()); sh('input keyevent 4'); time.sleep(1); tap('Vazgeç')
    find('Tarih'); tap('Tarih',exact=True); t=texts(); ok('sayili basliklar dogru sirada',[x for x in t if x.startswith('Dünya')]==['Dünya Tarihi 1','Dünya Tarihi 2','Dünya Tarihi 10'],t); shot('08-tarih-raf')

    print('\n# 6. kapak gizleme ve sira')
    tap('Dünya Tarihi 10',exact=True); time.sleep(5); sh('input keyevent 4'); time.sleep(3)
    ok('kitaptan rafa donulur',has('Dünya Tarihi 2'),texts())
    tap('Dünya Tarihi 10',long=True,exact=True); print(texts()); tap('Kitap bilgisini düzenle'); print(texts()); shot('09-kitap-bilgisi')
    tap('Raftaki sırası'); sh('input text 0,5'); time.sleep(1); sh('input keyevent 4'); time.sleep(1); tap('Kapağı gizle'); tap('Kaydet'); time.sleep(2)
    print(db(f"select customSeriesIndex,coverHidden from book_marks where bookKey='{K['dunya 10.epub']}'")); ok('gizleme ve sira kaydedildi',db(f"select customSeriesIndex,coverHidden from book_marks where bookKey='{K['dunya 10.epub']}'")==[(0.5,1)])
    sh('input keyevent 4'); time.sleep(2); t=texts(); ok('sirasi verilen one gecti',[x for x in t if x.startswith('Dünya')][:1]==['Dünya Tarihi 10'],t); shot('10-gizli-rafta')
    for _ in range(3):
        if has('Sırala'): break
        sh('input keyevent 4'); time.sleep(2)
    ok('raftan ana ekrana donuldu',has('Sırala'),texts()); find('Okumaya devam et'); shot('11-gizli-ana-ekran')
    find('Tarih'); shot('11b-gizli-yigin')

if KISIM=='b':
    if has('Izgara görünümü'): tap('Izgara görünümü')
    stop(); edit(lambda c: (c.execute("insert into shelves(name,createdAt) values('Tarih',1)"),c.execute("insert into shelf_books select (select id from shelves where name='Tarih'),fingerprint from books where fileName='dunya 1.epub'"))); start(5)
    print('\n# 7. son okunanlar')
    swipe(False); swipe(False); ok('satir var',has('Okumaya devam et'),texts()); tap('Diğer'); tap('Son okunanları gizle'); time.sleep(1); ok('satir gitti',not has('Okumaya devam et'),texts()); shot('12-satir-kapali')
    stop(); start(5); ok('yeniden acinca da kapali',not has('Okumaya devam et') and has('Kütüphane'),texts()); tap('Diğer'); tap('Son okunanları göster'); time.sleep(1); ok('satir geri geldi',has('Okumaya devam et'),texts()); shot('12b-satir-acik')

    print('\n# 8. yeni kitap, raf silme')
    stop(); put('/tmp/ornek/sonra/holmes-6.epub'); start(8); ok('yeni kitap serisine girdi',wait(lambda: 'holmes-6.epub' in shelf('Sherlock Holmes'),40),shelves())
    find('Sherlock Holmes'); tap('Sherlock Holmes',exact=True); w=['Kızıl Dosya','Dörtlerin İmzası','Korku Vadisi','Holmes Anıları','Son Selam']; t=texts(); ok('yeni kitap seri sirasinda (ad buyuk kucuk harf farkli)',[x for x in t if x in w]==w,t); sh('input keyevent 4'); time.sleep(2)
    for r in ('Oz','Eskiler'):
        find(r)
        tap(r,exact=True); tap('Rafı sil'); shot('13-raf-sil') if r=='Oz' else None; tap('Sil',exact=True); time.sleep(2); ok(r+' silindi, kutuphaneye donuldu',r not in shelves() and has('Kütüphane'),texts())
    stop(); edit(lambda c: c.execute("update books set coverState=0")); start(8); wait(lambda: pending()==0,60); time.sleep(3); s=shelves(); print(s)
    ok('silinen raf geri gelmedi','Oz' not in s and 'Eskiler' not in s and 'holmes-3.epub' not in s['Sherlock Holmes'],s); ok('kitaplar duruyor',db('select count(*) from books')[0][0]==16)
    tap('Diğer'); tap('Yeni raf'); 

    print('\n# 9. raflar penceresinden iki raf')
    tap('Vazgeç')
    tap('Ara',exact=True); sh('input text dracula'); time.sleep(2); sh('input keyevent 4'); time.sleep(1); tap('Drac',long=True,last=True); tap('Raflar'); tap('Tarih'); ok('pencere acik kaldi',has('Yeni raf'),texts()); tap('Sherlock Holmes'); tap('Tamam'); print(shelves()); ok('iki rafta birden','dracula.epub' in shelf('Tarih') and 'dracula.epub' in shelf('Sherlock Holmes'),shelves())
    stop(); start(5)

    print('\n# 11a. karisik rafin sirasi')
    stop(); edit(lambda c: (c.execute("insert into shelves(name,createdAt) values('Karisik',1)"),c.execute("insert into shelf_books select (select id from shelves where name='Karisik'),fingerprint from books where fileName in ('holmes-1.epub','holmes-2.epub','oz-1.epub','oz-2.epub')"))); start(5)
    find('Karisik'); tap('Karisik',exact=True); t=texts(); w=['Dörtlerin İmzası','Kızıl Dosya','Oz Büyücüsü','Oz Diyarı']; ok('birden cok seri: basliga gore',[x for x in t if x in w]==w,t)
    print('\n# 11. temiz kurulum')
    sh(f'pm clear {P}'); start(6); ok('bos kutuphane acilir',has('Henüz klasör eklenmedi'),texts())
if KISIM=='c':
    if has('Izgara görünümü'): tap('Izgara görünümü')
    print('\n# 10. temalar ve ekranlar')
    for tema in ('Gece','Sepya','Açık'):
        tap('Diğer'); tap('Tema'); tap(tema,exact=True); find('Sherlock Holmes'); shot('20-tema-'+tema)
    size(1812,2176,420); start(3); find('Sherlock Holmes'); shot('21-fold-izgara'); tap('Sherlock Holmes',exact=True); shot('22-fold-raf'); tap('Rafı düzenle'); shot('23-fold-duzenle'); tap('Vazgeç'); tap('Kütüphaneye dön'); tap('Liste görünümü'); find('Sherlock Holmes'); shot('24-fold-liste')
    size(1600,2560,320); start(3); find('Sherlock Holmes'); shot('25-tablet-liste'); tap('Izgara görünümü'); shot('26-tablet-izgara')
    size(0,0,0)

c=sh('logcat -d -b crash'); ok('cokme yok','Process: '+P not in c,c[-3000:])
print('\nSONUC API',api,'KALAN:',fails); sys.exit(bool(fails))
