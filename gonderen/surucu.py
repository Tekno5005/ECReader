import subprocess, time, re, sys, sqlite3, os, base64, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'
fails=[]
def adb(*a, bin=False, check=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=120)
    return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
def dump():
    for _ in range(4):
        sh('uiautomator dump /sdcard/d.xml'); x=adb('exec-out','cat','/sdcard/d.xml',bin=True)
        try: return ET.fromstring(x)
        except ET.ParseError: time.sleep(1)
    return ET.Element('x')
def texts(): return [t for n in dump().iter() for t in (n.get('text'),n.get('content-desc')) if t]
def tap(label, long=False):
    for n in dump().iter():
        if label in (n.get('text') or '') or label==(n.get('content-desc') or ''):
            x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); x,y=(x1+x2)//2,(y1+y2)//2
            sh(f'input swipe {x} {y} {x} {y} 900' if long else f'input tap {x} {y}'); time.sleep(2); return True
    print('   !! bulunamadi:',label,texts()); return False
def db(q):
    for s in ('','-wal','-shm'):
        d=adb('exec-out',f'run-as {P} cat databases/{DB}{s}',bin=True)
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        if d and b'No such file' not in d[:200]: open(f,'wb').write(d)
    if os.path.exists('/tmp/t.db-shm'): os.remove('/tmp/t.db-shm')
    c=sqlite3.connect('/tmp/t.db'); r=c.execute(q).fetchall(); c.close(); return r
def files(): return sorted(x for x in sh(f'run-as {P} ls no_backup/opened').split('\n') if x.strip())
def books(): return db('select id,fileName,title,format,sizeBytes,fingerprint,progress,lastOpenedAt from books order by id')
def send(id,type_,extra=''):
    print(f'\n### {id} {type_} {extra}'); sh(f'am start -n test.gonderen/.SendActivity -f 0x10000000 --es id {id} --es type {type_} {extra}')
def shot(name):
    sh('screencap -p /sdcard/s.png'); adb('pull','/sdcard/s.png','/tmp/s.png')
    subprocess.run('convert /tmp/s.png -resize 360x -quality 45 /tmp/s.jpg',shell=True)
    print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode())
def ok(name,cond,info=''):
    print(('GECTI ' if cond else 'KALDI ')+name,'' if cond else info)
    if not cond: fails.append(name)
def wait(cond,t=25):
    e=time.time()+t
    while time.time()<e:
        v=cond()
        if v: return v
        time.sleep(1)
    return None
def has(s): return lambda: any(s in t for t in texts())

time.sleep(2)
api=sh('getprop ro.build.version.sdk').strip(); print('API',api)
q=lambda a,t,d='': sh(f'cmd package query-activities --brief -a {a} -c android.intent.category.DEFAULT -t {t} {d}')
for t in ('application/pdf','application/epub+zip','text/plain'): ok('VIEW listesinde '+t, P in q('android.intent.action.VIEW',t,'-d content://com.whatsapp.provider.media/item/x'), q('android.intent.action.VIEW',t,'-d content://com.whatsapp.provider.media/item/x'))
ok('SEND listesinde pdf', P in q('android.intent.action.SEND','application/pdf'), q('android.intent.action.SEND','application/pdf'))
ok('SEND listesinde yazi yok', P+'/' not in q('android.intent.action.SEND','text/plain'))
ok('VIEW listesinde resim yok', P+'/' not in q('android.intent.action.VIEW','image/png','-d content://x/y'))

# 1 soguk acilis
sh('logcat -c'); send('pdf','application/pdf')
r=wait(lambda: files() and 'Ders notu.pdf' in files(),60)
DB=[x for x in sh(f'run-as {P} ls databases').split() if x.endswith('.db')][0]; print('DB',DB)
time.sleep(4); print(files(),books(),texts()); shot('1-pdf')
b=books(); ok('pdf eklendi',len(b)==1 and b[0][1]=='Ders notu.pdf' and b[0][2]=='Ders notu',b)
sh('input keyevent 4'); time.sleep(3); print(texts()); shot('2-kutuphane')
ok('geri: kutuphane','Kütüphane' in texts(),texts())
ok('kapak uretildi',bool(wait(lambda: db('select coverState from books')[0][0]==1)),db('select coverState,coverPath from books'))

# 2 ayni dosya baska adla: konum korunur
tap('Ders notu'); time.sleep(3)
for _ in range(2): sh('input swipe 500 1300 500 300 300'); time.sleep(1)
time.sleep(2); sh('input keyevent 4'); time.sleep(3)
pos=db('select key,locator,page from reading_positions'); print('konum',pos)
send('pdfagain','application/pdf'); time.sleep(6); print(texts()); shot('3-ayni-dosya')
ok('ikinci kopya yok',files()==['Ders notu.pdf'] and len(books())==1,(files(),books()))
pos2=db('select key,locator,page from reading_positions'); print('konum',pos2); ok('konum ilerlemis ve korundu',bool(pos) and pos[0][2]>1 and pos2[0][2]==pos[0][2],(pos,pos2))

# 3 baska kitap acikken, ayni adli farkli dosya
send('pdf2','application/pdf'); time.sleep(6); print(files())
ok('ayni adli farkli dosya',files()==['Ders notu (2).pdf','Ders notu.pdf'],files())
acts=sh('dumpsys activity activities'); n=len(set(re.findall(r'ActivityRecord\{\w+ u0 '+P+r'/\.MainActivity[^}]*\}',acts))); ok('tek pencere',n==1,n)
last=books()[-1]; ok('acik kitap degisti',last[1]=='Ders notu (2).pdf' and last[7] and last[7]==max(x[7] or 0 for x in books()),books())
# ayni kitap ekrandayken yeniden
send('pdf2','application/pdf'); time.sleep(5); ok('ekrandaki kitap',len(books())==2,books())
sh('input keyevent 4'); time.sleep(2); ok('tek geri kutuphaneye','Kütüphane' in texts(),texts())

send('noname','application/pdf'); ok('adsiz dosya',bool(wait(lambda:'Kitap.pdf' in files())),files()); time.sleep(3)
send('epubaspdf','application/pdf'); ok('icerik epub',bool(wait(lambda:'yanlis.epub' in files())),files()); time.sleep(8); print(texts()); shot('4-epub')
send('txt','text/plain'); ok('txt',bool(wait(lambda:'Notlar şğü.txt' in files())),files()); time.sleep(8); print(texts()); shot('5-txt')
send('cbz','application/x-cbz','--ez send true'); ok('cbz paylas',bool(wait(lambda:'Cizgi.cbz' in files())),files()); time.sleep(4); shot('6-cbz')
send('fb2zip','application/x-fictionbook+xml','--ez send true'); ok('fb2.zip',bool(wait(lambda:'roman.fb2' in files())),files()); time.sleep(6); print(texts()); shot('7-fb2')
send('evil','application/pdf'); time.sleep(6); f=[x for x in files() if 'databases' in x]; print(f); ok('kotu ad',len(f)==1 and '/' not in f[0],files())

n0=(files(),len(books()))
for id,t,x,msg in (('broken','application/pdf','','desteklenen bir kitap değil'),('empty','application/pdf','','desteklenen bir kitap değil'),('docx','application/epub+zip','','desteklenen bir kitap değil'),('pdf','application/pdf','--ez nogrant true','okuma izni yok'),('pipefail','application/pdf','','Dosya alınamadı')):
    send(id,t,x); r=wait(has(msg),15); ok('hata: '+id+x,bool(r),texts()); 
    if id in('broken','pipefail'): shot('8-hata-'+id); print([t for t in texts() if 'osya' in t])
    tap('Tamam')
ok('hatali dosya eklenmedi',(files(),len(books()))==n0,(files(),books()))
print('gecici',sh(f'run-as {P} ls cache')); ok('gecici dosya kalmadi','incoming' not in sh(f'run-as {P} ls cache'))

# yavas gonderen: bekleme, vazgecme
send('slow','application/pdf'); time.sleep(3); shot('9-bekleme'); sh('input keyevent 4'); time.sleep(12)
ok('vazgecince eklenmedi','yavas.pdf' not in files(),files())
send('slow','application/pdf'); ok('yavas dosya geldi',bool(wait(lambda:'yavas.pdf' in files(),30)),files()); time.sleep(3)

# yenileme: kayitlar yerinde
sh('input keyevent 4'); time.sleep(2); nb=len(books()); sh('input swipe 500 700 500 1700 400'); time.sleep(5); shot('10-kutuphane')
ok('taramada kayit kaybolmaz/artmaz',len(books())==nb,(nb,books()))
ids=[x[0] for x in books()]
sh(f'am force-stop {P}'); sh(f'am start -n {P}/.MainActivity'); time.sleep(8); print(texts()); ok('yeniden acilista ayni',[x[0] for x in books()]==ids and 'Kütüphane' in texts(),books())
# son uygulamalardan: eski istek islenmez (bayrak LAUNCHED_FROM_HISTORY)
# klasor penceresi
tap('Diğer'); tap('Klasörler'); t=texts(); print(t); ok('klasor silinemez','Açılan dosyalar' in t and 'Kaldır' not in t,t); shot('11-klasorler'); tap('Kapat')
# kaldir -> yeniden ac -> geri gelir; dosyayi sil
def card(t): return tap(t,long=True)
tap('Ara'); sh('input text yanlis'); time.sleep(1); sh('input keyevent 4'); time.sleep(1)
print(texts())
tap('Aramayı kapat')
r=db("select id,title,fingerprint from books where fileName='yanlis.epub'"); print(r); title=r[0][1]
card('roman') or card('Deneme FB2'); time.sleep(1); print(texts()); shot('12-kart')
tap('Kaldır') or tap('Sil'); print(texts()); 
x=dump(); 
tap('Kaldır'); time.sleep(3); m=db("select bookKey,hidden from book_marks"); print('isaret',m); ok('kaldirildi',any(h for _,h in m),m)
send('fb2zip','application/x-fictionbook+xml'); time.sleep(5); m=db("select bookKey,hidden from book_marks"); ok('yeniden acinca geri geldi',m and not any(h for _,h in m),m)
sh('input keyevent 4'); time.sleep(3)
card('Deneme FB2') or card('roman'); tap('Kaldır') or tap('Sil'); tap('Dosyayı da telefondan sil'); print(texts()); shot('13-sil'); tap('Dosyayı sil'); time.sleep(3)
ok('dosya silindi','roman.fb2' not in files() and not db("select 1 from books where fileName='roman.fb2'"),files())
print(texts())
c=sh('logcat -d -b crash'); ok('cokme yok','FATAL' not in c,c[-3000:])
print(sh('logcat -d *:E | grep -i ecreader | tail -20'))
print('\nSONUC API',api,'KALAN:',fails); sys.exit(bool(fails))
