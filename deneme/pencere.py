# Alt panel kapaninca ilk dokunus: 0.1.3 (eski13) ve yeni; geri tusu ile / disina dokunarak.
from yardim import *
shutil.copy('/tmp/yeni.apk','/tmp/y.apk'); shutil.copy('/tmp/eski13.apk','/tmp/yeni.apk'); api=setup(['/tmp/k/alice.epub'])
def pen(): return len(sh(f'dumpsys window windows | grep -E "Window #.*{P}"').splitlines())
for apk in ('0.1.3','yeni'):
    if apk=='yeni': print(adb('install','-r','-d','/tmp/y.apk').strip()[-40:])
    for kapat in ('geri','disari'):
        open_book('alice.epub','LIGHT','HORIZONTAL',[],loc(A%2,.3))
        for k in range(3):
            xy(540,1100)
            if not menude(): time.sleep(2)
            if not menude(): xy(540,1100)
            tap('Görünüm ayarları'); a=pen(); sh('input keyevent 4') if kapat=='geri' else xy(540,420,0); time.sleep(3); b=pen(); xy(540,1100); m1=menude(); c=pen(); print(apk,kapat,k,'pencere acik/kapali/dokununca',a,b,c,'menu',m1); cek(f'{apk}-{kapat}-{k}') if k==0 else None
            if menude(): xy(540,1100)
end()
