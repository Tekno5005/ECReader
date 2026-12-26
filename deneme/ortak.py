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
    print(f'\n### {id} {type_} {extra}'); print(sh(f'am start -n test.gonderen/.SendActivity -f 0x34000000 --es id {id} --es type {type_} {extra}').strip()[-160:])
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

import hashlib
sh('settings put secure immersive_mode_confirmations confirmed'); time.sleep(1)
api=int(sh('getprop ro.build.version.sdk').strip()); print('API',api)
def shot(name):
    sh('screencap -p /sdcard/s.png'); adb('pull','/sdcard/s.png',f'/tmp/{name}.png')
    subprocess.run(f'convert /tmp/{name}.png -resize 540x -quality 72 /tmp/s.jpg',shell=True)
    print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode(),flush=True)
def same(a,b,crop=''):
    r=subprocess.run(f'compare -metric AE {crop} /tmp/{a}.png /tmp/{b}.png null:',shell=True,capture_output=True); return r.stderr.decode().strip()
def start(): sh(f'am start -n {P}/.MainActivity'); time.sleep(6)
def restart(): sh(f'am force-stop {P}'); time.sleep(1); start()
def back(): sh('input keyevent 4'); time.sleep(2)
def frames():
    m=re.search(r'Total frames rendered: (\d+)',sh(f'dumpsys gfxinfo {P}')); return int(m.group(1)) if m else -1
def rate(s=6):
    a=frames(); time.sleep(s); return (frames()-a)/s
def pick(name):
    menu=False
    for i in range(9):
        t=texts()
        if any(name==x or name==x.rsplit('.',1)[0] for x in t): return tap(name)
        if any(x.startswith('alice') for x in t): sh('input swipe 540 1500 540 700 400'); time.sleep(2); continue
        if 'aaKitap' in t: tap('aaKitap'); continue
        dev=[x for x in t if re.search(r'SDK|sdk|[Ii]nternal storage|Pixel',x) and not x.startswith('Show')]
        if 'Downloads' in t and dev: tap(dev[-1]); continue
        if not menu and 'More options' in t:
            menu=True; tap('More options'); t2=texts(); s=[x for x in t2 if x.startswith('Show internal')]
            print('   secenek',t2[-8:]); tap(s[0]) if s else back(); continue
        if 'Show roots' in t and 'Downloads' not in t: tap('Show roots'); print('   kokler',texts()[-8:]); continue
        print('   secici',t[:20]); time.sleep(1)
    return False
