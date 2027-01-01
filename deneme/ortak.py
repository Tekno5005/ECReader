# Gecici: emulator deneme yardimcilari.
import subprocess, time, re, sys, sqlite3, os, base64, json, urllib.request, zipfile, xml.etree.ElementTree as ET
import websocket
P='io.github.tekno5005.ecreader'; fails=[]; W,H=1080,2340; APK=os.environ.get('APK','yeni')
def adb(*a, bin=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=180)
    return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
def ic(c):
    """Uygulamanin klasorunde komut: yayin derlemesinde run-as calismaz, emulator root'tur."""
    D=f'/data/data/{P}'; return sh(f"cd {D} && {c}; for d in databases files no_backup; do [ -e {D}/$d ] && chown -R $(stat -c %u:%g {D}) {D}/$d && restorecon -R {D}/$d; done")
def kok():
    adb('root'); time.sleep(3); adb('wait-for-device'); assert 'uid=0' in sh('id'),sh('id')
def ekran(): return W,H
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
            if t not in r: r.append(t[:80])
    return r
def box(n): return tuple(map(int,re.findall(r'-?\d+',n.get('bounds'))))
def nodes(label,exact=False): return [n for n in dump().iter() if any((label==t if exact else label in t) for t in lab(n))]
def tap(label,exact=False,last=False):
    for _ in range(4):
        f=nodes(label,exact)
        if f: break
        time.sleep(1.5)
    if not f: print('   !! bulunamadi:',label,texts()); fails.append('dokunma: '+label); return False
    x1,y1,x2,y2=box(f[-1 if last else 0]); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(1.5); return True
def pull():
    for s in ('','-wal'):
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        d=adb('exec-out',f'cat /data/data/{P}/databases/ecreader.db{s} 2>/dev/null',bin=True)
        if d: open(f,'wb').write(d)
def db(q):
    for k in range(5): # uygulama yazarken alinan kopya bozuk olabilir
        pull(); c=sqlite3.connect('/tmp/t.db')
        try: return c.execute(q).fetchall()
        except sqlite3.DatabaseError as e:
            if k==4: raise
            time.sleep(1)
        finally: c.close()
def edit(fn):
    pull(); c=sqlite3.connect('/tmp/t.db'); fn(c); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    adb('push','/tmp/t.db','/data/local/tmp/t.db'); sh('chmod 644 /data/local/tmp/t.db')
    ic(f"cp /data/local/tmp/t.db databases/ecreader.db; rm -f databases/ecreader.db-wal databases/ecreader.db-shm")
def stop(): sh(f'am force-stop {P}'); time.sleep(1)
def start(t=5): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(t)
def put(f):
    n=os.path.basename(f); adb('push',f,'/data/local/tmp/k'); sh('chmod 644 /data/local/tmp/k')
    ic(f"mkdir -p no_backup/opened; cp /data/local/tmp/k \"no_backup/opened/{n}\"")
def shot(name,w=540):
    sh('screencap -p /sdcard/s.png'); adb('pull','/sdcard/s.png','/tmp/s.png')
    subprocess.run(f'convert /tmp/s.png -resize {w}x -quality 72 /tmp/s.jpg',shell=True)
    print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode())
def ok(name,cond,info=''):
    print(('GECTI ' if cond else 'KALDI ')+name,'' if cond else info)
    if not cond: fails.append(name)
    return cond
def wait(cond,t=30):
    e=time.time()+t
    while time.time()<e:
        v=cond()
        if v: return v
        time.sleep(.5)
    return None
# --- ayarlar (DataStore protobuf'u elle yazilir)
def vi(n):
    o=b''
    while True:
        b=n&127; n>>=7
        if n: o+=bytes([b|128])
        else: return o+bytes([b])
def fld(n,b): return vi(n<<3|2)+vi(len(b))+b
def prefs(**kw):
    out=b''
    for k,v in kw.items():
        val=b'\x08'+vi(int(v)) if isinstance(v,bool) else fld(5,v.encode())
        out+=fld(1,fld(1,k.encode())+fld(2,val))
    open('/tmp/p','wb').write(out); adb('push','/tmp/p','/data/local/tmp/p'); sh('chmod 644 /data/local/tmp/p')
    ic(f"mkdir -p files/datastore; cp /data/local/tmp/p files/datastore/settings.preferences_pb")
SINIF='ClassNotFoundException|NoClassDefFoundError|NoSuchMethod|NoSuchField|VerifyError|AbstractMethodError|IncompatibleClassChange|IllegalAccessError|ExceptionInInitializer|UnsatisfiedLink'
COKME=[]; SINIFLAR=[]; OLAY=[]
def topla():
    """Gunlugu biriktirip temizler: aradaki cokmeler kaybolmasin (Java ve yerel)."""
    c=sh('logcat -d -b crash'); (COKME.append(c) if re.search(r'(Process: |>>> )'+re.escape(P),c) else None)
    OLAY.extend(l for l in sh('logcat -d -b events').splitlines() if P in l and re.search('am_(crash|anr|proc_died|kill|low_memory)',l) and 'stop '+P not in l)
    SINIFLAR.extend(l for l in sh('logcat -d').splitlines() if re.search(SINIF,l)); sh('logcat -c; logcat -b events -c')
def onde(): return P in sh('dumpsys activity activities | grep -iE "mResumedActivity|topResumedActivity|ResumedActivity:"')
KEYS={}; EK={}
def words(*ws):
    def f(c):
        c.execute('delete from vocabulary')
        for i,w in enumerate(ws): c.execute("insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values(?,?,?,?,1,1,0)",(f'u{i}',w,w.lower(),'x'))
    return f
def open_book(name,theme='LIGHT',turn='HORIZONTAL',vocab=None,at=None,more=None,t=6,log=False):
    """Kitabi uygulamayi bastan baslatarak acar."""
    stop(); prefs(theme_mode=theme,epub_page_turn=turn,pdf_page_turn='HORIZONTAL' if turn=='HORIZONTAL' else 'VERTICAL',auto_open_last=True,**EK)
    def f(c):
        if vocab is not None: words(*vocab)(c)
        c.execute('update books set lastOpenedAt=1'); c.execute('update books set lastOpenedAt=? where fileName=?',(int(time.time()*1000),name))
        key,=c.execute('select fingerprint from books where fileName=?',(name,)).fetchone(); KEYS[name]=key
        c.execute('delete from reading_positions')
        if at is not None: c.execute('insert into reading_positions(key,locator,progress,updatedAt) values(?,?,0.1,5)',(key,at if isinstance(at,str) else json.dumps(at)))
        if more: more(c,key)
    edit(f); topla(); start(t)
def loc(href,prog=0.0): return {'href':href,'type':'application/xhtml+xml','locations':{'progression':prog}}
def setup(files,apk=None):
    global api
    kok()
    sh('settings put global hidden_api_policy 1'); sh('settings put secure immersive_mode_confirmations confirmed')
    api=int(sh('getprop ro.build.version.sdk')); print('API',api,sh('dumpsys package com.google.android.webview | grep versionName').strip()[:60])
    print(adb('install','-r',f'/tmp/{apk or APK}.apk').strip()[-60:]); start(4); stop()
    for f in files: put(f)
    edit(lambda c: c.execute("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Acilan',1)"))
    start(4); ok('kitaplar tarandi',wait(lambda: db('select count(*) from books where fingerprint is not null')[0][0]==len(files),60),db('select fileName from books')); return api
# --- WebView (CDP)
SOCK={}
def pages():
    pid=sh(f'pidof {P}').strip().split()
    if not pid: return []
    adb('forward','tcp:9333',f'localabstract:webview_devtools_remote_{pid[0]}')
    try: r=json.load(urllib.request.urlopen('http://127.0.0.1:9333/json',timeout=10))
    except Exception as e: print('cdp',e); return []
    for p in r: p['d']=json.loads(p.get('description') or '{}')
    return [p for p in r if p.get('type')=='page' and p['d'].get('attached')]
def current():
    ps=pages(); return next((p for p in ps if p['d'].get('visible') and 0<=p['d'].get('screenX',0)<W and p['d'].get('screenX',0)+p['d'].get('width',0)<=W+2),None)
def ev(p,js):
    ws=websocket.create_connection(p['webSocketDebuggerUrl'].replace('localhost','127.0.0.1'),suppress_origin=True,timeout=60)
    ws.send(json.dumps({'id':1,'method':'Runtime.evaluate','params':{'expression':js,'returnByValue':True,'awaitPromise':True}}))
    while True:
        m=json.loads(ws.recv())
        if m.get('id')==1: break
    ws.close(); r=m['result']
    if 'exceptionDetails' in r: print('JS HATASI',r['exceptionDetails'].get('exception',{}).get('description','')[:300]); return None
    return r['result'].get('value')
DOCS="""var DOCS=(function(){var f=[...document.querySelectorAll('iframe')];return f.length?f.map(x=>{var r=x.getBoundingClientRect();return [x.contentDocument,r.left,r.top]}):[[document,0,0]]})();"""
def marked(p): return ev(p,"(function(){"+DOCS+"var o=[];DOCS.forEach(d=>{var h=d[0].defaultView.CSS.highlights&&d[0].defaultView.CSS.highlights.get('ecr-word');if(h)h.forEach(r=>{var x=d[0].createRange();x.setStart(r.startContainer,r.startOffset);x.setEnd(r.endContainer,r.endOffset);o.push(x.toString())})});return o})()")
def counts(l):
    r={}
    for x in l or []: k=re.sub(r'\s+',' ',x).lower(); r[k]=r.get(k,0)+1
    return r
def visible(p,rx="[A-Za-z]{5,}"):
    """Ekranda gorunen kelimeler: [kelime, x, y, w, h] pencere pikseli."""
    r=ev(p,"(function(){"+DOCS+"var o=[],k=devicePixelRatio,W=innerWidth,H=innerHeight;DOCS.forEach(d=>{var w=d[0].createTreeWalker(d[0].body,4),n;while(n=w.nextNode()){var e=n.parentElement.getBoundingClientRect();if(e.bottom+d[2]<0||e.top+d[2]>H)continue;for(var m,R=/"+rx+"/g;m=R.exec(n.data);){var g=d[0].createRange();g.setStart(n,m.index);g.setEnd(n,m.index+m[0].length);var b=g.getBoundingClientRect(),x=b.left+d[1],y=b.top+d[2];if(b.width&&x>=0&&x+b.width<=W&&y>=0&&y+b.height<=H)o.push([m[0],x*k,y*k,b.width*k,b.height*k])}}});return o})()") or []
    ox,oy=p['d'].get('screenX',0),p['d'].get('screenY',0)
    return [[w,x+ox,y+oy,a,b] for w,x,y,a,b in r]
def selected(p):
    r=ev(p,"(function(){"+DOCS+"for(var d of DOCS){var s=d[0].defaultView.getSelection();if(s.rangeCount&&!s.isCollapsed){var b=s.getRangeAt(0).getBoundingClientRect(),k=devicePixelRatio;return [s.toString(),(b.left+d[1])*k,(b.top+d[2])*k,(b.right+d[1])*k,(b.bottom+d[2])*k]}}return null})()")
    if not r: return None
    ox,oy=p['d'].get('screenX',0),p['d'].get('screenY',0)
    return r[0],[round(v) for v in (r[1]+ox,r[2]+oy,r[3]+ox,r[4]+oy)]
BAR=('Çevir','Sözlüğe ekle','Not al','Dinle')
def bar():
    b=[box(n) for n in dump().iter() if any(t in BAR for t in lab(n))]
    return (min(x[0] for x in b),min(x[1] for x in b),max(x[2] for x in b),max(x[3] for x in b)) if b else None
def press(w): sh('input swipe {0} {1} {0} {1} 900'.format(int(w[1]+w[3]/2),int(w[2]+w[4]/2))); time.sleep(1.8)
def size(w,h,d,rot=0):
    global W,H
    if w: sh(f'wm size {w}x{h}'); sh(f'wm density {d}'); W,H=w,h
    else: sh('wm size reset'); sh('wm density reset'); W,H=1080,2340
    time.sleep(3)
def end():
    c=sh('logcat -d -s chromium:E'); print('chromium hatalari:',c[-900:]); topla()
    ok('cokme yok',not COKME); print('\n'.join(COKME)[:9000])
    x=sh(f'dumpsys activity exit-info {P}') if api>=30 else ''; x=[l.strip() for l in x.splitlines() if 'reason=' in l]; print('CIKISLAR',{r:sum(r in l for l in x) for r in sorted({re.search(r'reason=\d+ \([^)]*\)',l).group(0) for l in x if re.search(r'reason=\d+ \([^)]*\)',l)})})
    print('OLAYLAR',*OLAY[:40],sep='\n')
    print('SINIF HATALARI',len(SINIFLAR),*SINIFLAR[:20],sep='\n')
    print('\nSONUC API',api,APK,sys.argv,'KALAN:',fails); sys.exit(bool(fails))
# --- kitaplar
XH='<?xml version="1.0" encoding="utf-8"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>x</title></head><body>%s</body></html>'
def epub(path,chapters,title):
    with zipfile.ZipFile(path,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('mimetype','application/epub+zip',zipfile.ZIP_STORED)
        z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        ids=range(len(chapters))
        z.writestr('c.opf',f'<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="i">d-{title}</dc:identifier><dc:title>{title}</dc:title><dc:language>en</dc:language><meta property="dcterms:modified">2026-12-25T00:00:00Z</meta></metadata><manifest><item id="n" href="n.xhtml" media-type="application/xhtml+xml" properties="nav"/>'+''.join(f'<item id="c{i}" href="c{i}.xhtml" media-type="application/xhtml+xml"/>' for i in ids)+'</manifest><spine>'+''.join(f'<itemref idref="c{i}"/>' for i in ids)+'</spine></package>')
        z.writestr('n.xhtml','<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>n</title></head><body><nav epub:type="toc"><ol>'+''.join(f'<li><a href="c{i}.xhtml">Bolum {i+1}</a></li>' for i in ids)+'</ol></nav></body></html>')
        for i,c in enumerate(chapters): z.writestr(f'c{i}.xhtml',XH%c)
def alice():
    z=zipfile.ZipFile('samples/alice.epub'); t=[]
    for n in sorted(x for x in z.namelist() if 'htm.xhtml' in x): t+=re.findall(r'<p\b.*?</p>',z.read(n).decode(),re.S)
    return [re.sub(r'<[^>]*>','',p).strip() for p in t]
TR='''<h1>Türkçe ve biçim</h1><p>Işık söndü. Sonra ışık yine yandı, IŞIK diye bağırdı.</p><p>İnsan insanı tanır; insan yanılır, İNSAN öğrenir.</p>
<p><b>V</b>ampire geldi; vam\u00ADpire gitti, <i>vampire</i>s kaldı, the vampire’s hat.</p><p>Bir ağaç<br/>ışık ve kırmızı ağaçlar, ağaç gölgesi.</p><p>give</p><p>up, but never give up; Give
 up gives upon.</p><p>note<sup>1</sup> and notebook, note. don’t won’t won.</p>'''
def docx(path,paras):
    with zipfile.ZipFile(path,'w') as z:
        z.writestr('[Content_Types].xml','<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
        z.writestr('_rels/.rels','<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="r1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
        z.writestr('word/document.xml','<?xml version="1.0"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>'+''.join(f'<w:p><w:r><w:t xml:space="preserve">{p}</w:t></w:r></w:p>' for p in paras)+'</w:body></w:document>')
os.makedirs('/tmp/k',exist_ok=True)
A='OEBPS/8620333367427747180_11-h-%d.htm.xhtml'
