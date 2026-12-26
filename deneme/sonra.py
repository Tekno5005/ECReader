# Sozluk paneli geri tusuyla kapaninca ilk uzun basma: 0.1.3 ile karsilastirma.
from yardim import *
turn=sys.argv[1]; shutil.copy('/tmp/yeni.apk','/tmp/y.apk'); shutil.copy('/tmp/eski13.apk','/tmp/yeni.apk'); api=setup(['/tmp/k/alice.pdf'])
def bas(x,y): sh(f'input swipe {int(x)} {int(y)} {int(x)} {int(y)} 900'); time.sleep(2.5)
X,Y=O.W*.45,O.H*.4
for apk in ('0.1.3','yeni'):
    if apk=='yeni': print(adb('install','-r','-d','/tmp/y.apk').strip()[-40:])
    open_book('alice.pdf','LIGHT',turn,[],'pdf:3:0.0'); xy(O.W/2,O.H/2)
    if menude(): xy(O.W/2,O.H/2)
    for dy in (0,20,40,60):
        bas(X,Y+dy)
        if nodes('FreeDict'): Y+=dy; break
    for t in (.3,1.2,1.2,3,3,6):
        sh('logcat -c'); sh('input keyevent 4'); time.sleep(t); g=[n.get('package') for n in dump().iter() if n.get('package')][:1] if t>5 else ''
        bas(X,Y); s=paneli(texts()); print(apk,'bekleme',t,'panel' if s else 'YOK',re.findall(r'SECIM *: (.*)',sh('logcat -d -s SECIM')))
        if not s: bas(X,Y); print('   ikinci basista',paneli(texts()))
end()
