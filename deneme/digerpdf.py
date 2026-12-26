# PDF'yi baska uygulamada acma.
from ortak import *
setup('/tmp/yeni.apk'); W,H=size()
V=lambda: sh("cmd package query-activities --brief -a android.intent.action.VIEW -d content://x/y -t application/pdf"); print(V())
def lib(**kw): stop(); prefs(auto_open_last=False,**kw); sh('logcat -c'); start(6)
def top(): 
    m=re.search(r'topResumedActivity=.*?(\S+/\S+)',sh('dumpsys activity activities')); return m[1] if m else ''
def opened(): return sh('logcat -d -s IzleyiciTest')
others=[l for l in V().split() if '/' in l and P not in l]; print('emulatorde hazir PDF acanlar:',others)
for o in others: print(sh('pm disable-user '+o.split('/')[0]))
if len(sys.argv)>1:
    print('\n# varsayilan ECReader ise'); adb('install','-r','-g','/tmp/izleyici.apk'); lib(external_pdf='ALWAYS'); tap('alice.pdf') if nodes('alice.pdf') else tap('alice',last=False); time.sleep(3); print(texts()); tap('ECReader',True); time.sleep(1); tap('Always'); time.sleep(5); print(top(),texts())
    d=sh("cmd package resolve-activity --brief -a android.intent.action.VIEW -d content://x/y -t application/pdf"); print(d); ok('varsayilan ECReader oldu',P in d,d)
    for n in (1,2):
        lib(external_pdf='ALWAYS'); tap('alice.pdf') if nodes('alice.pdf') else tap('alice',last=False); time.sleep(4); t=texts(); print(top(),t); show('pdf-varsayilan-biziz'); ok('digerlerine sorulur, ECReader listede yok',('IzleyiciTest' in t and 'ECReader' not in t) or 'izleyici' in top(),(top(),t))
    done()
print('\n# baska uygulama yok'); lib(external_pdf='ALWAYS'); tap('alice',last=False) if not nodes('alice.pdf') else tap('alice.pdf'); show('pdf-uygulama-yok'); t=texts(); ok('aciklama cikti',any('PDF açabilen başka bir uygulama yok' in x for x in t),t); tap("ECReader'da aç"); time.sleep(3); ok('ECReaderda acildi',P in top() and has('Sayfa 1 /'),texts())
print(adb('install','-r','-g','/tmp/izleyici.apk').strip()[-40:])
PDF=lambda: (tap('alice.pdf') if nodes('alice.pdf') else tap('alice',last=False))
print('\n# her zaman'); lib(external_pdf='ALWAYS'); PDF(); time.sleep(3); print(top(),texts()); show('pdf-kim-acsin')
if 'izleyici' not in top():
    tap('IzleyiciTest'); time.sleep(1)
    for b in ('Just once','JUST ONCE','Yalnızca bir defa'):
        if nodes(b): tap(b); break
time.sleep(2); ok('baska uygulama dosyayi okudu','boyut=156533' in opened(),opened()); ok('baska uygulama onde','izleyici' in top(),top()); sh('input keyevent 4'); time.sleep(2); ok('geri gelince kutuphane',has('Kütüphane'),texts())
print('\n# acilista son kitap'); book('alice.pdf',external_pdf='ALWAYS'); ok('acilista kutuphanede kalir',P in top() and has('Kütüphane'),(top(),texts())); book('alice.pdf'); ok('ayar kapaliyken son PDF acilir',has('Sayfa 1 /'),texts())
print('\n# boyut siniri'); lib(external_pdf='LARGE',external_pdf_limit=1.0); PDF(); time.sleep(3); ok('kucuk dosya ECReaderda',P in top() and has('Sayfa 1 /'),(top(),texts()))
f=open('/tmp/ornek/alice.pdf','ab'); f.write(b'\n%'+b'x'*2_000_000); f.close(); stop(); put('/tmp/ornek/alice.pdf','alice.pdf'); lib(external_pdf='LARGE',external_pdf_limit=1.0); time.sleep(3); PDF(); time.sleep(3)
if 'izleyici' not in top() and nodes('IzleyiciTest'): tap('IzleyiciTest'); time.sleep(1); [tap(b) for b in ('Just once',) if nodes(b)]
time.sleep(2); ok('buyuk dosya baska uygulamada','izleyici' in top(),(top(),texts())); 
print('\n# EPUB etkilenmez'); lib(external_pdf='ALWAYS'); tap("Alice's"); time.sleep(4); ok('EPUB ECReaderda',P in top(),top())
done()
