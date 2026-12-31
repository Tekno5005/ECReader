# eski surum -> yeni: hicbir kayit kaybolmamali. arguman: eski apk adi
from yardim import *
import dosyalar; dosyalar.uret()
esk=sys.argv[1]; F=['alice.epub','alice.pdf','cizgi.cbz','metin.txt','belge.docx']; api=setup(['/tmp/k/'+f for f in F],esk); stop()
K=dict(db('select fileName,fingerprint from books')); T=int(time.time()*1000); v=db('pragma user_version')[0][0]; print('eski veritabani surumu',v,K)
TB=[t for t, in db("select name from sqlite_master where type='table' and name not like 'android%' and name not like 'room%' and name not like 'sqlite%'")]
L=json.dumps(loc(A%2,0.3)); g=T//86400000
def seed(c):
    c.execute("insert into shelves(id,name,createdAt) values(9,'Raf Deneme',1)"); [c.execute('insert into shelf_books values(9,?)',(K[f],)) for f in ('alice.epub','alice.pdf')]
    c.execute("insert or replace into book_marks(bookKey,favorite,toRead,finished,hidden,customTitle,updatedAt) values(?,1,0,1,0,'Alice (benim)',5)",(K['alice.epub'],))
    c.execute("insert or replace into reading_positions(key,locator,progress,updatedAt,page,pageCount) values(?,?,0.3,?,30,100)",(K['alice.epub'],L,T)); c.execute("insert or replace into reading_positions(key,locator,progress,updatedAt,page,pageCount) values(?,'pdf:3:0.0',0.2,?,4,20)",(K['alice.pdf'],T))
    c.execute("update books set progress=0.3,page=30,pageCount=100,lastOpenedAt=? where fileName='alice.epub'",(T,))
    c.execute("insert into vocabulary(uid,word,normalized,translation,sentence,bookTitle,createdAt,updatedAt,deleted) values('u1','Rabbit','rabbit','tavsan','The Rabbit ran.','Alice',1,1,0)")
    c.execute("insert into annotations(uid,bookKey,kind,locator,progress,quote,note,createdAt,updatedAt,deleted) values('a1',?,1,?,0.3,'Rabbit','benim notum',1,1,0)",(K['alice.epub'],L))
    c.execute("insert into annotations(uid,bookKey,kind,locator,progress,quote,createdAt,updatedAt,deleted) values('a2',?,3,?,0.3,'Rabbit',1,1,0)",(K['alice.epub'],L))
    for i in range(5): c.execute('insert or replace into reading_days values(?,?)',(g-i,(20+i)*60000))
    if 'series_books' in TB: c.execute("insert or replace into series_books values(?,'Dizi Deneme',5)",(K['metin.txt'],))
    if 'study_progress' in TB: c.execute("insert into study_progress values('rabbit','{}',0,5)")
edit(seed); prefs(theme_mode='NIGHT',epub_page_turn='CONTINUOUS',pdf_page_turn='VERTICAL',auto_open_last=False,library_view='LIST')
def tablolar(): return {t:(lambda c,r:[dict(zip(c,x)) for x in r])([x[1] for x in db(f'pragma table_info({t})')],db(f'select * from {t}')) for t in TB}
start(6); cek('eski'); stop(); once=tablolar(); pr=adb('exec-out',f'cat /data/data/{P}/files/datastore/settings.preferences_pb',bin=True); print({t:len(r) for t,r in once.items()})
print(adb('install','-r',f'/tmp/{O.APK}.apk').strip()[-80:]); sh('logcat -c'); start(9); time.sleep(6); cek('yeni'); t=texts(); print(t); stop(); son=tablolar(); print('yeni veritabani surumu',db('pragma user_version'),db('pragma integrity_check')); ok('surum 11',db('pragma user_version')[0][0]==11)
ATLA={'books':('coverPath','coverState','lastModified','title','author')}
for tb in TB:
    z=lambda r:{k:x for k,x in r.items() if k not in ATLA.get(tb,())}
    kayip=[r for r in once[tb] if not any(all(s.get(k)==x for k,x in z(r).items()) for s in son[tb])]; ok(f'{tb}: {len(once[tb])} satir duruyor',not kayip,(kayip,son[tb]))
p2=adb('exec-out',f'cat /data/data/{P}/files/datastore/settings.preferences_pb',bin=True); ok('ayarlar duruyor',all(x in p2 for x in (b'NIGHT',b'CONTINUOUS',b'VERTICAL')),(pr,p2))
ok('listede',any('Alice (benim)' in x for x in t),t)
start(5); [sh('input swipe 500 1800 500 700 300') for _ in range(4)]; time.sleep(1.5); ok('raf listede',bool(nodes('Raf Deneme')),texts()); tap('Raf Deneme'); time.sleep(2); u=texts(); cek('raf'); ok('rafta iki kitap','Alice (benim)' in u and any('alice' in x.lower() and 'benim' not in x for x in u),u); geri()
print('# kitap acilisi'); stop(); start(5); tap('Alice (benim)',last=True); time.sleep(7); p=wait(current,20); cek('kitap'); ok('kaldigi yerde',p and '2-h-2' in (ev(p,'location.href+[...document.querySelectorAll("iframe")].map(x=>x.src).join()') or '') or bool(p and visible(p)),p and p['url'])
print(db('select key,locator from reading_positions')); geri(); geri(); start(3)
def git(x):
    for _ in range(4):
        if nodes('Ayarlar',True): break
        geri(); start(2)
    tap('Ayarlar',True)
    for _ in range(4):
        if nodes(x,True): break
        sh('input swipe 500 1700 500 900 300'); time.sleep(1)
    tap(x,True); time.sleep(2)
git('Sözlüğüm'); ok('kelime listede',bool(nodes('Rabbit')),texts()); cek('sozluk'); geri(); geri(); git('Okuma istatistikleri'); ok('sureler',any('110' in x or '1 sa' in x for x in texts()),texts()); cek('istatistik')
end()
