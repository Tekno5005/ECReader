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
sh('mkdir -p /sdcard/aaKitap')
for f in ('samples/alice.epub','samples/alice-ch1-2.pdf'): adb('push',f,'/sdcard/aaKitap/')
for f in ('piksel.json','hatali.json'): adb('push','deneme/tema/'+f,'/sdcard/aaKitap/')
start(); shot('01-ilk')
# klasor
tap('Klasör seç'); time.sleep(2); pick('aaKitap')
t=texts(); print(t)
for b in ('USE THIS FOLDER','Use this folder','SELECT','Select'):
    if b in t: tap(b); break
t=texts(); print(t)
for b in ('ALLOW','Allow'):
    if b in t: tap(b); break
wait(has('Alice'),30); time.sleep(4); print(texts()); shot('02-kutuphane-kendi')
ok('kitaplar geldi',any('Alice' in x for x in texts()),texts())
if fails: print(sh('logcat -d -b crash')[-2000:]); sys.exit(1)
tap('Diğer'); shot('03-menu-kendi'); t=texts(); ok('menude Tema kur','Tema kur' in t,t)
tap('Tema kur'); print(texts()); shot('04-tema-kur')
# tarif
tap('Tarif dosyasını kaydet'); time.sleep(2); t=texts(); print('kaydet',t[:6]); shot('05-kaydet')
for b in ('SAVE','Save'):
    if b in t: tap(b); break
time.sleep(2); print(texts())
p=sh('find /sdcard/ -name "ecreader-tema-tarifi*" 2>/dev/null').split('\n')[0].strip(); print('tarif',p)
want=hashlib.md5(open('app/src/main/assets/themes/tema-tarifi.txt','rb').read()).hexdigest()
ok('tarif kaydedildi ve ayni',bool(p) and want in sh(f'md5sum {p}'),sh(f'md5sum {p}'))
# hatali
tap('Dosyadan tema kur'); time.sleep(2); pick('hatali.json'); time.sleep(3); t=texts(); print(t); shot('06-hata')
ok('hata penceresi','Tema kurulamadı' in t and any('glow' in x and 'video' in x for x in t),t)
tap('Kopyala'); time.sleep(1); ok('hata kapandi','Tema kurulamadı' not in texts(),texts())
# resim secilirse
tap('Dosyadan tema kur'); time.sleep(2); pick('alice.epub'); time.sleep(3); t=texts(); ok('kitap secilirse hata','Tema kurulamadı' in t,t); print([x for x in t if 'osya' in x or 'JSON' in x]); tap('Kapat')
# gercek
tap('Dosyadan tema kur'); time.sleep(2); pick('piksel.json'); time.sleep(1); t=texts(); shot('07-kuruldu'); ok('kuruldu','Piksel Deniz' in t,t)
time.sleep(6); back(); time.sleep(1); shot('08-kutuphane-piksel')
r=rate(); print('kare/s kutuphane',r); ok('sahne hareketli',5<r<20,r)
sh(f'dumpsys gfxinfo {P} reset'); time.sleep(8); g=sh(f'dumpsys gfxinfo {P}'); print('\n'.join(l for l in g.split('\n') if 'percentile' in l or 'Janky' in l or 'Total frames' in l))
tap('Diğer'); shot('09-menu-piksel'); t=texts(); ok('vurgu rengi gizli','Vurgu rengi' not in t,t)
tap('Tema'); t=texts(); print(t); shot('10-tema-menusu'); ok('tema menusu',all(x in t for x in ('Sistem','Açık','Gece','Sepya','Piksel Deniz')),t); back()
tap('Diğer'); tap('Klasörler'); shot('11-pencere'); tap('Kapat')
tap('Izgara görünümü'); time.sleep(2); shot('12-izgara')
sh('screenrecord --time-limit 7 --size 540x1170 --bit-rate 1500000 /sdcard/v.mp4'); adb('pull','/sdcard/v.mp4','/tmp/v.mp4')
if api==35:
    b=base64.b64encode(open('/tmp/v.mp4','rb').read()).decode(); n=60000
    for i in range(0,len(b),n): print(f'VIDEO {b[i:i+n]}')
tap('Liste görünümü')
for m,n in (('Sözlüğüm','13-sozluk'),('Eklentiler','14-eklentiler'),('Eşitleme','15-esitleme'),('Lisanslar','16-lisanslar')):
    tap('Diğer'); tap(m); time.sleep(1); shot(n); back()
# okuma
def reader(tag):
    tap("Alice's Adventures in Wonderland") if any("Alice's Adventures in Wonderland"==x for x in texts()) else tap('Alice')
    time.sleep(8)
    if tag=='piksel':
        for _ in range(4): sh('input swipe 900 1200 150 1200 250'); time.sleep(2)
        time.sleep(2); back(); time.sleep(2)
        if 'Kütüphane' not in texts(): back()
        tap("Alice's Adventures in Wonderland"); time.sleep(8)
    time.sleep(3); shot('20-kitap-'+tag); r=rate(4); print('kare/s kitap',tag,r)
    sh('input tap 540 1100'); time.sleep(2); shot('21-kitap-cubuk-'+tag); tap('Görünüm ayarları'); shot('22-kitap-ayar-'+tag); print([x for x in texts() if 'tema' in x or 'Vurgu' in x]); back(); 
    sh('input tap 540 1100'); time.sleep(2); back(); time.sleep(2)
    if 'Kütüphane' not in texts(): back()
    return r
r=reader('piksel'); ok('okurken sahne durur',r<0.5,r)
# arka plan
sh('input keyevent 3'); time.sleep(3); r=rate(5); print('kare/s arka plan',r); ok('arka planda durur',r<0.5,r); start()
# animasyon kapali
sh('settings put global animator_duration_scale 0'); restart(); r=rate(5); print('kare/s animasyon kapali',r); ok('animasyon kapaliyken durur',r<0.5,r); shot('23-animasyonsuz'); time.sleep(2); shot('24-animasyonsuz'); 
sh('settings put global animator_duration_scale 1'); restart(); shot('25-yeniden-acilis'); ok('tema kalici','Kütüphane' in texts())
# yatay
sh('settings put system accelerometer_rotation 0'); sh('settings put system user_rotation 1'); time.sleep(4); shot('26-yatay'); sh('settings put system user_rotation 0'); time.sleep(3)
# kendi gorunum
tap('Diğer'); tap('Tema'); tap('Açık'); time.sleep(2); shot('30-kendi-geri'); print('fark',same('02-kutuphane-kendi','30-kendi-geri'))
r=rate(4); ok('kendi gorunumde kare yok',r<0.5,r)
reader('kendi'); print('sayfa farki',same('20-kitap-piksel','20-kitap-kendi'))
ok('sayfa ayni',same('20-kitap-piksel','20-kitap-kendi').split()[0] in ('0','0e+00'),same('20-kitap-piksel','20-kitap-kendi'))
# diger temalar ve bozuk dosya
sh(f'run-as {P} mkdir -p files/themes')
for i in (1,2,3,4):
    adb('push',f'deneme/tema/ai{i}.json','/data/local/tmp/'); sh(f'chmod 644 /data/local/tmp/ai{i}.json'); print(sh(f'run-as {P} cp /data/local/tmp/ai{i}.json files/themes/ai{i}'))
sh(f'run-as {P} sh -c "echo bozuk > files/themes/bozuk"')
restart(); names=['Sakura Baharı','Yeşil Terminal','Neon Yağmur','Karlı Kulübe']
for i,n in enumerate(names):
    tap('Diğer'); tap('Tema'); 
    if i==0: ok('bozuk listede yok','Okunamayan' not in ' '.join(texts()),texts())
    tap(n); time.sleep(3); shot(f'4{i}-liste'); 
    if i in (0,2): tap('Diğer'); shot(f'4{i}-menu'); back()
    print('kare/s',n,rate(4))
tap('Diğer'); tap('Tema kur'); time.sleep(1); shot('50-tema-listesi'); t=texts(); print(t); ok('bozuk gorunur','Okunamayan tema dosyası' in t,t)
if tap('Okunamayan tema dosyası temasını kaldır') or True:
    shot('51-kaldir'); tap('Kaldır'); time.sleep(2); ok('bozuk kaldirildi','Okunamayan tema dosyası' not in texts() and 'bozuk' not in sh(f'run-as {P} ls files/themes'),texts())
# secili temayi kaldir -> kendi gorunum
tap('Karlı Kulübe temasını kaldır'); tap('Kaldır'); time.sleep(2); shot('52-secili-kaldirildi'); ok('secili kaldirildi','Karlı Kulübe' not in texts(),texts()); back(); shot('53-kutuphane')
print('gecici',sh(f'run-as {P} ls cache'))
c=sh('logcat -d -b crash'); ok('cokme yok','FATAL' not in c,c[-3000:])
print('\nSONUC API',api,'KALAN:',fails); sys.exit(bool(fails))
