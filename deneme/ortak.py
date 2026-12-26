import struct, json, hashlib, uuid, subprocess, time, re, sys, sqlite3, os, base64, glob, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'; D='/data/data/'+P; fails=[]; W,H=1080,2340; KISIM=sys.argv[1] if len(sys.argv)>1 else ''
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
    """Listede bulur ve ekranin ortasina getirir: alttaki dugme (Klasör ekle) ustunu ortmesin."""
    for _ in range(n): sh(f'input swipe {W//2} {int(H*.35)} {W//2} {int(H*.8)} 150')
    time.sleep(4)
    for _ in range(n+4):
        f=nodes(label,True)
        if f:
            y=box(f[-1])[1]
            if y>H*.6: sh(f'input swipe {W//2} {int(H*.7)} {W//2} {int(H*.7-(y-H*.45))} 900'); time.sleep(1.5)
            return True
        swipe(); time.sleep(1)
    print('   !! listede yok:',label,texts()); fails.append('liste: '+label); return False
def pull():
    for s in ('','-wal','-shm'):
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        d=adb('exec-out',f'cat {D}/databases/ecreader.db{s} 2>/dev/null',bin=True)
        if d and b'No such file' not in d[:200] and s!='-shm': open(f,'wb').write(d)
def db(q):
    pull(); c=sqlite3.connect('/tmp/t.db'); r=c.execute(q).fetchall(); c.close(); return r
def edit(fn):
    pull(); c=sqlite3.connect('/tmp/t.db'); fn(c); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    adb('push','/tmp/t.db','/data/local/tmp/t.db'); sh('chmod 644 /data/local/tmp/t.db')
    sh(f'cat /data/local/tmp/t.db > {D}/databases/ecreader.db; rm -f {D}/databases/ecreader.db-wal {D}/databases/ecreader.db-shm')
def stop(): sh(f'am force-stop {P}'); time.sleep(1)
def start(t=4): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(t)
def put(f):
    n=os.path.basename(f); adb('push',f,'/data/local/tmp/k.epub'); sh('chmod 644 /data/local/tmp/k.epub')
    u=sh(f'stat -c %u {D}').strip(); sh(f'mkdir -p {D}/no_backup/opened; cp /data/local/tmp/k.epub "{D}/no_backup/opened/{n}"; chown -R {u}:{u} {D}/no_backup; restorecon -RF {D}/no_backup')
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
adb('root'); time.sleep(3); adb('wait-for-device'); api=sh('getprop ro.build.version.sdk').strip(); print('API',api,sh('wm size').strip(),sh('wm density').strip())
subprocess.run(['python3',os.path.dirname(os.path.abspath(__file__))+'/kitap.py','/tmp/ornek'],check=True)


def kur(apk): print(adb('install','-r',f'/tmp/{apk}.apk').strip()[-60:])
def ilk(apk):
    """apk kurulur, ornek kitaplar uygulamanin kendi klasorune konur ve taranir; {dosya: anahtar} doner."""
    kur(apk); start(5); stop()
    for f in sorted(glob.glob('/tmp/ornek/ilk/*')): put(f)
    edit(lambda c: c.execute("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Açılan dosyalar',1)"))
    start(6); ok(apk+': 15 kitap tarandi',wait(lambda: db('select count(*) from books')[0][0]==15 and pending()==0,90),db('select fileName,coverState from books')); time.sleep(3); stop()
    return dict(db('select fileName,fingerprint from books'))
def seri(name): return sorted(r[0] for r in db(f"select b.fileName from books b join series_books x on x.bookKey=b.fingerprint where x.series='{name}'"))
def seriler(): return {n:seri(n) for (n,) in db('select distinct series from series_books where series is not null')}
def kart(baslik,dugme):
    """Listede [baslik] kartinin altindaki [dugme]ye dokunur."""
    for _ in range(3):
        d=[n for n in dump().iter()]; t=[box(n) for n in d if baslik in lab(n)]
        b=[box(n) for n in d if dugme in lab(n)]
        if t:
            alt=[x for x in b if x[1]>=t[0][1]]
            if alt:
                x1,y1,x2,y2=min(alt,key=lambda x:x[1]); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(2); return True
        sh(f'input swipe {W//2} {int(H*.7)} {W//2} {int(H*.5)} 300'); time.sleep(1.5)
    print('   !! kart yok:',baslik,dugme,texts()); fails.append(f'kart: {baslik}/{dugme}'); return False
def yaz(kutu,metin,sil=0):
    tap(kutu)
    if sil: sh('input keyevent 123'); [sh('input keyevent 67 67 67 67 67 67 67 67 67 67') for _ in range(sil)]
    sh(f"input text '{metin}'"); time.sleep(1); sh('input keyevent 4'); time.sleep(1)
def geri(): sh('input keyevent 4'); time.sleep(2)
def gorunum(ad):
    if has(ad): tap(ad)
def bitir():
    c=sh('logcat -d -b crash'); ok('cokme yok','Process: '+P not in c,c[-3000:])
    print('\nSONUC API',api,'KALAN:',fails); sys.exit(bool(fails))
H5=['holmes-1.epub','holmes-2.epub','holmes-3.epub','holmes-4.epub','holmes-5.epub']
HSIRA=['Kızıl Dosya','Dörtlerin İmzası','Baskerville Tazısı','Korku Vadisi','Holmes Anıları']
def sira(l,t=None): return [x for x in (t or texts()) if x in l]
def paketle(ad='Sherlock Holmes',anahtarlar=()):
    stop(); edit(lambda c:(c.execute("delete from shelf_books where shelfId in (select id from shelves where name=?)",(ad,)),c.execute("delete from shelves where name=?",(ad,)),[c.execute("insert or replace into series_books values(?,?,?)",(k,ad,int(time.time()*1000))) for k in anahtarlar]))
def vi(n):
    b=b''
    while True:
        b+=bytes([n&127|(128 if n>127 else 0)]); n>>=7
        if not n: return b
def prefs(**kw):
    out=b''
    for k,v in kw.items():
        val=b'\x08'+bytes([v]) if isinstance(v,bool) else b'\x39'+struct.pack('<d',v) if isinstance(v,float) else b'\x2a'+vi(len(v.encode()))+v.encode()
        e=b'\x0a'+vi(len(k))+k.encode()+b'\x12'+vi(len(val))+val; out+=b'\x0a'+vi(len(e))+e
    open('/tmp/p','wb').write(out); adb('push','/tmp/p','/data/local/tmp/p'); sh('chmod 644 /data/local/tmp/p')
    sh(f"run-as {P} sh -c 'mkdir -p files/datastore; cp /data/local/tmp/p files/datastore/settings.preferences_pb'")

def tema(t):
    f=f'deneme/tema/{t}.json'; d=bytearray(hashlib.md5(json.load(open(f))['name'].encode()).digest()); d[6]=d[6]&0x0f|0x30; d[8]=d[8]&0x3f|0x80; i=str(uuid.UUID(bytes=bytes(d)))
    stop(); adb('push',f,'/data/local/tmp/t'); sh('chmod 644 /data/local/tmp/t'); sh(f"run-as {P} sh -c 'mkdir -p files/themes; cp /data/local/tmp/t files/themes/{i}'"); prefs(installed_theme=i); start(6)
