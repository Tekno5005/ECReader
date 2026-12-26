import subprocess, time, re, sys, sqlite3, os, base64, struct, xml.etree.ElementTree as ET
from PIL import Image, ImageChops
P='io.github.tekno5005.ecreader'; fails=[]
def adb(*a, bin=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=180)
    return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
def ok(name,cond,info=''):
    print(('GECTI ' if cond else 'KALDI ')+name,'' if cond else info,flush=True)
    if not cond: fails.append(name)
    return cond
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
def has(s): return any(s in t for t in texts())
def box(n): return tuple(map(int,re.findall(r'\d+',n.get('bounds'))))
def nodes(label,exact=False): return [n for n in dump().iter() if any((label==t if exact else label in t) for t in lab(n))]
def xy(x,y,s=1.5): sh(f'input tap {int(x)} {int(y)}'); time.sleep(s)
def tap(label,exact=False,last=False):
    for _ in range(4):
        f=nodes(label,exact)
        if f: break
        time.sleep(1.5)
    else:
        print('   !! bulunamadi:',label,texts()); fails.append('dokunma: '+label); return False
    x1,y1,x2,y2=box(f[-1 if last else 0]); xy((x1+x2)//2,(y1+y2)//2); return True
def img():
    for _ in range(3):
        c=sh('screencap -p /sdcard/s.png'); d=adb('pull','/sdcard/s.png','/tmp/s.png')
        if os.path.exists('/tmp/s.png'): break
        print('   ekran alinamadi',c,d); time.sleep(5)
    return Image.open('/tmp/s.png').convert('RGB').copy()
def show(name,im=None,w=430):
    im=im or img(); im=im.resize((w,int(im.height*w/im.width))) if im.width<im.height else im.resize((int(im.width*w/im.height),w))
    im.save('/tmp/s.jpg',quality=62); print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode(),flush=True)
def diff(a,b,top=0,bottom=0):
    if a.size!=b.size: return 10**9
    c=(0,top,a.width,a.height-bottom); d=ImageChops.difference(a.crop(c),b.crop(c)).convert('L').point(lambda v:255 if v>24 else 0)
    return d.histogram()[255]
def size(): return img().size
def pull():
    for s in ('','-wal'):
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        d=adb('exec-out',f'run-as {P} cat databases/ecreader.db{s}',bin=True)
        if d and b'No such file' not in d[:200]: open(f,'wb').write(d)
def db(q):
    pull(); c=sqlite3.connect('/tmp/t.db'); r=c.execute(q).fetchall(); c.close(); return r
def edit(*qs):
    pull(); c=sqlite3.connect('/tmp/t.db'); [c.execute(q) for q in qs]; c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    adb('push','/tmp/t.db','/data/local/tmp/t.db'); sh('chmod 644 /data/local/tmp/t.db')
    o=sh(f"run-as {P} sh -c 'cp /data/local/tmp/t.db databases/ecreader.db; rm -f databases/ecreader.db-wal databases/ecreader.db-shm'")
    if o.strip(): print(o)
def stop(): sh(f'am force-stop {P}'); time.sleep(.7)
def start(t=5): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(t)
def put(f,n):
    adb('push',f,'/data/local/tmp/k'); sh('chmod 644 /data/local/tmp/k')
    sh(f"run-as {P} sh -c 'mkdir -p no_backup/opened; cp /data/local/tmp/k \"no_backup/opened/{n}\"'")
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
def wait(cond,t=40):
    e=time.time()+t
    while time.time()<e:
        v=cond()
        if v: return v
        time.sleep(1.5)
def setup(apk):
    print(adb('install','-r','-g',apk).strip()[-60:]); start(5); stop()
    for f in FILES: put(f'/tmp/ornek/{f}',f)
    edit("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Açılan dosyalar',1)")
    start(6); ok('kitaplar tarandi',wait(lambda: db('select count(*) from books')[0][0]==len(FILES),60)); time.sleep(3); stop()
def book(f,keep=False,t=7,**kw):
    """Kitabi, verilen ayarlarla dogrudan acar."""
    stop(); prefs(auto_open_last=True,**kw)
    q=["update books set lastOpenedAt=null",f"update books set lastOpenedAt=5 where fileName='{f}'"]
    if not keep: q+=["delete from reading_positions","update books set progress=0,page=null"]
    edit(*q); start(t)
def page():
    """Alt bilgideki sayfa numarasi."""
    for t in texts():
        m=re.match(r'Sayfa (\d+) / (\d+)$',t)
        if m: return int(m[1]),int(m[2])
def pos(): time.sleep(1.5); return db('select key,locator from reading_positions') if False else db('select locator,progress from reading_positions')
def done():
    c=sh('logcat -d -b crash'); ok('cokme yok','Process: '+P not in c,c[-3500:])
    print('\nSONUC KALAN:',fails); sys.exit(bool(fails))
FILES=['alice.epub','ters.epub','alice.pdf']
def samples():
    import zipfile, shutil
    os.makedirs('/tmp/ornek',exist_ok=True); shutil.copy('samples/alice.epub','/tmp/ornek/alice.epub'); shutil.copy('samples/alice-ch1-2.pdf','/tmp/ornek/alice.pdf')
    with zipfile.ZipFile('/tmp/ornek/ters.epub','w') as z:
        z.writestr('mimetype','application/epub+zip',zipfile.ZIP_STORED)
        z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr('c.opf','<?xml version="1.0" encoding="utf-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="i">ters</dc:identifier><dc:title>Ters</dc:title><dc:language>ar</dc:language><meta property="dcterms:modified">2026-12-25T00:00:00Z</meta></metadata><manifest><item id="n" href="n.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine page-progression-direction="rtl"><itemref idref="a"/></spine></package>')
        z.writestr('n.xhtml','<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>n</title></head><body><nav epub:type="toc"><ol><li><a href="a.xhtml">1</a></li></ol></nav></body></html>')
        z.writestr('a.xhtml','<html xmlns="http://www.w3.org/1999/xhtml" dir="rtl"><head><title>t</title></head><body>'+''.join(f'<p>{i} هذا نص تجريبي طويل للقراءة من اليمين إلى اليسار في هذا الكتاب الصغير.</p>' for i in range(400))+'</body></html>')
samples()
sh('settings put global hidden_api_policy 1; settings put secure immersive_mode_confirmations confirmed; svc power stayon true')
API=int(sh('getprop ro.build.version.sdk').strip()); print('API',API,sh('wm size').strip(),sh('wm density').strip())
CUT='com.android.internal.display.cutout.emulation.tall'
def cutout(on): sh(f'cmd overlay {"enable" if on else "disable"} {CUT}'); time.sleep(4)
