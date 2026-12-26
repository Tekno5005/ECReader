# seride surukleyerek siralama
from ortak import *
K=ilk('yeni'); AD={v:k for k,v in K.items()}
YOG=int(re.findall(r'(\d+)',sh('wm density'))[-1])/160
def acik(ad='Sherlock Holmes'): find(ad); tap(ad,exact=True)
def yer(ad):
    f=nodes(ad,True); b=box(f[-1]); u=max(x for n in nodes('Başlanmadı')+nodes('Sayfa ') for x in [box(n)[2]]); return u+int(24*YOG), b[1]+int(18*YOG)
def surukle(ad,hedef,ek=0,ms=1500):
    x,y=yer(ad); _,z=yer(hedef); sh(f'input swipe {x} {y} {x} {z+int(ek*YOG)} {ms}'); time.sleep(2)
def vt(ad='Sherlock Holmes'): return [r[0] for r in db(f"select b.title from books b join series_books s on s.bookKey=b.fingerprint left join book_marks m on m.bookKey=b.fingerprint where s.series='{ad}' order by m.customSeriesIndex")]
def no(ad='Sherlock Holmes'): return sorted(r[0] for r in db(f"select m.customSeriesIndex from book_marks m join series_books s on s.bookKey=m.bookKey where s.series='{ad}'"))
A5=dict(zip(H5,HSIRA)); paketle(anahtarlar=[K[f] for f in H5]); sh('logcat -c'); start(6); gorunum('Liste görünümü')
if KISIM=='a':
    acik(); t=texts(); ok('bastaki sira',sira(HSIRA,t)==HSIRA,t); shot('80-pencere'); once=dict(db('select bookKey,updatedAt from series_books'))
    surukle('Holmes Anıları','Kızıl Dosya',-20); y=[HSIRA[4]]+HSIRA[:4]; t=texts(); ok('son kitap basa',sira(HSIRA,t)==y,t); ok('vt: son basa',vt()==y and no()==[1,2,3,4,5],(vt(),no())); ok('butun kayitlar tazelendi',all(a>once[k] for k,a in db('select bookKey,updatedAt from series_books')))
    surukle('Holmes Anıları','Dörtlerin İmzası',10); y=['Kızıl Dosya','Dörtlerin İmzası','Holmes Anıları','Baskerville Tazısı','Korku Vadisi']; t=texts(); ok('bastaki ucuncu siraya',sira(HSIRA,t)==y and vt()==y,(t,vt())); shot('81-siralandi')
    surukle('Kızıl Dosya','Korku Vadisi',30); y=y[1:]+y[:1]; t=texts(); ok('bastaki sona',sira(HSIRA,t)==y and vt()==y,(t,vt()))
    x,u=yer(y[1]); at=db('select max(updatedAt) from series_books'); sh(f'input tap {x} {u}'); time.sleep(2); sh(f'input swipe {x} {u} {x} {u} 1300'); time.sleep(2); t=texts(); ok('tutamaga dokunmak ve basili tutmak bir sey acmaz',sira(HSIRA,t)==y and 'Favori' not in t and at==db('select max(updatedAt) from series_books'),t)
    sh(f'input swipe {W//3} {u} {W//3} {u-300} 400'); time.sleep(1); t=texts(); ok('satiri kaydirmak siralamaz',vt()==y,vt())
    if not has(y[1]): acik()
    tap(y[0],long=True,exact=True); t=texts(); ok('satira uzun basinca kart','Favori' in t and 'Seri' in t,t); tap('Kitap bilgisini düzenle'); t=texts(); shot('82-bilgi'); ok('sira alani 1','1' in t,t); geri(); geri()
    if has('Kitap bilgisini düzenle') and not has('Kütüphane'): geri()
    find('Sherlock Holmes'); shot('83-on-kapak'); acik(); tap(y[0],exact=True); time.sleep(3); t=texts(); ok('satira dokununca kitap acildi','Kütüphane' not in t and y[3] not in t,t); shot('84-kitap'); stop(); start(5)
    acik(); t=texts(); ok('yeniden acinca sira duruyor',sira(HSIRA,t)==y,t); geri()
    geri()
if KISIM in 'ad':
    print('\n# baska serilerin kitaplariyla karisik uzun seri'); stop(); edit(lambda c:(c.execute('delete from series_books'),c.execute('delete from book_marks'),c.execute('delete from shelf_books'),c.execute('delete from shelves'))); paketle('Hepsi',list(K.values())); start(6); acik('Hepsi')
    BAS=[r[0] for r in db('select title from books')]; g=sira(BAS); print(g); i=g[0]
    x,y1=yer(i)
    if int(api)>=30:
        sh(f'input motionevent DOWN {x} {y1}; input motionevent MOVE {x} {y1+60}; input motionevent MOVE {x} {H//2}; input motionevent MOVE {x} {H-40}; input motionevent MOVE {x} {H-30}'); time.sleep(5); shot('85-kenarda'); sh(f'input motionevent UP {x} {H-30}'); time.sleep(2)
    else: sh(f'input swipe {x} {y1} {x} {H*2} 9000'); time.sleep(2)
    v=vt('Hepsi'); print(v); ok('kenarda liste kaydi, ilk kitap sona gitti',v[-1]==i and len(v)==15 and no('Hepsi')==list(range(1,16)),v); ok('otekilerin sirasi bozulmadi',v[:len(g)-1]==g[1:],(g,v)); shot('86-sonda')
    x,y1=yer(i); sh(f'input swipe {x} {y1} {x} {-H} 9000'); time.sleep(3); v2=vt('Hepsi'); ok('yukari kenarda da kaydi, basa dondu',v2==[i]+v[:-1],v2); t=texts(); ok('pencere basta, ayni sira',sira(BAS,t)==v2[:len(sira(BAS,t))],t)
    for ms in (7000,5000,8000,6000):
        for son in (H*2,-H):
            w=vt('Hepsi'); e=[z for z in sira(BAS) if z==i][0]; x,y1=yer(e); sh(f'input swipe {x} {y1} {x} {son} {ms}'); time.sleep(2); z=vt('Hepsi'); r=[k for k in w if k!=e]; ok(f'{ms} ms {"asagi" if son>0 else "yukari"}',z==(r+[e] if son>0 else [e]+r),z)
    v2=vt('Hepsi')
    b=v2[1]; tap(b,long=True,exact=True); tap('Kitap bilgisini düzenle'); tap('Okunacak',last=True); tap('Kaydet'); ok('bilgi kaydedince karisik serinin sirasi durdu',vt('Hepsi')==v2 and no('Hepsi')==list(range(1,16)),(vt('Hepsi'),no('Hepsi'))); 
    if has('Kitap bilgisini düzenle') and not has('Kütüphane'): geri()
    stop(); start(5); acik('Hepsi'); t=texts(); ok('yeniden acinca karisik sira duruyor',sira(BAS,t)==v2[:len(sira(BAS,t))],(t,v2)); geri()
    print('LOG',sh('logcat -d -s DENEME'))
if KISIM=='b':
    tap('Diğer'); tap('Tema',exact=True); tap('Gece',exact=True); acik()
    for s in ('window_animation_scale','transition_animation_scale','animator_duration_scale'): sh(f'settings put global {s} 1')
    sh('settings put system show_touches 1'); x,y1=yer(HSIRA[4]); _,y0=yer(HSIRA[0]); p=subprocess.Popen(['adb','shell','screenrecord --time-limit 14 --size 540x1170 --bit-rate 1500000 /sdcard/v.mp4']); time.sleep(3)
    sh(f'input swipe {x} {y1} {x} {y0-20} 2500'); time.sleep(1.5); _,y2=yer(HSIRA[1]) ; sh(f'input swipe {x} {y2} {x} {y2+int(180*YOG)} 2000'); p.wait(); time.sleep(1); adb('pull','/sdcard/v.mp4','/tmp/v.mp4')
    v=base64.b64encode(open('/tmp/v.mp4','rb').read()).decode(); [print(f'VIDEO {n} {v[i:i+30000]}') for n,i in enumerate(range(0,len(v),30000))]
    shot('87-gece'); size(1812,2176,420); start(3); 
    if not has(HSIRA[1]): acik()
    t=vt(); surukle(t[0],t[1],20); ok('katlanir boyda siralandi',vt()[:2]==[t[1],t[0]],vt()); shot('88-fold'); size(0,0,0)
if KISIM=='c':
    print(adb('install','-r','/tmp/deneme.apk')); stop(); sh('logcat -c'); r=sh(f'am instrument -w {P}.test/deneme.Tasi'); print(r); l=sh('logcat -d -s DENEME'); print(l)
    ok('ekran okuyucu islemleri',"Dörtlerin İmzası: [Yukarı taşı, Aşağı taşı]" in l and "Kızıl Dosya: [Aşağı taşı]" in l and "Holmes Anıları: [Yukarı taşı]" in l,l); y=[HSIRA[1],HSIRA[0]]+HSIRA[2:]; ok('islemle tasindi',vt()==y and 'sonra: '+', '.join(y) in l,(vt(),l))
bitir()
