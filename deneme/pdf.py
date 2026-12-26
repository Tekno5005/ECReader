from yardim import *
turn=sys.argv[1]; api=setup(['/tmp/k/alice.pdf'])
def ac(th='LIGHT',**ek): O.EK=ek; open_book('alice.pdf',th,turn,[],'pdf:3:0.0'); xy(O.W/2,O.H/2); time.sleep(.5)
def TEKRAR():
    for k in range(4): bas(X,Y); print('   ',texts()[:4]); geri(); surukle(X,Y,X+260,Y); c=cubuk(); ok(f'panelden sonra secim {k}',c==MENU,c); geri() if c else None
def menuyu_kapat():
    if menude(): xy(O.W/2,O.H/2)
ac(); menuyu_kapat(); cek('pdf-bos')
X,Y=O.W*.45,O.H*.4
def bas(x,y): sh(f'input swipe {int(x)} {int(y)} {int(x)} {int(y)} 900'); time.sleep(2.5)
for dy in (0,20,40,60):
    bas(X,Y+dy)
    if nodes('FreeDict'): Y+=dy; break
t=texts(); cek('pdf-tek'); ok('tek kelimeye basinca ceviri (bugunku gibi)',paneli(t) and not nodes('Vurgula'),t); geri(); time.sleep(3)
time.sleep(3); surukle(X,Y,X+260,Y); c=cubuk(); cek('pdf-secim'); ok('surukleyince menu',c==MENU,c); b=[box(n) for n in nodes('Çevir',True)]; print('cubuk',b,'parmak',Y); ok('cubuk secimin ustunde',b and b[0][3]<=Y and Y-b[0][3]<200,b)
xy(O.W*.5,O.H*.8); ok('bos yere dokununca secim kapandi',not cubuk() and not menude(),texts())
surukle(X,Y,X+260,Y); tap('Vurgula',True); cek('pdf-renk'); ok('renkler',cubuk()==RENK,cubuk()); tap('Yeşil',True); time.sleep(1.5); n=notlar(); print(n); cek('pdf-yesil'); ok('pdf vurgu yazildi',len(n)==1 and n[0][0]==3 and ' ' in n[0][1].strip() and len(n[0][1])<60 and n[0][4].startswith('pdf:3:'),n)
xy(X+40,Y); c=cubuk(); cek('pdf-vurgu-cubugu'); ok('pdf vurguya dokununca',c==RENK+['Sil'],c); tap('Pembe',True); ok('pdf renk degisti',canli()[0][0]==4)
surukle(X,Y,X+260,Y); tap('Vurgula',True); tap('Mor',True); n=notlar(); ok('ayni secim tek vurgu',len(n)==1 and n[0][0]==5,n)
surukle(X,Y+150,X-150,Y+330); tap('Vurgula',True); tap('Sarı',True); time.sleep(1); n=canli(); cek('pdf-satirlar'); ok('birkac satir',len(n)==2 and 30<len(n[1][1])<600,n)
surukle(X,Y+330,X-200,Y+150,birak=True); s=cubuk(); ok('yukari dogru secim',s==MENU,s); tap('Not al',True); t=texts(); ok('nota alinti geldi',any('“' in x for x in t),t); sh('input text not1'); tap('Kaydet',True); time.sleep(1); n=canli(); ok('pdf not',any(k==1 for k,_ in n),n); cek('pdf-not')
if turn=='VERTICAL': sh(f'input swipe {O.W//2} {int(O.H*.7)} {O.W//2} {int(O.H*.5)} 600'); time.sleep(1.5); cek('pdf-kaydi'); xy(X+40,Y-O.H*.2+0); print('kaymis dokunus',cubuk()); geri() if cubuk() else None
else:
    a=db('select locator from reading_positions'); xy(O.W*.95,O.H*.9); time.sleep(1.5); b_=db('select locator from reading_positions'); ok('sayfa cevirme calisiyor',a!=b_,(a,b_)); xy(O.W*.05,O.H*.9); time.sleep(1.5)
print('# yakinlastirma'); stop(); edit(lambda c:c.execute('delete from annotations')); ac(); menuyu_kapat(); sh(f'input motionevent DOWN {O.W//2} {int(O.H*.4)}; input motionevent UP {O.W//2} {int(O.H*.4)}; input motionevent DOWN {O.W//2} {int(O.H*.4)}; input motionevent UP {O.W//2} {int(O.H*.4)}'); time.sleep(2.5); cek('pdf-yakin'); surukle(O.W*.4,O.H*.5,O.W*.7,O.H*.5); c=cubuk(); cek('pdf-yakin-secim'); ok('yakinken secim',c==MENU,c); geri(); ok('geri secimi kapatti, kitap acik',not cubuk() and not nodes('Kitap ara'),texts()); 
print('# hizli vurgu, gece'); edit(lambda c:c.execute('delete from annotations')); ac('NIGHT',text_action='HIGHLIGHT',quick_highlight='GREEN'); menuyu_kapat(); bas(X,Y); n=canli(); ok('pdf hizli tek kelime',len(n)==1 and n[0][0]==3 and not cubuk(),n); surukle(X,Y+150,X+250,Y+150); time.sleep(1); n=canli(); ok('pdf hizli surukleme',len(n)==2,n); cek('pdf-gece')
print('# dinle'); ac(); menuyu_kapat(); surukle(X,Y+150,X+200,Y+150); tap('Dinle',True); time.sleep(3); cek('pdf-dinle'); print(texts())
i=tema('ai1'); ac(installed_theme=i); menuyu_kapat(); surukle(X,Y,X+260,Y); cek('pdf-tema')
O.EK={}; tap('Vurgula',True); tap('Mor',True); xy(O.W/2,O.H*.9 if turn=='VERTICAL' else O.H/2); 
if not menude(): xy(O.W/2,O.H*.5)
tap('Görünüm ayarları'); sh(f'input swipe {O.W//2} {int(O.H*.85)} {O.W//2} {int(O.H*.45)} 500'); time.sleep(1); tap('Metin seçme',True); cek('pdf-panel')
end()
