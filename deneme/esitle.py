# 0.1.2 ve 0.1.3'ten guncelleme; 0.1.3'lu cihazla eslesme (klasorle, ayni SyncData).
from yardim import *
import ortak as O
D='/sdcard/Documents/esitle'
def kur(a): print(a,adb('install','-r','-d',f'/tmp/{a}.apk').strip()[-60:])
def surum(): return sh(f'dumpsys package {P} | grep versionName').strip()
sh(f'mkdir -p {D}')
def sakla(f):
    edit(lambda c:None); shutil.copy('/tmp/t.db',f)
def koy(f):
    adb('push',f,'/data/local/tmp/t.db'); sh('chmod 644 /data/local/tmp/t.db'); sh(f"run-as {P} sh -c 'cp /data/local/tmp/t.db databases/ecreader.db; rm -f databases/ecreader.db-wal databases/ecreader.db-shm'")
shutil.copy('/tmp/yeni.apk','/tmp/yeni.saklanan'); shutil.copy('/tmp/eski12.apk','/tmp/yeni.apk'); api=setup(['/tmp/k/alice.epub','/tmp/k/alice.pdf']); shutil.copy('/tmp/yeni.saklanan','/tmp/yeni.apk')
print(surum()); stop(); key,=db("select fingerprint from books where fileName='alice.epub'")[0]; pk,=db("select fingerprint from books where fileName='alice.pdf'")[0]
AT=json.dumps({**loc(A%2,0.3),'title':'x','text':{'before':'','highlight':'Rabbit','after':''}})
edit(lambda c:(c.execute("insert into annotations(uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted) values('n1',?,1,?,0.2,'x','Rabbit','eski not',5,5,0)",(key,AT)),c.execute("insert into annotations(uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted) values('b1',?,0,?,0.2,'x',null,null,5,5,0)",(key,json.dumps(loc(A%2,0.3))))))
start(4); stop(); print('user_version',db('pragma user_version'))
sakla('/tmp/v12.db'); kur('eski13'); start(6); stop(); sakla('/tmp/v13.db'); print('0.1.3 veritabani',db('pragma user_version')); kur('eski12'); koy('/tmp/v12.db')
kur('yeni'); start(6); stop(); print(surum(),db('pragma user_version')); n=notlar(); ok('0.1.2 -> yeni: not ve yer imi kaldi',[x[0] for x in n]==[1,0] and n[0][3]=='eski not',n)
O.KEYS['alice.epub']=key; open_book('alice.epub','LIGHT','HORIZONTAL',None,loc(A%2,0.3)); p=current(); ok('0.1.2 -> yeni: kitap acildi',bool(p)); cek('gecis-012')
w=orta(p); press(w); tap('Vurgula',True); tap('Pembe',True); time.sleep(1); print(canli()); ok('gecisten sonra vurgu',(4,w[0]) in canli())
print('# klasor secme'); stop(); prefs(auto_open_last=False); start(5); tap('Diğer') if nodes('Diğer') else print(texts()); [tap(t) for t in ('Eşitleme',) if nodes(t)]; print(texts()); sh(f'input swipe {O.W//2} {int(O.H*.8)} {O.W//2} {int(O.H*.2)} 400'); time.sleep(1); tap('Klasör seç'); time.sleep(3); print(texts()); cek('saf')
def saf():
    for _ in range(6):
        t=texts()
        if any('USE THIS FOLDER'==x.upper() for x in t) and any('esitle'==x for x in t) and not nodes('Documents',True): break
        if nodes('esitle',True): tap('esitle',True)
        elif nodes('Documents',True): tap('Documents',True)
        elif nodes('Show roots'): tap('Show roots'); [tap(x) for x in ('sdk_gphone',) if nodes(x)]
        time.sleep(1)
    for x in ('Use this folder','USE THIS FOLDER'):
        if nodes(x,True): tap(x,True); break
    time.sleep(1)
    for x in ('Allow','ALLOW'):
        if nodes(x,True): tap(x,True); break
    time.sleep(4)
saf(); cek('saf-sonra'); print(texts(),sh(f'ls -la {D}'))
def dosyalar(): return [x for x in sh(f'ls {D}').split() if x.endswith('.json')]
def oku(f): return json.loads(adb('exec-out','cat',f'{D}/{f}',bin=True))
O.EK=dict(sync_folder='content://com.android.externalstorage.documents/tree/primary%3ADocuments%2Fesitle'); own=wait(dosyalar,20); ok('esitleme dosyasi',bool(own),sh(f'ls -la {D}'))
a={x['uid']:x for x in oku(own[0])['annotations']}; h=next(x for x in a.values() if x['kind']>1); ok('yeni surum rengi yazdi',h['kind']==4,h)
print("# 0.1.3 kurulu cihaza donus (0.1.3'un kendi veritabani geri konur)"); stop(); satir=db("select uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted from annotations where kind>1"); kur('eski13'); koy('/tmp/v13.db'); edit(lambda c:c.executemany("insert into annotations(uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted) values(?,?,?,?,?,?,?,?,?,?,?)",satir))
uzak={'format':'ecreader-sync','version':1,'deviceId':'uzak','deviceName':'Tablet','writtenAt':1,'positions':[],'vocabulary':[],'books':[],'annotations':[{'uid':'z%d'%k,'bookKey':key,'kind':k,'locator':json.dumps({**loc(A%2,0.31),'text':{'before':'','highlight':'Alice','after':''}}),'progress':.2,'label':'x','quote':'Alice','note':None,'createdAt':50+k,'updatedAt':50+k,'deleted':False} for k in (2,3,4,5)]+[{'uid':'p1','bookKey':pk,'kind':1,'locator':'pdf:3:0.25','progress':.2,'label':'Sayfa 4','quote':'Alice','note':'pdf notu','createdAt':9,'updatedAt':9,'deleted':False}]}
def yaz(d,n): json.dump(d,open('/tmp/u.json','w')); adb('push','/tmp/u.json',f'{D}/{n}')
yaz(uzak,'ecreader-sync-uzak.json'); start(8); n=notlar(); ok('0.1.3 vurgulari aldi, turu korudu',sorted(x[0] for x in n if x[5].startswith('z'))==[2,3,4,5],n)
open_book('alice.epub','LIGHT','HORIZONTAL',None,loc(A%2,0.3)); xy(O.W/2,O.H/2); tap('Yer imleri ve notlar'); tap('Notlar'); cek('013-liste'); ok('0.1.3 listesi bozulmadi',bool(nodes('eski not')) and not nodes('Vurgular'),texts()); stop(); start(8); time.sleep(3)
b={x['uid']:x for x in oku(own[0])['annotations']}; ok('0.1.3 renkleri geri yolladi',all(b.get('z%d'%k,{}).get('kind')==k and b['z%d'%k]['updatedAt']==50+k for k in (2,3,4,5)) and b[h['uid']]['kind']==4,b)
print('# 0.1.3 -> yeni'); stop(); kur('yeni'); uzak['annotations'][1].update(kind=5,updatedAt=int(time.time()*1000)); uzak['annotations'][2].update(deleted=True,updatedAt=int(time.time()*1000)); yaz(uzak,'ecreader-sync-uzak.json'); start(8); n={x[5]:x for x in notlar()}; ok('renk degisikligi ve silme esitlendi',n['z3'][0]==5 and n['z4'][2]==1 and n['z2'][0]==2 and n['z5'][2]==0,n)
open_book('alice.epub','LIGHT','HORIZONTAL',None,loc(A%2,0.3)); cek('esitlenmis'); xy(O.W/2,O.H*.9); tap('Yer imleri ve notlar'); tap('Vurgular'); cek('esitlenmis-liste'); t=texts(); ok('liste renkli','Mor' in t and 'Sarı' in t,t)
open_book('alice.pdf','LIGHT','HORIZONTAL',None,'pdf:3:0.0'); cek('pdf-not-eski')
end()
