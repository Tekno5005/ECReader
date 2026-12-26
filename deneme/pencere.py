# Alt panel kapaninca ilk dokunus neden kayboluyor: pencere listesi, animasyon acik/kapali.
from yardim import *
api=setup(['/tmp/k/alice.pdf']); X,Y=O.W*.45,O.H*.4
def pen(): return [x.strip()[:90] for x in sh(f'dumpsys window windows | grep -E "Window #.*{P}|mCurrentFocus"').splitlines()]
def bas(): sh(f'input swipe {int(X)} {int(Y)} {int(X)} {int(Y)} 900'); time.sleep(3)
for o in (0,1,0,1):
    sh(f'settings put global animator_duration_scale {o}'); open_book('alice.pdf','LIGHT','VERTICAL',[],'pdf:3:0.0'); xy(O.W/2,O.H/2)
    if menude(): xy(O.W/2,O.H/2)
    for k in range(3):
        bas(); print(o,k,'panel',paneli(texts()),pen()); sh('input keyevent 4'); time.sleep(3); print('   geri sonrasi',pen()); sh('logcat -c')
        bas(); s=paneli(texts()); print('   ilk basma','TUTTU' if s else 'KAYIP',re.findall(r'SECIM *: (.*)',sh('logcat -d -s SECIM'))[:3],pen())
        if s: sh('input keyevent 4'); time.sleep(3); xy(X,O.H*.8); xy(X,O.H*.8) if menude() else None
end()
