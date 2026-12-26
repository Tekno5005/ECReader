# Android 8: alt panelden donunce "Okuma ekranı" satiri yeniden acilabiliyor mu; klavye ne zaman cikiyor?
from ortak import *
setup('/tmp/yeni.apk'); W,H=size()
def acik(): return 'mInputShown=true' in sh('dumpsys input_method')
book('alice.epub',epub_page_turn='HORIZONTAL'); xy(W/2,H/2); tap('Görünüm ayarları'); r=[]
def bekle():
    e=[]
    for _ in range(8): e.append(acik()); time.sleep(.5)
    return e
print('acilis klavye',bekle())
for n in range(4):
    if acik(): sh('input keyevent 4'); print('  klavye kapatildi',bekle())
    f=nodes('Okuma ekranı',True); print('  satir',[box(x) for x in f],'klavye',acik()); show(f'once-{n}'); tap('Okuma ekranı',True); time.sleep(1.5); a=has('Ekran yönü: önceki'); r.append(a); show(f'sonra-{n}'); print(n,'panel acildi',a,'klavye',acik())
    if not a: print(texts()); sh('input keyevent 4'); time.sleep(1.5); xy(W/2,H/2); tap('Görünüm ayarları'); continue
    tap('Geri'); print('  donus klavye',bekle())
ok('her seferinde acildi',all(r),r); done()
