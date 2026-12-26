# Gecici: yayimlanan imzali surumun ustune taslaktaki imzali surumu kurar, veriyi karsilastirir.
import subprocess, time, re, sys, sqlite3, os, base64, glob, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'; D=f'/data/data/{P}'; fails=[]; W,H=1080,2340
def adb(*a, bin=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=180)
    return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
def sh(c): return adb('shell',c)
def ok(name,cond,info=''):
    print(('GECTI ' if cond else 'KALDI ')+name,'' if cond else info,flush=True)
    if not cond: fails.append(name)
def texts():
    for _ in range(5):
        sh('uiautomator dump /sdcard/d.xml'); x=adb('exec-out','cat','/sdcard/d.xml',bin=True)
        try: return [(t,n.get('bounds')) for n in ET.fromstring(x).iter() for t in (n.get('text'),n.get('content-desc')) if t]
        except ET.ParseError: time.sleep(1)
    return []
def tap(label):
    for _ in range(6):
        f=[b for t,b in texts() if label in t]
        if f:
            x1,y1,x2,y2=map(int,re.findall(r'\d+',f[0])); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(2); return
        sh(f'input swipe 540 1500 540 900 400'); time.sleep(1.5)
    ok('dokunma: '+label,False,texts())
def pull():
    for s in ('','-wal'):
        f='/tmp/t.db'+s
        if os.path.exists(f): os.remove(f)
        if sh(f'[ -f {D}/databases/ecreader.db{s} ] && echo var').strip()=='var': adb('pull',f'{D}/databases/ecreader.db{s}',f)
def db(q):
    pull(); c=sqlite3.connect('/tmp/t.db'); r=c.execute(q).fetchall(); c.close(); return r
def edit(fn):
    pull(); c=sqlite3.connect('/tmp/t.db'); fn(c); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
    adb('push','/tmp/t.db','/data/local/tmp/t.db'); sh(f'cat /data/local/tmp/t.db > {D}/databases/ecreader.db; rm -f {D}/databases/ecreader.db-wal {D}/databases/ecreader.db-shm')
def stop(): sh(f'am force-stop {P}'); time.sleep(1)
def start(t=5): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(t)
def wait(c,t=90):
    e=time.time()+t
    while time.time()<e:
        if c(): return True
        time.sleep(2)
    return False
def shot(name):
    sh('screencap -p /sdcard/s.png'); adb('pull','/sdcard/s.png','/tmp/s.png')
    subprocess.run('convert /tmp/s.png -resize 360x -quality 50 /tmp/s.jpg',shell=True)
    print(f'RESIM {name} '+base64.b64encode(open('/tmp/s.jpg','rb').read()).decode())
def ver(p): return re.findall(r'version(?:Code|Name)=(\S+)',sh(f'dumpsys package {p}'))[:2]
def inst(f): r=adb('install','-r',f).strip(); print('   ',f,r[-60:]); return 'Success' in r
adb('root'); time.sleep(3); adb('wait-for-device'); print('API',sh('getprop ro.build.version.sdk').strip(),sh('id -u').strip())
subprocess.run(['python3',os.path.dirname(os.path.abspath(__file__))+'/kitap.py','/tmp/ornek'],check=True)
E='/tmp/apk/eski/'; Y='/tmp/apk/yeni/'
ad=lambda d,x: glob.glob(d+x)[0]
print('# 1. yayimlanan 0.1.2')
ok('0.1.2 kuruldu',inst(ad(E,'ECReader-0*.apk')) and inst(ad(E,'*lncrawl*')) and inst(ad(E,'*manga*'))); print(ver(P)); start(); stop()
u=sh(f'stat -c %u {D}').strip()
sh(f'mkdir -p {D}/no_backup/opened')
for f in glob.glob('/tmp/ornek/ilk/*'): adb('push',f,f'{D}/no_backup/opened/'+os.path.basename(f))
sh(f'chown -R {u}:{u} {D}/no_backup; restorecon -RF {D}/no_backup')
edit(lambda c: c.execute("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Açılan dosyalar',1)"))
start(6); ok('0.1.2 15 kitabi taradi',wait(lambda: db('select count(*) from books')[0][0]==15 and db('select count(*) from books where coverState=0')[0][0]==0),db('select fileName,coverState from books'))
def oku(sayfa):
    tap('Alice'); time.sleep(8)
    for _ in range(sayfa): sh('input swipe 900 1200 150 1200 200'); time.sleep(1.2)
    time.sleep(3); shot('kitap'); sh('input keyevent 4'); time.sleep(3)
oku(3); stop()
K=dict(db('select fileName,fingerprint from books'))
def seed(c):
    c.execute("insert into shelves(id,name,createdAt) values(1,'Eskiler',1)")
    c.execute('insert into shelf_books values(1,?)',(K['dracula.epub'],))
    c.execute("insert into book_marks(bookKey,favorite,toRead,finished,hidden,customTitle,updatedAt) values(?,1,0,0,0,'Emma (benim)',5)",(K['emma.epub'],))
    c.execute("insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values('u1','run','run','x',1,1,0)")
    c.execute("insert into annotations(uid,bookKey,kind,locator,progress,note,createdAt,updatedAt,deleted) values('a1',?,1,'{}',0.4,'not',1,1,0)",(K['moby.epub'],))
edit(seed)
TAB={'books':'id,folderId,documentUri,fileName,title,author,format,sizeBytes,lastModified,fingerprint,progress,page,pageCount,addedAt,lastOpenedAt','folders':'*','reading_positions':'*','vocabulary':'*','annotations':'*','shelves':'*','shelf_books':'*','book_marks':'bookKey,favorite,toRead,finished,hidden,customTitle,customAuthor'}
al=lambda: {t:db(f'select {c} from {t} order by 1,2') for t,c in TAB.items()}
once=al(); ok('0.1.2 okuma konumu yazdi',len(once['reading_positions'])==1 and db("select progress from books where fileName='alice.epub'")[0][0]>0,once['reading_positions']); print('KONUM',once['reading_positions'])
ayar=sh(f'cd {D} && find files shared_prefs -type f | sort | xargs md5sum'); v=db('pragma user_version'); print('veritabani',v); start(4); shot('0.1.2-liste'); stop()
once=al()
print('# 2. ustune taslaktaki 0.1.3')
ok('0.1.3 ustune kuruldu',inst(ad(Y,'ECReader-0*.apk')) and inst(ad(Y,'*lncrawl*')) and inst(ad(Y,'*manga*')))
print(ver(P)); ok('surum 4 / 0.1.3',ver(P)==['4','0.1.3'],ver(P)); sh('logcat -c'); start(8)
ok('veritabani 8',db('pragma user_version')==[(8,)],db('pragma user_version')); ok('EPUBlar yeniden okundu',wait(lambda: db('select count(*) from books where coverState=0')[0][0]==0)); time.sleep(3)
sonra=al()
for t in TAB:
    if t in ('shelves','shelf_books','book_marks'): ok(f'{t}: eski satirlar duruyor',set(once[t])<=set(sonra[t]),set(once[t])-set(sonra[t]))
    else: ok(f'{t}: ayni',once[t]==sonra[t],[(a,b) for a,b in zip(once[t],sonra[t]) if a!=b][:3])
print('raflar',db('select name from shelves')); shot('0.1.3-liste')
eski=db("select progress from books where fileName='alice.epub'"); oku(0); yeni=db("select progress from books where fileName='alice.epub'")
ok('kitap kaldigi yerde acildi',abs(eski[0][0]-yeni[0][0])<0.02,(eski,yeni)); print('ilerleme',eski,yeni)
c=sh('logcat -d -b crash'); ok('cokme yok','Process: '+P not in c,c[-3000:])
print('SONUC KALAN:',fails); sys.exit(bool(fails))
