from yardim import *
import dosyalar; dosyalar.uret()
turn=sys.argv[1]; F=['alice.epub','alice.pdf','cizgi.cbz','metin.txt','roman.fb2','belge.docx','tablo.xlsx','sunu.pptx']; api=setup(['/tmp/k/'+f for f in F])
cek('kutuphane')
KUT=lambda:bool(nodes('Ayarlar',True))
def menu_ac():
    for x,y in ((.5,.5),(.5,.12),(.98,.5)):
        if menude(): return True
        xy(O.W*x,O.H*y)
    return menude()
for f in F:
    print('\n#',f); open_book(f,'LIGHT',turn,[],t=9); ok(f+': acildi',bool(sh(f'pidof {P}').strip()) and not KUT(),texts()[:12]); cek(f'{f}-{turn}')
    if f not in ('alice.pdf','cizgi.cbz'):
        p=wait(current,20); v=visible(p,'[A-Za-z]{4,}') if p else []; ok(f+': metin gorunuyor',len(v)>0,ev(p,"document.documentElement.outerHTML.slice(0,600)") if p else 'WebView yok'); print('   ',[x[0] for x in v[:8]])
    def cevir():
        if turn=='HORIZONTAL': sh(f'input swipe {int(O.W*.85)} {int(O.H*.5)} {int(O.W*.15)} {int(O.H*.5)} 200')
        else: sh(f'input swipe {int(O.W*.5)} {int(O.H*.75)} {int(O.W*.5)} {int(O.H*.25)} 200')
        time.sleep(3)
    a=db('select locator from reading_positions')
    cevir()
    if a==db('select locator from reading_positions'): print('    ikinci kaydirma'); cevir(); cek(f'{f}-2')
    b=db('select locator from reading_positions'); print('    konum',a!=b,str(b)[:130])
    if f not in ('sunu.pptx','tablo.xlsx'): ok(f+': konum kaydedildi',bool(b) and a!=b,(a,b))
    if ok(f+': menu acildi',menu_ac(),texts()):
        tap('Görünüm ayarları'); time.sleep(1); ok(f+': gorunum paneli',len(texts())>5); cek(f'{f}-panel') if f in ('alice.epub','alice.pdf') else None; kapat()
        if nodes('İçindekiler',True): tap('İçindekiler',True); print('    icindekiler',texts()[:6]); kapat()
        elif menu_ac() and nodes('İçindekiler',True): tap('İçindekiler',True); print('    icindekiler',texts()[:6]); kapat()
print('\n# kelime ceviri ve sozluge ekleme'); open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3)); p=current(); w=orta(p,'(?<![A-Za-z])[a-z]{5,}(?![a-z])'); press(w); tap('Çevir',True); time.sleep(2); t=texts(); cek('ceviri'); print('kelime',w[0],'onde',onde()); print(sh('logcat -d -b all | grep -iE "ecreader|lowmem|lmkd|tombstone|DEBUG|am_|libc " | tail -120') if not onde() else ''); ok('sozluk paneli',paneli(t),t); tap('Sözlüğe ekle',True); time.sleep(1); n=db('select word,translation is not null,length(sentence)>0 from vocabulary where deleted=0'); ok('kelime sozluge yazildi',len(n)==1 and n[0][1:]==(1,1),n); kapat()
print('\n# sesli okuma'); open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3)); print('motorlar',sh('settings get secure tts_default_synth').strip(),sh('pm list packages | grep tts').strip()); menu_ac(); tap('Sesli oku'); time.sleep(6); t=texts(); cek('sesli'); print(t); print(sh(f'dumpsys activity services {P} | grep -i ServiceRecord')); ok('sesli okuma cubugu',any(x in t for x in ('Duraklat','Oku','Sesli okumayı kapat')),t)
if nodes('Sonraki cümle',True): tap('Sonraki cümle',True); time.sleep(3); cek('sesli-2'); tap('Sesli okumayı kapat',True)
print('\n# uygulamadan cik, geri don'); sh('input keyevent 3'); time.sleep(2); start(4); geri(); time.sleep(2); ok('kutuphane',KUT() or (geri() or KUT()),texts()); cek('kutuphane-son')
end()
