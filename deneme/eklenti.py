from yardim import *
api=setup(['/tmp/k/alice.epub']); stop(); edit(lambda c:(words('Rabbit','window')(c),c.execute("update vocabulary set translation='anlam',sentence='The Rabbit ran to the window.',bookTitle='Alice'"))); [print(adb('install','-r',f'/tmp/{x}.apk').strip()[-30:]) for x in ('ornek','calis')]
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
print('\n# Calis'); ok('Calis dugmesi','Çalış' in t,t); tap('Çalış',True); time.sleep(6); t=texts(); cek('calis'); print(t); ok('kelime geldi',any('abbit' in x or 'window' in x for x in t),t)
if nodes('Anlamı göster'): tap('Anlamı göster'); time.sleep(1); t=texts(); cek('calis-2'); print(t); b=[x for x in ('Zorlandım','Hatırladım','Biliyordum','Bildim','İyi') if x in t]; print(b); (tap(b[0],True) if b else None); time.sleep(2); print('ilerleme',db('select * from study_progress')); ok('ilerleme kaydedildi',bool(b) and len(db('select * from study_progress'))>0,(b,db('select * from study_progress')))
sh('am force-stop io.github.tekno5005.ecreader.plugin.calis'); stop(); start(5)
print('\n# ornek kaynak'); eklentiler(); tap('ECReader örnek kaynak',True); time.sleep(3); cek('romanlar'); print(texts())
def ara(q):
    e=[n for n in dump().iter() if n.get('class')=='android.widget.EditText']
    if e: x1,y1,x2,y2=box(e[0]); xy((x1+x2)/2,(y1+y2)/2,1); sh('input keyevent 123; for i in 1 2 3 4 5 6 7 8; do input keyevent 67; done'); sh(f'input text {q}'); sh('input keyevent 66'); time.sleep(4)
if not nodes("Alice's Adventures"): ara('alice')
print(texts()); tap("Alice's Adventures",last=True); time.sleep(3); cek('roman'); t=texts(); print(t[:15])
ok('bolumler',any('CHAPTER' in x or 'Bölüm' in x for x in t),t)
print('\n# indirme'); tap('Çevrimdışı okumak için indir'); time.sleep(1); cek('indir'); tap('İndir',True); r=wait(lambda:nodes('12 / 12'),60); cek('indirildi'); ok('12 bolum indi',bool(r),texts()); print(texts()); print(sh(f'dumpsys jobscheduler | grep -A3 {P} | head -20'))
f=nodes('CHAPTER II') or nodes('CHAPTER')
if f: x1,y1,x2,y2=box(f[0]); xy((x1+x2)/2,(y1+y2)/2,5); t=texts(); cek('bolum'); print(t[:8]); ok('bolum acildi',bool(nodes('Sonraki bölüm',True)) or bool(current()),t); tap('Sonraki bölüm',True); time.sleep(3); cek('bolum-2'); tap('Sesli oku',True); time.sleep(5); cek('bolum-sesli'); print(texts()[:10]); geri(); geri()
print('\n# resimli bolum'); 
for _ in range(4):
    if any(n.get('class')=='android.widget.EditText' for n in dump().iter()) and not nodes('Bölüm bul'): break
    geri()
ara('rnek'); print(texts()); tap('Örnek çizgi roman',last=True); time.sleep(3); t=texts(); print(t[:12]); f=nodes('Bölüm 1',True)
if ok('resimli bolum listede',bool(f),t): x1,y1,x2,y2=box(f[-1]); xy((x1+x2)/2,(y1+y2)/2,8); cek('resimli'); ok('resimli bolum hatasiz',not nodes('Yeniden dene'),texts()); sh('input swipe 500 1800 500 600 300'); time.sleep(2); cek('resimli-2')
c=sh('logcat -d -b crash'); ok('eklentiler cokmedi','ecreader.plugin' not in c,c[-2000:])
end()
