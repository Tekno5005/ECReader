# Uzun basip surukleyince menu cikiyor mu: 0.1.3 ile karsilastirma, sabit noktalar.
from yardim import *
O.H=2340; shutil.copy('/tmp/yeni.apk','/tmp/y.apk'); shutil.copy('/tmp/eski13.apk','/tmp/yeni.apk'); api=setup(['/tmp/k/alice.epub'])
for apk in ('0.1.3','yeni'):
    if apk=='yeni': print(adb('install','-r','-d','/tmp/y.apk').strip()[-40:])
    for turn in ('HORIZONTAL','CONTINUOUS'):
        for prog in ((0.0,0.3,0.6) if turn=='HORIZONTAL' else (.3,)):
            open_book('alice.epub','LIGHT',turn,[],loc(A%2,prog))
            for x1,y1,x2,y2 in ((110,1140,800,1140),(540,1140,800,1140),(800,1140,300,1140),(540,1000,560,1300)):
                sh('logcat -c'); surukle(x1,y1,x2,y2); time.sleep(1); c=cubuk(); print(apk,turn,prog,(x1,y1,x2,y2),'MENU' if c else 'YOK'); cek(f'{apk}-{turn}-{prog}-{x1}-{y2}') if prog==.3 else None
                xy(540,2200); 
                if menude(): xy(540,1200)
end()
