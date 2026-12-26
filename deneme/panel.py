# Panel, dokunma alanlari, ekran acik kalsin.
from ortak import *
setup('/tmp/yeni.apk'); W,H=size()
def acik(): return 'mInputShown=true' in sh('dumpsys input_method')
def klavye():
    time.sleep(1)
    if acik(): sh('input keyevent 4'); time.sleep(1.5)
def ayarlar(): tap('Görünüm ayarları'); klavye()
print('\n# kutuphane menusu'); stop(); prefs(auto_open_last=False); start(5); tap('Diğer'); tap('Okuma ekranı'); time.sleep(1); print(texts()); show('panel-kutuphane-1')
def scroll(): sh(f'input swipe {W//2} {int(H*.8)} {W//2} {int(H*.3)} 500'); time.sleep(1.5)
scroll(); show('panel-kutuphane-2'); scroll(); scroll(); show('panel-kutuphane-3'); t=texts(); print(t); ok('PDF ayari kutuphanede var',any('başka uygulamada aç' in x for x in t),t)
print('\n# okuyucudan panel'); book('alice.epub',epub_page_turn='HORIZONTAL',reading_footer=True); xy(W/2,H/2); ayarlar(); show('okuma-ayarlari'); print(texts()); tap('Okuma ekranı'); show('panel-okuyucu'); t=texts(); print(t)
tap('Geri'); ok('geri oku okuma ayarlarina doner',has('Renk düzeni'),texts()); klavye(); time.sleep(2); tap('Okuma ekranı'); time.sleep(1)
if not has("Ekran yönü: önceki"): print("   ikinci dokunus, klavye",acik()); show("ikinci"); klavye(); tap("Okuma ekranı"); time.sleep(1)
for _ in range(4): scroll()
show('dokunma-varsayilan'); t=texts(); ok('EPUB panelinde PDF ayari yok',not any('başka uygulamada aç' in x for x in t),t)
z=[box(n) for n in nodes('Önceki sayfa',True)]; print(z); ok('uc alan onceki sayfa',len(z)==3,z)
def pick(i,what):
    b=[box(n) for l in ('Önceki sayfa','Menü','Sonraki sayfa','Boş') for n in nodes(l,True)]; b=sorted(set(b),key=lambda q:((q[1]+q[3])//2//40,q[0])); x1,y1,x2,y2=b[i]; xy((x1+x2)//2,(y1+y2)//2); 
    if i==0: show('dokunma-secim')
    tap(what,True,last=True)
pick(0,'Sonraki sayfa'); pick(6,'Boş'); show('dokunma-degisti'); ok('varsayilana don cikti',has('Varsayılana dön'),texts())
for _ in range(3):
    if not has('Drag handle'): break
    sh('input keyevent 4'); time.sleep(1.5)
if has('Görünüm ayarları'): xy(W/2,H/2)
time.sleep(1); p=page(); print('sayfa',p); xy(W*.1,H*.1); q=page(); ok('sol ust: sonraki sayfa',q[0]==p[0]+1,(p,q)); xy(W*.1,H*.5); r=page(); ok('sol orta: onceki sayfa',r[0]==p[0],(q,r)); xy(W*.1,H*.92); ok('sol alt: bos',page()==r and not has('Görünüm ayarları'),texts()); xy(W/2,H*.9); ok('orta alt: menu',has('Görünüm ayarları'),texts())
print('\n# kalici, PDF, son menu alani')
Z='NEXT,NEXT,NEXT,PREVIOUS,MENU,NONE,PREVIOUS,PREVIOUS,NONE'
book('alice.epub',epub_page_turn='HORIZONTAL',reading_footer=True,tap_zones=Z); a=page(); xy(W/2,H*.12); b=page(); ok('orta ust sonraki',b[0]>a[0],(a,b)); xy(W*.95,H*.5); ok('sag orta bos',page()==b and not has('Görünüm ayarları'))
book('alice.pdf',pdf_page_turn='HORIZONTAL',reading_footer=True,tap_zones=Z); xy(W/2,H/2); a=page(); xy(W/2,H*.12); b=page(); ok('PDF orta ust sonraki',b[0]==a[0]+1,(a,b)); xy(W*.95,H*.5); ok('PDF sag orta bos',page()==b and not has('Görünüm ayarları')); xy(W/2,H*.9); ok('PDF orta alt onceki',page()==a,(a,page()))
book('alice.epub',epub_page_turn='CONTINUOUS',tap_zones=Z); xy(W*.95,H*.5); ok('devamli: her dokunus menu',API==26 or has('Görünüm ayarları'),texts()); book('alice.epub',epub_page_turn='HORIZONTAL',tap_zones=Z); xy(W/2,H/2); ayarlar(); tap('Okuma ekranı')
for _ in range(4): scroll()
tap('Menü',True); t=texts(); show('son-menu-alani'); ok('son menu alani degistirilemez','Menü' in t and 'Sonraki sayfa' not in t and 'Boş' not in t,t); sh('input keyevent 4')
print('\n# ekran acik kalsin'); sh('svc power stayon false; settings put system screen_off_timeout 10000; dumpsys battery unplug')
def awake(): return 'mWakefulness=Awake' in sh('dumpsys power')
book('alice.epub',keep_screen_on=True); time.sleep(22); ok('acikken ekran sonmedi',awake()); 
book('alice.epub'); time.sleep(22); ok('kapaliyken sondu',not awake()); sh('input keyevent 224; wm dismiss-keyguard'); time.sleep(2)
book('alice.pdf',keep_screen_on=True); time.sleep(22); ok('PDF acikken sonmedi',awake()); sh('input keyevent 4'); time.sleep(24); ok('kitap kapaninca sondu',not awake()); sh('input keyevent 224; wm dismiss-keyguard; svc power stayon true; dumpsys battery reset')
done()
