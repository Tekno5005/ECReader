from yardim import *
api=setup(['/tmp/k/alice.epub']); at=loc(A%2,0.3)
def ayar(**ek):
    O.EK=ek; open_book('alice.epub','LIGHT','HORIZONTAL',[],at); xy(O.W/2,O.H/2); tap('Görünüm ayarları'); time.sleep(1)
    if api<30 and 'mInputShown=true' in sh('dumpsys input_method'): geri()
    git()
def yukari(): sh(f'input swipe {O.W//2} {int(O.H*.85)} {O.W//2} {int(O.H*.45)} 500'); time.sleep(1.2)
def git():
    for _ in range(4):
        if nodes('Metin seçme',True): break
        yukari()
    tap('Metin seçme',True); time.sleep(1); yukari()
def sira(): return [t for _,t in sorted((box(n)[1],t) for n in dump().iter() for t in lab(n) if t in MENU)]
ayar(); cek('panel'); s=sira(); ok('varsayilan',bool(nodes('Menüyü aç')) and s[-5:]==MENU,s); ok('varsayilana don yok',not nodes('Varsayılana dön'))
tap('Dinle: yukarı'); tap('Dinle: yukarı'); s=sira(); ok('siralama',s==['Çevir','Sözlüğe ekle','Dinle','Vurgula','Not al'],s)
tap('Sözlüğe ekle',True); cek('panel-gizli'); ok('varsayilana don var',bool(nodes('Varsayılana dön')))
for a in ('Çevir','Dinle','Vurgula'): tap(a,True)
tap('Not al',True); cek('panel-tek')
geri(); time.sleep(3); sh(f'input tap 5 {int(O.H*.5)}'); time.sleep(2); p=current(); press(orta(p)); c=cubuk(); ok('yalniz not al',c==['Not al'],c); geri()
xy(O.W/2,O.H/2) if not menude() else None; tap('Görünüm ayarları'); git(); tap('Varsayılana dön'); s=sira(); ok('varsayilana dondu',s[-5:]==MENU,s)
tap('Metin seçilince: sonraki'); time.sleep(.5); s=texts(); ok('cevir secildi','Menüyü aç' not in s,s); tap('Metin seçilince: sonraki'); tap('Metin seçilince: sonraki'); cek('panel-hizli'); t=texts(); ok('hizli vurgu renkleri',all(r in t for r in RENK),t); tap('Mor',True)
geri(); time.sleep(3); sh(f'input tap 5 {int(O.H*.5)}'); time.sleep(2); p=current(); w=orta(p); press(w); n=canli(); ok('panelden hizli vurgu',n==[(5,w[0])],n)
stop(); start(6); p=current(); w=min([x for x in visible(p,'[a-z]{5,}') if x[2]>O.H*.6],key=lambda x:x[2]); press(w); n=canli(); ok('ayar kalici',(5,w[0]) in n,n)
for t in ('piksel','ai1'): ayar(installed_theme=tema(t),text_action='HIGHLIGHT'); cek('panel-'+t)
end()
