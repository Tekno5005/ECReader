from ortak import *
import ortak as O, shutil, hashlib, uuid
MENU=['Çevir','Sözlüğe ekle','Vurgula','Not al','Dinle']; RENK=['Sarı','Yeşil','Pembe','Mor']
shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); shutil.copy('samples/alice-ch1-2.pdf','/tmp/k/alice.pdf')
def xy(x,y,s=2): sh(f'input tap {int(x)} {int(y)}'); time.sleep(s)
def cubuk():
    """Cubuktaki dugmeler soldan saga."""
    r=[]
    for n in dump().iter():
        for t in lab(n):
            if t in MENU+RENK+['Sil']: r.append((box(n)[0],t))
    return [t for _,t in sorted(r)]
def paneli(t): return any('FreeDict' in x for x in t)
def notlar(): return db('select kind,quote,deleted,note,locator,uid,updatedAt from annotations order by id')
def canli(): return [(k,q) for k,q,d,*_ in notlar() if not d]
def geri(): sh('input keyevent 4'); time.sleep(1.2)
def surukle(x1,y1,x2,y2,bekle=.9,birak=True):
    """Uzun bas, kaldirmadan surukle."""
    if api<30: sh(f'input draganddrop {int(x1)} {int(y1)} {int(x2)} {int(y2)} 700' if bekle>.5 else f'input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} 700')
    else: sh(f'input motionevent DOWN {int(x1)} {int(y1)}; sleep {bekle}; '+' '.join(f'input motionevent MOVE {int(x1+(x2-x1)*i/6)} {int(y1+(y2-y1)*i/6)};' for i in range(1,7))+(f' input motionevent UP {int(x2)} {int(y2)}' if birak else '')); time.sleep(1.8)
    print('   log',re.findall(r'SECIM *: (.*)',sh('logcat -d -s SECIM'))[-14:]); sh('logcat -c')
def kapat():
    """Alt paneli kapatir; tam acik panel ilk geri tusunda yalnizca yariya iner."""
    for _ in range(4):
        if len(sh(f'dumpsys window windows | grep -E "Window #.*{P}"').splitlines())<2: break
        geri(); time.sleep(1.5)
def cek(ad):
    for _ in range(3):
        try: return shot(ad,430)
        except FileNotFoundError: time.sleep(1)
def tema(t):
    f=f'deneme/tema/{t}.json'; d=bytearray(hashlib.md5(json.load(open(f))['name'].encode()).digest()); d[6]=d[6]&0x0f|0x30; d[8]=d[8]&0x3f|0x80; i=str(uuid.UUID(bytes=bytes(d)))
    stop(); adb('push',f,'/data/local/tmp/t'); sh('chmod 644 /data/local/tmp/t'); sh(f"run-as {P} sh -c 'mkdir -p files/themes; cp /data/local/tmp/t files/themes/{i}'"); return i
def menude(): return bool(nodes('Görünüm ayarları'))
def orta(p,rx="[a-z]{5,}",y=.45): return min(visible(p,rx),key=lambda x:abs(x[2]-O.H*y)+abs(x[1]+x[3]/2-O.W/2))
def m(w): return w[1]+w[3]/2,w[2]+w[4]/2
sh('svc power stayon true'); api=int(sh('getprop ro.build.version.sdk'))
