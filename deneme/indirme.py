from yardim import *
api=setup(['/tmp/k/alice.epub']); stop(); edit(lambda c:(words('Rabbit','window')(c),c.execute("update vocabulary set translation='anlam',sentence='The Rabbit ran to the window.',bookTitle='Alice'"))); [print(adb('install','-r',f'/tmp/{x}.apk').strip()[-30:]) for x in ('ornek2','calis')]
sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS'); start(5)
def eklentiler():
    tap('Ayarlar',True)
    for _ in range(5):
        if nodes('Eklentiler',True): break
        sh('input swipe 500 1700 500 900 300'); time.sleep(1)
    tap('Eklentiler',True); time.sleep(2)
eklentiler(); print(texts()); cek('eklentiler')
for k in range(2):
    e=[n for n in dump().iter() if n.get('checkable')=='true' and n.get('checked')=='false']
    if ok(f'eklenti {k} listede',bool(e),texts()): xy(*[(box(e[0])[0]+box(e[0])[2])/2,(box(e[0])[1]+box(e[0])[3])/2]); cek(f'izin-{k}'); tap('Etkinleştir',True); time.sleep(2)
ok('ikisi de acik',len(nodes('Açmak için dokunun'))==2,texts()); geri(); geri(); cek('kutuphane'); t=texts(); print(t)
stop(); start(5)
print('\n# ornek kaynak'); eklentiler(); tap('ECReader örnek kaynak',True); time.sleep(3); cek('romanlar'); print(texts())
def ara(q):
    e=[n for n in dump().iter() if n.get('class')=='android.widget.EditText']
    if e: x1,y1,x2,y2=box(e[0]); xy((x1+x2)/2,(y1+y2)/2,1); sh('input keyevent 123; for i in 1 2 3 4 5 6 7 8; do input keyevent 67; done'); sh(f'input text {q}'); sh('input keyevent 66'); time.sleep(4)
if not nodes("Alice's Adventures"): ara('alice')
print(texts()); tap("Alice's Adventures",last=True); time.sleep(3); cek('roman'); t=texts(); print(t[:15])
ok('bolumler',any('CHAPTER' in x or 'Bölüm' in x for x in t),t)
print('\n# indirme'); tap('Çevrimdışı okumak için indir'); time.sleep(1); cek('indir'); tap('İndir',True); r=wait(lambda:nodes('12 / 12'),60); cek('indirildi'); ok('12 bolum indi',bool(r),texts()); print(texts()); print(sh(f'dumpsys jobscheduler | grep -A3 {P} | head -20'))
cek('indirme-sonra'); stop(); print(adb('uninstall','io.github.tekno5005.ecreader.plugin.sample')); start(5); eklentiler(); t=texts(); cek('indirilenler'); print(t); ok('indirilen kitap listede',any("Alice's Adventures" in x for x in t),t); tap("Alice's Adventures",last=True); time.sleep(3)
for _ in range(4):
    if nodes('CHAPTER II'): break
    sh('input swipe 500 1800 500 900 300'); time.sleep(1)
tap('CHAPTER II'); time.sleep(5); t=texts(); cek('eklentisiz'); ok('eklenti silinince de indirilen bolum aciliyor',any('Curiouser' in x for x in t),t)
end()
