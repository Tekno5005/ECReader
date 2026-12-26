from yardim import *
docx('/tmp/k/word.docx',['Bu bir deneme belgesidir ve icinde uzunca kelimeler vardir, okurken secilir. '*3]*30); open('/tmp/k/metin.txt','w').write('\n\n'.join(f'{i}. paragraf: karanlik ormanda yuruyen adam sessizce bekliyordu ve kimse konusmuyordu.' for i in range(200)))
api=setup(['/tmp/k/alice.epub','/tmp/k/word.docx','/tmp/k/metin.txt'])
def ac(f,turn,th='LIGHT',at=None,**ek): O.EK=ek; open_book(f,th,turn,[],at); return current()
def temizle(): edit(lambda c:c.execute('delete from annotations'))
for f,at in (('alice.epub',loc(A%2,0.3)),('metin.txt',None),('word.docx',None)):
    for turn in ('HORIZONTAL','CONTINUOUS'):
        ad=f+' '+turn; print('\n#',ad); stop(); temizle(); p=ac(f,turn,at=at,text_action='HIGHLIGHT',quick_highlight='PINK')
        if not p: ok(ad+' acildi',False,texts()); continue
        w=orta(p,'(?<![A-Za-z])[a-z]{5,}(?![a-z’])',.4); press(w); c=cubuk(); n=canli(); ok(ad+' tek kelime hemen',n==[(4,w[0])] and not c,(w[0],n,c))
        v=visible(p,'(?<![A-Za-z])[a-z]{4,}(?![a-z’])'); a=min([x for x in v if x[2]>w[2]+150],key=lambda x:x[2]*10+x[1]); s=[x for x in v if abs(x[2]-a[2])<5 and x[1]>a[1]]; b=s[-1] if s else a; surukle(*m(a),*m(b)); time.sleep(1); n=canli(); cek(ad.replace(' ','-')); ok(ad+' surukleyerek',len(n)==2 and any(q.startswith(a[0]) and len(q)>len(a[0])+2 for _,q in n),(a[0],b[0],n)); ok(ad+' secim kalmadi',not selected(p) and not cubuk())
        k=min([x for x in v if x[2]>b[2]+200],key=lambda x:x[2]*10+x[1],default=None)
        if k: surukle(k[1]+k[3]/2,k[2]+k[4]/2,O.W*.7,k[2]+k[4]*3.6); time.sleep(1); n=canli(); ok(ad+' birkac satir',len(n)==3,n); cek(ad.replace(' ','-')+'-satirlar')
        print('  ',canli())
print('\n# diger isler'); at=loc(A%2,0.3)
for turn in ('HORIZONTAL','CONTINUOUS'):
    temizle(); p=ac('alice.epub',turn,at=at,text_action='TRANSLATE'); w=orta(p); press(w); t=texts(); ok(turn+' hemen cevir',any('FreeDict' in x for x in t) and w[0] in t,t); cek(turn+'-cevir')
    p=ac('alice.epub',turn,at=at,text_action='ADD_WORD'); w=orta(p); press(w); time.sleep(1); ok(turn+' hemen sozluk',(w[0],) in db('select word from vocabulary'),db('select word from vocabulary'))
    p=ac('alice.epub',turn,at=at,text_action='NOTE'); w=orta(p); press(w); t=texts(); ok(turn+' hemen not',any('Kaydet'==x for x in t) and any(w[0] in x for x in t),t)
    p=ac('alice.epub',turn,at=at,text_action='LISTEN'); w=orta(p); press(w); time.sleep(4); xy(O.W-15,O.H*.3) if turn!='HORIZONTAL' else xy(O.W/2,O.H*.1); t=texts(); print(turn,'dinle',t); cek(turn+'-dinle')
print('\n# siralama ve gizleme'); p=ac('alice.epub','HORIZONTAL',at=at,text_menu='LISTEN,-TRANSLATE,NOTE,HIGHLIGHT,ADD_WORD'); press(orta(p)); c=cubuk(); cek('sirali'); ok('sira ve gizleme',c==['Dinle','Not al','Vurgula','Sözlüğe ekle'],c)
p=ac('alice.epub','HORIZONTAL',at=at,text_menu='NOTE,BASKA,-DINLE'); press(orta(p)); c=cubuk(); ok('bilinmeyen is atlandi, eksikler sona eklendi',c==['Not al','Çevir','Sözlüğe ekle','Vurgula','Dinle'],c)
print('\n# kurulu temalar')
for t in ('piksel','ai1'):
    i=tema(t)
    for turn,th in (('HORIZONTAL','LIGHT'),('CONTINUOUS','NIGHT'),('HORIZONTAL','SEPIA')):
        stop(); temizle(); p=ac('alice.epub',turn,th,at,installed_theme=i); w=orta(p); press(w); cek(f'{t}-{turn}-{th}-menu'); tap('Vurgula',True); cek(f'{t}-{turn}-{th}-renk'); tap('Yeşil',True); xy(*m(w)); cek(f'{t}-{turn}-{th}-vurgu'); ok(f'{t} {turn} {th}',cubuk()==RENK+['Sil'],cubuk())
end()
