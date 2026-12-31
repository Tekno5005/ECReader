import subprocess, time, re, sys, os, base64, threading, socket, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'; NOW=lambda:int(time.time()*1000)
fails=[]; T0=time.time()
def say(*a): print(f'[{int(time.time()-T0):4}]',*a,flush=True)
class Dev:
    def __init__(s,ser,ad): s.ser=ser; s.ad=ad
    def adb(s,*a,bin=False,t=90):
        try: r=subprocess.run(['adb','-s',s.ser,*a],capture_output=True,timeout=t)
        except subprocess.TimeoutExpired: return b'' if bin else 'ZAMAN'
        return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
    def sh(s,c,t=90): return s.adb('shell',c,t=t)
    def dump(s):
        for _ in range(4):
            s.sh('uiautomator dump /sdcard/d.xml'); x=s.adb('exec-out','cat','/sdcard/d.xml',bin=True)
            try: return ET.fromstring(x)
            except ET.ParseError: time.sleep(1)
        return ET.Element('x')
    def texts(s): return [t for n in s.dump().iter() for t in (n.get('text'),n.get('content-desc')) if t]
    def has(s,x): return any(x in t for t in s.texts())
    def tap(s,label,kaydir=True):
        for k in range(3):
            for n in s.dump().iter():
                if label in (n.get('text') or '') or label==(n.get('content-desc') or ''):
                    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
                    s.sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(1); return True
            if kaydir: s.sh('input swipe 500 1500 500 700 200')
            time.sleep(1)
        say('   !! bulunamadi:',s.ad,label,s.texts()); return False
    def sql(s,q):
        open(f'/tmp/{s.ad}.sql','w').write(q); s.adb('push',f'/tmp/{s.ad}.sql','/data/local/tmp/q.sql'); s.sh('chmod 644 /data/local/tmp/q.sql')
        return s.sh(f"cd /data/data/{P}; sqlite3 databases/ecreader.db < /data/local/tmp/q.sql; chown -R $(stat -c %u:%g .) databases; restorecon -R databases >/dev/null 2>&1").strip()
    def start(s): s.sh(f'am start -n {P}/.MainActivity')
    def stop(s): s.sh(f'am force-stop {P}')
    def home(s): s.sh('input keyevent 3')
    def ip(s): m=re.search(r'inet (\d+\.\d+\.\d+\.\d+)',s.sh('ip -4 addr show wlan0')); return m and m.group(1)
    def ports(s,pkg=P):
        uid=re.search(r'userId=(\d+)|appId=(\d+)',s.sh(f'dumpsys package {pkg}')); uid=uid.group(1) or uid.group(2)
        r=set()
        for f in ('tcp','tcp6'):
            for l in s.sh(f'cat /proc/net/{f}').split('\n')[1:]:
                c=l.split()
                if len(c)>7 and c[3]=='0A' and c[7]==uid: r.add(int(c[1].split(':')[1],16))
        return sorted(r)
    def shot(s,name):
        f=f'/tmp/{name}-{s.ad}'; open(f+'.png','wb').write(s.adb('exec-out','screencap','-p',bin=True))
        subprocess.run(f'convert {f}.png -resize 330x -quality 40 {f}.jpg',shell=True); print(f'RESIM {name}-{s.ad} '+base64.b64encode(open(f+'.jpg','rb').read()).decode(),flush=True)
    def crash(s): return s.adb('logcat','-d','-b','crash')
    def syncscreen(s):
        s.stop(); s.start(); time.sleep(4)
        for _ in range(4):
            s.tap('Ayarlar',False); time.sleep(1); s.sh('input swipe 500 1700 500 500 300'); time.sleep(1)
            if s.has('Eşitleme'): s.tap('Eşitleme'); return
A=Dev('emulator-5554','A'); B=Dev('emulator-5556','B')
def ok(n,c,i=''):
    say(('GECTI ' if c else 'KALDI ')+n,'' if c else i)
    if not c: fails.append(n)
    return c
def wait(f,t=30):
    e=time.time()+t
    while time.time()<e:
        v=f()
        if v: return v
        time.sleep(1)
def both(f): 
    th=[threading.Thread(target=f,args=(d,)) for d in (A,B)]; [t.start() for t in th]; [t.join() for t in th]
def pos(k,p,at): return f"insert or replace into reading_positions values('{k}','pdf:{p}:0.0',{p/100},{at},{p},100);"
def eslestir():
    """Arayuzden eslestirir; iki ekrandaki kodu dondurur."""
    def git(d): d.syncscreen(); d.tap('Cihaz eşleştir')
    both(git)
    an=wait(lambda:next((t.split(': ')[1] for t in A.texts() if t.startswith('Bu cihazın adı')),None)); bn=wait(lambda:next((t.split(': ')[1] for t in B.texts() if t.startswith('Bu cihazın adı')),None))
    say('adlar',an,'|',bn)
    if not ok('A, B\'yi buldu',bool(an and bn and wait(lambda:bn in A.texts(),45)),A.texts()): A.shot('bulunamadi'); return None
    ok('B, A\'yı buldu',bool(wait(lambda:an in B.texts(),30)),B.texts())
    A.shot('1-arama'); A.tap(bn,False)
    kod=lambda d: wait(lambda:next((t for t in d.texts() if re.fullmatch(r'\d{3} \d{3}',t)),None),20)
    ka,kb=kod(A),kod(B); say('kodlar',ka,kb); ok('kodlar aynı',ka and ka==kb,(A.texts(),B.texts())); B.shot('2-kod')
    return ka


import glob
A.adb('root'); B.adb('root'); time.sleep(4)
subprocess.run(['python3','deneme/kitap.py','/tmp/ornek'],check=True)
SECIM=['holmes-1.epub','holmes-2.epub','holmes-3.epub','alice.epub']
for d,apk in ((A,os.environ.get('APKA','e019')),(B,'yeni')):
    say(d.ad,'API',d.sh('getprop ro.build.version.sdk').strip(),'IP',wait(d.ip,150),d.adb('install','-r',f'/tmp/{apk}.apk').strip()[-20:]); d.sh('settings put secure immersive_mode_confirmations confirmed'); d.sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
    d.start(); time.sleep(7); d.stop()
    for f in SECIM:
        d.adb('push','/tmp/ornek/ilk/'+f,'/data/local/tmp/k.epub'); d.sh('chmod 644 /data/local/tmp/k.epub'); d.sh(f"cd /data/data/{P}; mkdir -p no_backup/opened; cp /data/local/tmp/k.epub no_backup/opened/{f}; chown -R $(stat -c %u:%g .) no_backup; restorecon -R no_backup")
    say(d.sql("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Acilan',1);"))
    d.start(); ok(d.ad+' dort kitabi taradi',bool(wait(lambda:d.sql('select count(*) from books where coverState=1;')=='4',60)),d.sql('select fileName,coverState from books;')); time.sleep(3); d.stop()
for d in (A,B):
    for _ in range(2):
        if d.has('Wait'): d.tap('Wait',False); time.sleep(6)
K=dict(l.split('|') for l in A.sql('select fileName,fingerprint from books;').split()); KB=dict(l.split('|') for l in B.sql('select fileName,fingerprint from books;').split()); ok('parmak izleri ayni',K==KB,(K,KB))
t=NOW()-3600_000; h=[K[f] for f in SECIM]; SIRA="select fileName,ifnull(customSeriesIndex,'-') from series_books left join book_marks using(bookKey) join books on series_books.bookKey=fingerprint order by customSeriesIndex,fileName;"
A.sql("delete from shelves; delete from shelf_books;"+''.join(f"insert into series_books values('{k}','Karisik',{t});" for k in h)); B.sql("delete from shelves; delete from shelf_books;")
if not eslestir(): sys.exit('eslesmedi')
both(lambda d:d.tap('Aynı, eşleştir',False)); wait(lambda:B.has('eşleştirildi'),10); both(lambda d:d.tap('Tamam',False))
ok('seri B\'ye gitti',bool(wait(lambda:B.sql('select count(*) from series_books;')=='4',40)),B.sql(SIRA))
T=NOW()
A.stop(); A.sql(f"insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values('ua','Rabbit','rabbit','x',{T},{T},0);"+f"insert or replace into reading_positions values('{h[0]}','{{}}',0.42,{T},42,100);"); A.start()
ok('A\'nin kelimesi B\'de',bool(wait(lambda:'Rabbit' in B.sql('select word from vocabulary;'),60)),B.sql('select word from vocabulary;')); ok('A\'nin konumu B\'de',bool(wait(lambda:'0.42' in B.sql('select progress from reading_positions;'),20)),B.sql('select * from reading_positions;'))
B.stop(); B.sql(f"insert into annotations(uid,bookKey,kind,locator,progress,quote,note,createdAt,updatedAt,deleted) values('nb','{h[1]}',1,'{{}}',0.3,'q','B notu',{T},{T},0);"); B.start()
ok('B\'nin notu A\'da',bool(wait(lambda:'B notu' in A.sql('select note from annotations;'),60)),A.sql('select note from annotations;'))
both(lambda d:(d.syncscreen(),time.sleep(3),d.shot('esitleme')))
for d in (A,B): ok(d.ad+' cokme yok','Process: '+P not in d.crash(),d.crash()[-2000:])
for d in (A,B): say(d.ad,[l for l in d.adb('logcat','-d').splitlines() if re.search('ClassNotFound|NoClassDef|NoSuchMethod|NoSuchField|VerifyError|AbstractMethod',l)][:20])
say('SONUC KALAN:',fails); sys.exit(bool(fails))
