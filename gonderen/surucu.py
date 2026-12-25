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


def swipe(x1,y1,x2,y2,ms=250): sh(f'input swipe {x1} {y1} {x2} {y2} {ms}'); time.sleep(2)
time.sleep(2)
api=sh('getprop ro.build.version.sdk').strip(); print('API',api, sh('dumpsys package com.google.android.webview | grep versionName'), sh('dumpsys package com.android.webview | grep versionName'), sh('wm size'))
W='application/vnd.openxmlformats-officedocument.'
T={'docx':W+'wordprocessingml.document','xlsx':W+'spreadsheetml.sheet','pptx':W+'presentationml.presentation'}
for k,t in T.items():
    for a in ('VIEW','SEND'):
        r=sh(f'cmd package query-activities --brief -a android.intent.action.{a} -c android.intent.category.DEFAULT -t {t} '+('-d content://com.whatsapp.provider.media/item/x' if a=='VIEW' else ''))
        ok(f'{a} listesinde {k}', P in r, r)
sh('logcat -c')
def openf(f,extra='',expect=None,t=60):
    t0=time.time(); send(f,T[f.split('.')[-1]],extra)
    r=wait(has(expect),t) if expect else time.sleep(6)
    if expect: ok(f'{f} acildi ({time.time()-t0:.1f} sn)',bool(r),texts())
    time.sleep(2)
openf('word.docx'); shot('w1'); print(texts())
for i in range(2,6): swipe(900,1200,150,1200); shot(f'w{i}')
sh('input tap 540 1100'); time.sleep(2); print(texts()); shot('w-menu'); tap('İçindekiler'); print(texts()); shot('w-toc'); tap('Formüller'); time.sleep(2); shot('w-formul')
sh('input keyevent 4'); time.sleep(2)
openf('excel.xlsx'); shot('x1'); swipe(900,1200,150,1200,400); shot('x2-yana'); swipe(540,1900,540,700,400); shot('x3-asagi'); sh('input tap 540 1100'); time.sleep(2); shot('x-menu'); tap('Görünüm') or tap('Ayarlar') or tap('Okuma ayarları'); print(texts()); shot('x-ayar'); sh('input keyevent 4'); time.sleep(1); sh('input keyevent 4'); time.sleep(2)
openf('sunu.pptx','--ez send true'); shot('p1'); swipe(900,1200,150,1200); shot('p2'); swipe(900,1200,150,1200); swipe(900,1200,150,1200); shot('p4'); sh('input keyevent 4'); time.sleep(2)
openf('genis.docx'); shot('g1'); sh('input keyevent 4'); time.sleep(2)
t0=time.time(); send('dev.xlsx',T['xlsx']); time.sleep(4); shot('dev-a'); time.sleep(16); shot('dev-b'); print(sh('logcat -d -s ECReaderAcilis | tail -40')); sh('input keyevent 4'); time.sleep(2)
send('eski.docx',T['docx']); r=wait(has('eski .doc'),20); ok('eski doc hatasi',bool(r),texts()); shot('e1'); tap('Tamam')
print(files(), texts()); shot('kutuphane')
c=sh('logcat -d -b crash'); ok('cokme yok','FATAL' not in c,c[-3000:])
print(sh('logcat -d | grep -iE "chromium.*(error|CONSOLE)|AndroidRuntime" | tail -20'))
print('\nSONUC API',api,'KALAN:',fails); sys.exit(bool(fails))
