import subprocess, random, datetime, time, re, sys, sqlite3, os, base64, glob, xml.etree.ElementTree as ET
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
    subprocess.run('convert /tmp/s.png -resize 800x800^ -quality 70 /tmp/s.jpg',shell=True)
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
