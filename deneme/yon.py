# Ekran yonu: telefon boyu, katlanir ic ekran; cevirme alicisi (ivmeolcer) ile.
from ortak import *
setup('/tmp/yeni.apk'); sh('settings put system accelerometer_rotation 1')
def tilt(yatay): adb('emu','sensor','set','acceleration','9.81:0:0' if yatay else '0:9.81:0'); time.sleep(4)
def wide(): w,h=size(); return w>h
def cfg(): return re.search(r'sw\d+dp',sh('dumpsys activity configuration | head -40') or '') or re.search(r'sw\d+dp',sh('am get-config'))
def tablo(ad):
    print('\n#',ad,cfg()[0] if cfg() else ''); r={}
    for o in ('SYSTEM','PORTRAIT','LANDSCAPE','CURRENT'):
        tilt(False); book('alice.epub',screen_orientation=o,reading_header=True,reading_footer=True); a=wide(); tilt(True); b=wide(); tilt(False); c=wide(); r[o]=(a,b,c); print('  ',o,'dik/yan/dik tutunca genis mi:',r[o],flush=True)
    return r
print(sh('wm get-ignore-orientation-request')); r=tablo('kurulu ekran'); B=cfg() and int(re.search(r'\d+',cfg()[0])[0])>=600
if not B:
    ok('sistemi izle doner',r['SYSTEM']==(False,True,False),r); ok('dikey kalir',r['PORTRAIT']==(False,)*3,r); ok('yatay kalir',r['LANDSCAPE']==(True,)*3,r); ok('simdiki yonde kalir',r['CURRENT']==(False,)*3,r)
else:
    ok('sistemi izle doner',len(set(r['SYSTEM']))==2,r); ok('buyuk ekranda simdiki yonde kalir',len(set(r['CURRENT']))==1,r)
    print('BUYUK EKRAN: dikey',r['PORTRAIT'],'yatay',r['LANDSCAPE'])
    book('alice.epub',epub_page_turn='HORIZONTAL',reading_status_bar=True,reading_navigation_bar=True,reading_header=True,reading_footer=True); show('fold-epub',w=700)
    p=page(); W,H=size(); xy(W/2,H/2); show('fold-menu',w=700); tap('Görünüm ayarları'); tap('Okuma ekranı'); show('fold-panel',w=700)
    book('alice.pdf',pdf_page_turn='HORIZONTAL',reading_header=True,reading_footer=True); xy(W/2,H/2); show('fold-pdf',w=700)
    print('\n# katla: dis ekran boyu, ac: ic ekran'); q=page(); sh('wm size 904x2316; wm density 420'); time.sleep(5); show('fold-kapali-pdf'); k=page(); sh('wm size reset; wm density reset'); time.sleep(5); ok('katlayip acinca ayni sayfa',page()==q and k[0]==q[0],(q,k,page()))
    book('alice.epub',epub_page_turn='CONTINUOUS',reading_status_bar=True,reading_header=True,reading_footer=True); [sh(f'input swipe {W//2} {int(H*.8)} {W//2} {int(H*.2)} 300') for _ in range(4)]; time.sleep(2); q=page(); show('fold-devamli',w=700); sh('wm size 904x2316; wm density 420'); time.sleep(5); show('fold-kapali-devamli'); k=page(); ok('devamli: katlayinca yer korunur',abs(k[0]-q[0])<=1,(q,k)); sh('wm size reset; wm density reset')
done()
