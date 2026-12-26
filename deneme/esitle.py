import subprocess, time, re, sys, os, base64, threading, socket, xml.etree.ElementTree as ET
P='io.github.tekno5005.ecreader'; NOW=lambda:int(time.time()*1000)
fails=[]; T0=time.time()
def say(*a): print(f'[{int(time.time()-T0):4}]',*a,flush=True)
class Dev:
    def __init__(s,ser,ad): s.ser=ser; s.ad=ad
    def adb(s,*a,bin=False,t=90):
        try: r=subprocess.run(['adb','-s',s.ser,*a],capture_output=True,timeout=t)
        except subprocess.TimeoutExpired: return b'' if bin else 'ZAMAN'
        return r.stdout if bin else (r.stdout+r.stderr).decode(errors='replace')
    def sh(s,c,t=90): return s.adb('shell',c,t=t)
    def dump(s):
        for _ in range(4):
            s.sh('uiautomator dump /sdcard/d.xml'); x=s.adb('exec-out','cat','/sdcard/d.xml',bin=True)
            try: return ET.fromstring(x)
            except ET.ParseError: time.sleep(1)
        return ET.Element('x')
    def texts(s): return [t for n in s.dump().iter() for t in (n.get('text'),n.get('content-desc')) if t]
    def has(s,x): return any(x in t for t in s.texts())
    def tap(s,label,kaydir=True):
        for k in range(3):
            for n in s.dump().iter():
                if label in (n.get('text') or '') or label==(n.get('content-desc') or ''):
                    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
                    s.sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(1); return True
            if kaydir: s.sh('input swipe 500 1500 500 700 200')
            time.sleep(1)
        say('   !! bulunamadi:',s.ad,label,s.texts()); return False
    def sql(s,q):
        open(f'/tmp/{s.ad}.sql','w').write(q); s.adb('push',f'/tmp/{s.ad}.sql','/data/local/tmp/q.sql'); s.sh('chmod 644 /data/local/tmp/q.sql')
        return s.sh(f"run-as {P} sh -c 'sqlite3 databases/ecreader.db < /data/local/tmp/q.sql'").strip()
    def start(s): s.sh(f'am start -n {P}/.MainActivity')
    def stop(s): s.sh(f'am force-stop {P}')
    def home(s): s.sh('input keyevent 3')
    def ip(s): m=re.search(r'inet (\d+\.\d+\.\d+\.\d+)',s.sh('ip -4 addr show wlan0')); return m and m.group(1)
    def ports(s,pkg=P):
        uid=re.search(r'userId=(\d+)|appId=(\d+)',s.sh(f'dumpsys package {pkg}')); uid=uid.group(1) or uid.group(2)
        r=set()
        for f in ('tcp','tcp6'):
            for l in s.sh(f'cat /proc/net/{f}').split('\n')[1:]:
                c=l.split()
                if len(c)>7 and c[3]=='0A' and c[7]==uid: r.add(int(c[1].split(':')[1],16))
        return sorted(r)
    def shot(s,name):
        f=f'/tmp/{name}-{s.ad}'; open(f+'.png','wb').write(s.adb('exec-out','screencap','-p',bin=True))
        subprocess.run(f'convert {f}.png -resize 330x -quality 40 {f}.jpg',shell=True); print(f'RESIM {name}-{s.ad} '+base64.b64encode(open(f+'.jpg','rb').read()).decode(),flush=True)
    def crash(s): return s.adb('logcat','-d','-b','crash')
    def syncscreen(s):
        s.stop(); s.start(); time.sleep(4)
        for _ in range(4):
            s.tap('Diğer'); time.sleep(1)
            if s.has('Eşitleme'): s.tap('Eşitleme'); return
A=Dev('emulator-5554','A'); B=Dev('emulator-5556','B')
def ok(n,c,i=''):
    say(('GECTI ' if c else 'KALDI ')+n,'' if c else i)
    if not c: fails.append(n)
    return c
def wait(f,t=30):
    e=time.time()+t
    while time.time()<e:
        v=f()
        if v: return v
        time.sleep(1)
def both(f): 
    th=[threading.Thread(target=f,args=(d,)) for d in (A,B)]; [t.start() for t in th]; [t.join() for t in th]
def pos(k,p,at): return f"insert or replace into reading_positions values('{k}','pdf:{p}:0.0',{p/100},{at},{p},100);"
def eslestir():
    """Arayuzden eslestirir; iki ekrandaki kodu dondurur."""
    def git(d): d.syncscreen(); d.tap('Cihaz eşleştir')
    both(git)
    an=wait(lambda:next((t.split(': ')[1] for t in A.texts() if t.startswith('Bu cihazın adı')),None)); bn=wait(lambda:next((t.split(': ')[1] for t in B.texts() if t.startswith('Bu cihazın adı')),None))
    say('adlar',an,'|',bn)
    if not ok('A, B\'yi buldu',bool(an and bn and wait(lambda:bn in A.texts(),45)),A.texts()): A.shot('bulunamadi'); return None
    ok('B, A\'yı buldu',bool(wait(lambda:an in B.texts(),30)),B.texts())
    A.shot('1-arama'); A.tap(bn,False)
    kod=lambda d: wait(lambda:next((t for t in d.texts() if re.fullmatch(r'\d{3} \d{3}',t)),None),20)
    ka,kb=kod(A),kod(B); say('kodlar',ka,kb); ok('kodlar aynı',ka and ka==kb,(A.texts(),B.texts())); B.shot('2-kod')
    return ka


import glob
A.adb('root'); B.adb('root'); time.sleep(4)
subprocess.run(['python3','deneme/kitap.py','/tmp/ornek'],check=True)
SECIM=['holmes-1.epub','holmes-2.epub','holmes-3.epub','alice.epub']
for d,apk in ((A,'yeni'),(B,'v013')):
    say(d.ad,'API',d.sh('getprop ro.build.version.sdk').strip(),'IP',wait(d.ip,150),d.adb('install','-r',f'/tmp/{apk}.apk').strip()[-20:]); d.sh('settings put secure immersive_mode_confirmations confirmed'); d.sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
    d.start(); time.sleep(7); d.stop()
    for f in SECIM:
        d.adb('push','/tmp/ornek/ilk/'+f,'/data/local/tmp/k.epub'); d.sh('chmod 644 /data/local/tmp/k.epub'); d.sh(f"run-as {P} sh -c 'mkdir -p no_backup/opened; cp /data/local/tmp/k.epub no_backup/opened/{f}'")
    say(d.sql("insert into folders(treeUri,displayName,addedAt) values('content://io.github.tekno5005.ecreader.opened/tree/opened','Acilan',1);"))
    d.start(); ok(d.ad+' dort kitabi taradi',bool(wait(lambda:d.sql('select count(*) from books where coverState=1;')=='4',60)),d.sql('select fileName,coverState from books;')); time.sleep(3); d.stop()
for d in (A,B):
    for _ in range(2):
        if d.has('Wait'): d.tap('Wait',False); time.sleep(6)
K=dict(l.split('|') for l in A.sql('select fileName,fingerprint from books;').split()); KB=dict(l.split('|') for l in B.sql('select fileName,fingerprint from books;').split()); ok('parmak izleri ayni',K==KB,(K,KB))
S="select fileName,ifnull(series_books.series,'-'),series_books.updatedAt from series_books join books on bookKey=fingerprint order by 1;"
RAF="select name,group_concat(fileName) from shelves left join shelf_books on shelfId=shelves.id left join books on fingerprint=bookKey group by name order by name;"
say('A raf',A.sql(RAF)); say('B raf',B.sql(RAF)); ok('0.1.3 cihazda seri rafi var','Sherlock Holmes' in B.sql(RAF))
t=NOW()-3600_000; h=[K[f] for f in SECIM[:3]]
A.sql("delete from shelves; delete from shelf_books;"+''.join(f"insert into series_books values('{k}','Holmes Paketi',{t});" for k in h)+f"insert or replace into book_marks(bookKey,favorite,toRead,finished,hidden,customSeriesIndex,coverHidden,shelfDecided,updatedAt) values('{h[2]}',0,0,0,0,0.5,0,0,1);"+pos(h[0],10,t))
B.sql("insert into shelves(id,name,createdAt) values(50,'Klasikler',1); insert into shelf_books values(50,'"+K['alice.epub']+"');"+pos(h[1],42,t)); bR=B.sql(RAF)
if not eslestir(): sys.exit('eslesmedi')
both(lambda d:d.tap('Aynı, eşleştir',False)); wait(lambda:B.has('eşleştirildi'),10); PO='select key,page from reading_positions order by 1;'
ok('0.1.4 <-> 0.1.3 konumlar iki yonde gitti',bool(wait(lambda:A.sql(PO)==B.sql(PO)!='' and A.sql(PO).count('|')==2,30)),(A.sql(PO),B.sql(PO))); both(lambda d:d.tap('Tamam',False)); time.sleep(2); say(A.texts()[3:9],B.texts()[3:9])
ok('0.1.3 cihazin raflari ayni',B.sql(RAF)==bR,(bR,B.sql(RAF))); aS=A.sql(S); ok('serim duruyor',aS.count('Holmes Paketi')==3,aS)
ok('0.1.3 cokmedi','Process: '+P not in B.crash(),B.crash()[-1500:])
B.stop(); say(B.adb('install','-r','/tmp/yeni.apk').strip()[-20:]); B.start(); time.sleep(6)
ok('guncellenen cihaza seri geldi',bool(wait(lambda:B.sql(S)==aS,40)),(aS,B.sql(S))); say(B.sql(S)); r=B.sql(RAF); ok('ayni kitaplarin rafi yerini seriye birakti, oteki raf duruyor','Sherlock Holmes' not in r and 'Klasikler|alice.epub' in r,r); ok('sira da geldi',B.sql(f"select customSeriesIndex from book_marks where bookKey='{h[2]}';")=='0.5')
B.stop(); B.start(); time.sleep(4); B.shot('50-gelen-seri'); say(B.texts())
def degis(kim,oteki,sorgu,ne):
    kim.stop(); time.sleep(1); kim.sql(sorgu); kim.start(); ok(ne,bool(wait(lambda:oteki.sql(S)==kim.sql(S),45)),(kim.sql(S),oteki.sql(S))); time.sleep(3)
B.sql("insert into shelves(id,name,createdAt) values(60,'Polisiye',1);"+''.join(f"insert into shelf_books values(60,'{k}');" for k in h))
degis(A,B,f"update series_books set series='Holmes',updatedAt={NOW()} where series='Holmes Paketi';",'ad degisikligi gitti'); r=B.sql(RAF); ok('yalniz seriyi tutan elle acilmis raf ad degisince silinmedi','Polisiye|holmes' in r,r)
degis(B,A,f"update series_books set series=null,updatedAt={NOW()} where bookKey='{h[1]}';",'cikarma gitti')
degis(A,B,f"insert into series_books values('{K['alice.epub']}','Holmes',{NOW()});",'ekleme gitti'); r=B.sql(RAF); ok('eklenen kitap serinin rafina gecti',sorted(next((l for l in r.split() if l.startswith('Polisiye')),'|').split('|')[1].split(','))==['alice.epub','holmes-1.epub','holmes-2.epub','holmes-3.epub'],r)
A.stop(); B.stop(); A.sql(f"update series_books set series='Eski',updatedAt=5 where bookKey='{h[0]}';"); A.start(); B.start(); ok('eski kayit yeniyi ezmedi',bool(wait(lambda:'Eski' not in A.sql(S) and A.sql(S)==B.sql(S),45)),(A.sql(S),B.sql(S)))
degis(B,A,f"update series_books set series=null,updatedAt={NOW()};",'dagitma gitti')
for d in (A,B): ok(d.ad+' cokme yok','Process: '+P not in d.crash(),d.crash()[-2000:])
say('SONUC KALAN:',fails); sys.exit(bool(fails))
