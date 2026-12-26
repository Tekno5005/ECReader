# Eski ve yeni surum ayni mi: devamli gorunumde dokunma, klavye, katlayinca yer.
from ortak import *
r={}
def acik(): return 'mInputShown=true' in sh('dumpsys input_method')
for ad in ('eski','yeni'):
    print('\n#',ad); setup(f'/tmp/{ad}.apk') if ad=='eski' else print(adb('install','-r','-g','/tmp/yeni.apk').strip()[-20:]); W,H=size(); s=[]
    book('alice.epub',epub_page_turn='CONTINUOUS')
    for n in range(3):
        xy(W/2,H/2,3); s.append(('dokunma',n,has('Yer imleri ve notlar')))
        if s[-1][2]: xy(W/2,H/2,3)
    [sh(f'input swipe {W//2} {int(H*.7)} {W//2} {int(H*.3)} 300') for _ in range(3)]; time.sleep(2)
    for n in range(3):
        xy(W/2,H/2,3); s.append(('kaydirinca dokunma',n,has('Yer imleri ve notlar')))
        if s[-1][2]: xy(W/2,H/2,3)
    book('alice.epub',epub_page_turn='HORIZONTAL'); xy(W/2,H/2); tap('Görünüm ayarları'); time.sleep(1); s.append(('klavye',acik()))
    if W>1500:
        book('alice.epub',epub_page_turn='CONTINUOUS'); [sh(f'input swipe {W//2} {int(H*.8)} {W//2} {int(H*.2)} 300') for _ in range(4)]; time.sleep(3); a=pos(); show(ad+'-acik',w=700); sh('wm size 904x2316; wm density 420'); time.sleep(6); b=pos(); show(ad+'-kapali'); sh('wm size reset; wm density reset'); time.sleep(3); s.append(('katla',round(a[0][1],3),round(b[0][1],3))); print(a,b)
    r[ad]=s; print(ad,s,flush=True)
ok('eski ile yeni ayni',r['eski']==r['yeni'],r); done()
