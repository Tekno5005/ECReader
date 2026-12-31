from yardim import *
import dosyalar; dosyalar.uret()
api=setup(['/tmp/k/'+f for f in ('alice.epub','alice.pdf','cizgi.cbz','metin.txt')]); g=int(time.time()*1000)//86400000
def seed(c):
    words('Rabbit','window')(c)
    k,=c.execute("select fingerprint from books where fileName='alice.epub'").fetchone()
    c.execute("insert into annotations(uid,bookKey,kind,locator,progress,quote,note,createdAt,updatedAt,deleted,bookTitle) values('a9','yok',1,'{}',0.3,'Rabbit','kalan not',1,1,0,'Silinmiş kitap')")
    c.execute("insert into series_books values(?,'Dizi Deneme',5)",(k,)); [c.execute('insert into reading_days values(?,?)',(g-i,(20+i)*60000)) for i in range(9)]
stop(); edit(seed); start(5); cek('kutuphane')
def ayar():
    for _ in range(5):
        if nodes('Ayarlar',True) and nodes('Ara',True): tap('Ayarlar',True); return
        if nodes('Klasörler',True): break
        geri(); 
        if not sh('dumpsys activity activities | grep -m1 -i ResumedActivity').count(P): start(3)
def git(x):
    ayar()
    for _ in range(3): sh('input swipe 500 900 500 1900 200')
    for _ in range(6):
        if nodes(x,True): break
        sh('input swipe 500 1700 500 1000 400'); time.sleep(1)
    tap(x,True); time.sleep(2.5)
def bak(x,*bek):
    print('\n#',x); git(x); t=texts(); cek(x); ok(x,all(any(b in y for y in t) for b in bek),t); return t
bak('Klasörler','Acilan'); geri(); geri(); bak('Yeni raf'); 
sh('input text RafUi'); time.sleep(1); print(texts()); [tap(x,True) for x in ('Kaydet','Oluştur','Ekle','Tamam') if nodes(x,True)][:1]; time.sleep(1); print('raflar',db('select name from shelves')); geri()
bak('Kalan notlar','Silinmiş kitap'); geri(); bak('Sözlüğüm','Rabbit','window'); geri(); print(bak('Okuma istatistikleri','dakika')); sh('input swipe 500 1700 500 700 300'); cek('istatistik-alt'); geri()
bak('Okuma ekranı'); kapat(); bak('Tema'); print(texts()); 
for x in ('Gece','Sepya','Açık'):
    if not nodes(x,True): git('Tema')
    tap(x,True); time.sleep(1.5); cek('tema-'+x)
bak('Arayüz rengi'); tap('Mavi',True) if nodes('Mavi',True) else geri(); bak('Sayfa rengi'); kapat(); bak('Menü yazısı'); kapat(); bak('Tema kur','Dosyadan tema kur'); geri()
bak('Uygulama simgesi','Akan sayfalar','Kitap'); once=sh(f'cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {P}').strip(); tap('Kitap',True); time.sleep(4); sh('input keyevent 3'); time.sleep(4); son=sh(f'cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {P}').strip(); ok('simge degisti',once!=son and 'IconBook' in son,(once,son)); sh(f'am start -W -n {son.splitlines()[-1]}'); time.sleep(5); ok('yeni simgeyle acildi',bool(sh(f'pidof {P}').strip()),''); cek('simge-sonra'); print(texts()[:8])
start_=O.start
def start2(t=5): sh(f'am start -W -n {son.splitlines()[-1]}'); time.sleep(t)
globals()['start']=start2; O.start=start2
bak('Lisanslar','Apache'); geri(); bak('Eşitleme','Cihaz eşleştir'); tap('Cihaz eşleştir',True); time.sleep(5); t=texts(); cek('eslestir'); ok('eslestirme ekrani','Cihaz eşleştir' in t and any('Bu cihazın adı' in x for x in t),t); geri(); geri(); bak('Eklentiler'); geri()
print('\n# kurulan temalar')
for x in ('ai1','piksel'):
    i=tema(x); prefs(theme_mode='LIGHT',installed_theme=i,auto_open_last=False); start2(7); cek('kurulan-'+x); t=texts(); ok('kurulan tema '+x,any('Kütüphane' in y for y in t),t); git('Tema kur'); cek('kurulan-liste-'+x); geri()
print('\n# arama, siralama, gorunum, kitap karti'); stop(); prefs(theme_mode='LIGHT',auto_open_last=False); start2(5); tap('Ara',True); sh('input text alice'); time.sleep(2); cek('arama'); print(texts()); geri(); geri(); start2(2); tap('Sırala',True); print(texts()); geri(); [tap(x,True) for x in ('Izgara görünümü','Liste görünümü') if nodes(x,True)][:1]; time.sleep(2); cek('gorunum')
n=nodes('metin'); 
if n: x1,y1,x2,y2=box(n[-1]); sh(f'input swipe {(x1+x2)//2} {(y1+y2)//2} {(x1+x2)//2} {(y1+y2)//2} 900'); time.sleep(2); print(texts()); cek('kitap-karti'); geri()
print('\n# disaridan dosya acma'); sh('mkdir -p /sdcard/Download'); adb('push','/tmp/k/metin.txt','/sdcard/Download/disari.txt'); sh('content insert --uri content://media/external/file --bind _data:s:/sdcard/Download/disari.txt --bind mime_type:s:text/plain'); q=sh("content query --uri content://media/external/file --projection _id --where \"_data like '%disari.txt'\""); print(q); m_=re.findall(r'_id=(\d+)',q)
if m_:
    sh('logcat -c'); c=sh(f'cmd package query-activities --brief -a android.intent.action.VIEW -t text/plain -d content://media/external/file/{m_[0]} | grep {P}').strip().splitlines(); print(c)
    if c: print(sh(f'am start -W --grant-read-uri-permission -a android.intent.action.VIEW -t text/plain -d content://media/external/file/{m_[0]} -n {c[0].strip()}')); time.sleep(9); cek('disaridan'); print(texts()[:8]); print(db('select fileName from books'))
end()
