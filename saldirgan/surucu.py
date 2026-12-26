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
def vocab(uid,w,at,tr='-',dele=0): return f"insert or replace into vocabulary(uid,word,normalized,headword,translation,sentence,bookId,bookTitle,location,createdAt,updatedAt,deleted) values('{uid}','{w}','{w}',null,'{tr}','Cümle {w} ğüşı.',null,'Kitap',null,{at},{at},{dele});"
def note(uid,t,at,dele=0): return f"insert or replace into annotations(uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted) values('{uid}','fp1',1,'pdf:3:0.5',0.3,'Sayfa 3','alinti','{t}',{at},{at},{dele});"
def pos(k,p,at): return f"insert or replace into reading_positions values('{k}','pdf:{p}:0.0',{p/100},{at},{p},100);"
STATE="select 'v',uid,translation,deleted from vocabulary where uid not like 'cok%' union all select 'a',uid,note,deleted from annotations union all select 'p',key,page,updatedAt from reading_positions where key not like 'uri%' order by 1,2;"
def esit(t=30):
    r=wait(lambda:(lambda x,y:x if x==y else None)(A.sql(STATE),B.sql(STATE)),t); return r
bolum=sys.argv[1]
A.adb('root'); B.adb('root'); time.sleep(4)
for d in (A,B):
    say(d.ad,'API',d.sh('getprop ro.build.version.sdk').strip(),'IP',d.ip()); d.sh('settings put secure immersive_mode_confirmations confirmed'); d.sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
for d in (A,B):
    wait(d.ip,150)
    for _ in range(3):
        if d.has('Wait'): d.tap('Wait',False); time.sleep(8)
say('ping',A.sh(f'ping -c 3 -W 2 {B.ip()}').strip()[-160:])

if bolum=='ek':   # 0.1.2 kurulu: kullanıcı verisi yazılır, sonra üstüne yeni sürüm kurulur
    for d in (A,B): d.start(); time.sleep(8); d.stop(); say(d.sql(vocab('g1'+d.ad,'guncelleme',5000)+note('g2'+d.ad,'eski not',5000)+pos('g3'+d.ad,7,5000)),d.sql('pragma user_version;'))
    sys.exit(0)
for d in (A,B):
    d.start(); time.sleep(8); d.stop(); x=d.sql(STATE); ok(d.ad+' 0.1.2 verisi güncellemede korundu',all(k+d.ad in x for k in ('g1','g2','g3')),x); say(d.ad,'sema',d.sql('pragma user_version;'))
A.syncscreen(); A.tap('Cihaz eşleştir'); time.sleep(5); ok('A güncellemeden sonra yeniden başlat diyor',A.has('yeniden başlatın'),A.texts()[:2]); A.shot('0-izin'); A.stop()
A.adb('reboot'); time.sleep(20); A.adb('wait-for-device',t=200)
ok('A yeniden başladı',bool(wait(lambda:A.sh('getprop sys.boot_completed').strip()=='1',200))); time.sleep(15); A.adb('root'); time.sleep(5); say('A IP',wait(A.ip,150)); A.sh('input keyevent 82')
for _ in range(3):
    if A.has('Wait'): A.tap('Wait',False); time.sleep(8)
A.syncscreen(); A.tap('Cihaz eşleştir'); ok('A yeniden başlayınca ağ çalışıyor',bool(wait(lambda:A.has('Bu cihazın adı'),30)),A.texts()[:3]); A.stop()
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

if bolum=='esitle':
    both(lambda d:d.start()); time.sleep(8)
    t=NOW()-3600_000
    A.stop(); B.stop()
    say(A.sql(vocab('w1','yalnizA',t)+vocab('s1','ortak',t+5000,'yeni')+note('n1','silinen',t+9000,1)+note('n2','A eski',t)+pos('fp1',10,t)+pos('uri:x',3,t)))
    say(B.sql(vocab('w2','yalnizB',t)+vocab('s1','ortak',t,'eski')+note('n1','silinen',t)+note('n2','B yeni',t+7000)+pos('fp1',42,t+1000)))
    # ret
    if eslestir():
        A.tap('Aynı, eşleştir',False); time.sleep(1); ok('A bekliyor',A.has('bekleniyor'),A.texts()); ok('tek onayla kayıt yok','[]' in A.sh(f'run-as {P} cat no_backup/paired_devices.json') or 'No such' in A.sh(f'run-as {P} cat no_backup/paired_devices.json'))
        B.tap('Farklı',False); time.sleep(2)
        ok('ret A',A.has('onaylanmadı'),A.texts()); ok('ret B',B.has('Eşleştirilmedi'),B.texts()); B.shot('3-ret')
        ok('ret sonrası eşitleme yok',A.sql(STATE)!=B.sql(STATE))
        ok('ret sonrası dinleyen yalnız eşleştirme',len(B.ports())==1,B.ports())
    if eslestir():
        both(lambda d:d.tap('Aynı, eşleştir',False))
        ok('eşleşti A',bool(wait(lambda:A.has('eşleştirildi'),10)),A.texts()); ok('eşleşti B',bool(wait(lambda:B.has('eşleştirildi'),10)),B.texts()); A.shot('4-eslesti')
        r=esit(); say('durum\n'+str(r)); ok('ilk eşitleme',bool(r),(A.sql(STATE),B.sql(STATE)))
        r=r or ''
        exp=['v|w1|-|0','v|w2|-|0','v|s1|yeni|0','a|n1|silinen|1','a|n2|B yeni|0','p|fp1|42|']
        ok('birleşme kuralları',all(e in r for e in exp),r); ok('uri anahtarı gitmedi','uri:x' not in B.sql(STATE)) if False else None
        both(lambda d:d.tap('Tamam',False)); time.sleep(3); A.shot('5-ekran'); B.shot('5-ekran'); say(A.texts())
    else: sys.exit('eşleşmedi, sonrası anlamsız')
    say('uri B:',B.sql("select count(*) from reading_positions where key like 'uri%';"))
    # B kapali iken degisti, acilinca kendiliginden
    B.stop(); time.sleep(2); B.sql(vocab('w3','kapaliyken',NOW())); time.sleep(8); say('A görünürlük',[x for x in A.texts() if 'Ağda' in x or 'ağda' in x])
    s=time.time(); B.start(); ok('açılınca eşitlendi',bool(wait(lambda:'w3' in A.sql(STATE),40)),A.sql(STATE)); say('süre',round(time.time()-s,1))
    # ikisi acikken A'da degisiklik, A arka plana
    time.sleep(5); A.sql(vocab('w3','kapaliyken',NOW(),'-',1)+note('n3','arka plan',NOW())); A.home()
    ok('arka plana geçerken gönderildi (silme dahil)',bool(wait(lambda:'n3' in B.sql(STATE) and 'v|w3|-|1' in B.sql(STATE),20)),B.sql(STATE))
    time.sleep(12); ok('arka planda dinlemiyor',A.ports()==[],A.ports())
    # Simdi esitle dugmesi
    A.syncscreen(); wait(lambda:A.has('Ağda görünüyor')); B.sql(vocab('w4','dugme',NOW())); A.tap('Şimdi eşitle'); ok('düğmeyle',bool(wait(lambda:'w4' in A.sql(STATE),15)),A.texts())
    # saat farki
    A.sh('settings put global auto_time 0'); A.sh('date $(date -d @$(($(date +%s)+7200)) +%m%d%H%M%Y.%S)'); A.sql(vocab('w5','saat',NOW()+7200_000)); say('A saat',A.sh('date').strip(),'B',B.sh('date').strip())
    A.tap('Şimdi eşitle'); ok('saat farkı iletisi',bool(wait(lambda:A.has('saati farklı') or (A.tap('Şimdi eşitle',False) and time.sleep(4)),30)),A.texts()); ok('saat farkında birleştirme yok','w5' not in B.sql(STATE)); A.shot('6-saat')
    A.sql("delete from vocabulary where uid='w5';"); A.sh('date $(date -d @$(($(date +%s)-7200)) +%m%d%H%M%Y.%S)'); A.sh('settings put global auto_time 1')
    # yarida kopma
    A.stop(); B.stop(); q='begin;'+''.join(vocab(f'cok{i}',f'kelime{i}',t,'uzun anlam '*12) for i in range(20000))+'commit;'; A.sql(q); say('A çok',A.sql("select count(*) from vocabulary where uid like 'cok%';"))
    n=lambda:int(B.sql("select count(*) from vocabulary where uid like 'cok%';") or 0)
    B.syncscreen(); yarim=[]
    for g in (1.0,1.6,2.2,2.8,3.4,4.5,6):
        A.start(); time.sleep(g); A.stop(); time.sleep(3); yarim.append((g,n(),[x for x in B.texts() if 'kesildi' in x or 'bağlanılamadı' in x or 'alındı' in x])); 
        if yarim[-1][1]: break
    say('kopma',yarim); ok('yarım veri birleşmedi',all(x[1] in (0,20000) for x in yarim),yarim); B.shot('7-kopma')
    s=time.time(); say('yığın sınırı',[(d.ad,d.sh('getprop dalvik.vm.heapgrowthlimit').strip(),d.sh('getprop dalvik.vm.heapsize').strip()) for d in (A,B)]); tepe={}
    def olc(d):
        while time.time()-s<45:
            m=re.search(r'Dalvik Heap(?:\s+\d+){4,}',d.sh(f'dumpsys meminfo {P}')); v=[int(x) for x in m.group(0).split()[2:]] if m else [0]; tepe[d.ad]=max(tepe.get(d.ad,(0,)),(v[-2] if len(v)>1 else 0,v)); time.sleep(.3)
    olcer=[threading.Thread(target=olc,args=(d,)) for d in (A,B)]; A.start(); [t_.start() for t_ in olcer]; ok('sonra tamamlandı',bool(wait(lambda:n()==20000,60)),(n(),B.texts())); say('20000 kelime süresi',round(time.time()-s,1)); [t_.join() for t_ in olcer]; say('yığın KB',tepe)
    A.stop(); B.stop(); both(lambda d:d.sql("delete from vocabulary where uid like 'cok%';"))
    # wifi kapat/ac (yeni surum emulatoru koprude geri baglanamiyor; eski olan A baglanir)
    B.syncscreen(); A.syncscreen(); wait(lambda:B.has('Ağda görünüyor')); A.sh('svc wifi disable'); time.sleep(5); A.sql(vocab('w6','wifi',NOW())); B.tap('Şimdi eşitle'); time.sleep(8); say('A wifi kapalı, B:',B.texts()[4:8]); B.shot('8-wifi')
    A.sh('svc wifi enable'); s=time.time(); say('A yeni IP',wait(A.ip,150),round(time.time()-s)); s=time.time()
    kendi=wait(lambda:'w6' in B.sql(STATE),60); say('Wi-Fi dönünce kendiliğinden',bool(kendi),round(time.time()-s)); say('A',A.texts()[3:8]); say('B',B.texts()[3:8])
    if not kendi: A.tap('Şimdi eşitle')
    ok('Wi-Fi dönünce',bool(wait(lambda:'w6' in B.sql(STATE),20)),(A.texts()[3:8],B.texts()[3:8]))
    # kaldirma
    B.tap('Kaldır'); time.sleep(1); B.shot('9-kaldir'); [B.sh(f'input tap {x} {y}') for x,y in []]
    for n_ in B.dump().iter():
        if n_.get('text')=='Kaldır': son=n_
    x1,y1,x2,y2=map(int,re.findall(r'\d+',son.get('bounds'))); B.sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(3)
    say('B kaldırdı',B.texts()[2:7]); B.sql(vocab('w7','gizli',NOW())); A.tap('Şimdi eşitle'); time.sleep(8); say('A sonra',A.texts()[3:9]); ok('kaldırılınca eşitlenmiyor','w7' not in A.sql(STATE)); ok('kaldırılınca dinlemiyor',B.ports()==[],B.ports()); A.shot('10-kaldirilmis')

if bolum=='saldiri':
    atk=lambda m,p,t=20:(A.adb('logcat','-c'),A.sh(f'am start -n test.saldirgan/.Attack --es mode {m} --es host {B.ip()} --ei port {p}'),wait(lambda:next((l.split('SALDIRI')[1] for l in A.adb('logcat','-d','-s','SALDIRI').split('\n') if f'{m} ->' in l),None),t))[2]
    if eslestir():
        both(lambda d:d.tap('Aynı, eşleştir',False)); wait(lambda:B.has('eşleştirildi'),10); time.sleep(6); both(lambda d:d.tap('Tamam',False))
    A.stop(); B.syncscreen(); time.sleep(4); p=B.ports(); say('B eşitleme kapısı',p); once=B.sh(f'run-as {P} cat no_backup/paired_devices.json')
    for m in ('plain','nocert','sync'):
        r=atk(m,p[0]); ok(f'eşitleme kapısı: {m} reddedildi',r and 'KABUL' not in r and (m!='plain' or 'HATA' in r or 'bayt=' in r),r); say(r)
    time.sleep(2); ok('saldırı ekranda iz bırakmadı',not any('kesildi' in x for x in B.texts()),B.texts())
    r=B.sh(f'toybox nc -w 3 127.0.0.1 {p[0]} < /dev/null; echo son=$?'); say('loopback',r)
    B.tap('Cihaz eşleştir'); time.sleep(4); p2=[x for x in B.ports() if x not in p]; say('eşleştirme kapısı',p2)
    for m in ('plain','nocert','pairbad'):
        r=atk(m,p2[0]); say(r); ok(f'eşleştirme kapısı: {m} reddedildi',r and 'KABUL' not in r,r)
    ok('bozuk eşleştirme ekrana gelmedi',B.has('aranıyor') or B.has('Aranıyor'),B.texts())
    A.adb('logcat','-c'); A.sh(f'am start -n test.saldirgan/.Attack --es mode pair --es host {B.ip()} --ei port {p2[0]}'); time.sleep(5)
    say('sahte istek',B.texts()); B.shot('11-sahte'); ok('sahte istek onaysız kaydedilmedi',B.sh(f'run-as {P} cat no_backup/paired_devices.json')==once)
    B.home(); time.sleep(4); say(A.adb('logcat','-d','-s','SALDIRI')[-300:]); ok('ekran kapanınca kapı kapandı',not [x for x in B.ports() if x in p2],B.ports()); ok('kayıt değişmedi',B.sh(f'run-as {P} cat no_backup/paired_devices.json')==once)
    A.start(); B.start(); time.sleep(6); B.sql(vocab('w9','sonra',NOW())); B.home(); ok('saldırıdan sonra gerçek cihaz eşitleniyor',bool(wait(lambda:'w9' in A.sql(STATE),25)),A.sql(STATE))
    # sizinti
    hits={}
    def tcp(p):
        s=socket.socket(); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('0.0.0.0',p)); s.listen(20)
        while True: c,_=s.accept(); hits[p]=hits.get(p,0)+1; c.close()
    def udp(p):
        s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); s.bind(('0.0.0.0',p))
        while True: s.recvfrom(2000); hits['udp%d'%p]=hits.get('udp%d'%p,0)+1
    for p in range(9001,9013): threading.Thread(target=tcp,args=(p,),daemon=True).start()
    for p in (9010,9014,9015): threading.Thread(target=udp,args=(p,),daemon=True).start()
    for d in (A,B):
        say(d.ad,'WebView',re.findall(r'com.google.android.webview, [\d.]+|com.android.webview, [\d.]+',d.sh('dumpsys webviewupdate'))[:1]); hits.clear(); d.stop(); d.sh('am start -n test.saldirgan/.OpenWeb'); time.sleep(15); say(d.ad,'DENETIM (engelsiz)',dict(hits),[t for t in d.texts() if 'betik' in t]); ok(d.ad+' denetim: dinleyici görüyor',len(hits)>=6,hits)
        d.sh('am force-stop test.saldirgan'); time.sleep(2); hits.clear(); d.sh('am start -n test.saldirgan/.SendBook --es id e'); time.sleep(20); say(d.ad,'KITAP',dict(hits),[t for t in d.texts() if 'betik' in t or 'Sizinti' in t]); d.shot('12-kitap'); ok(d.ad+' kitap betiği çalışmadı',not d.has('betik var') and 'Refused to' in d.adb('logcat','-d','-s','chromium'),d.texts()); ok(d.ad+' kitap dışarı bağlanmadı',not hits,dict(hits))
        q="select locator from reading_positions where locator like '%xhtml%' order by updatedAt desc limit 1;"
        for _ in range(3): d.sh('input swipe 900 1700 100 1700 150'); time.sleep(2)
        time.sleep(2); l=d.sql(q); say(l[:200]); ok(d.ad+' sayfa çevrildi','b.xhtml' in l,l); d.sh('input tap 540 1100'); time.sleep(3); ok(d.ad+' dokunuş menüyü açıyor (Readium betiği çalışıyor)',d.has('Sayfa '),d.texts()[:3]+d.texts()[-6:]); d.shot('14-sayfa')
        ilk=d.sql(q); d.stop(); d.start(); time.sleep(5); d.tap('Sizinti'); time.sleep(10); d.shot('15-yeniden'); d.sh('input tap 540 1100'); time.sleep(3); t=[x for x in d.texts() if x.startswith('Sayfa ')]; ok(d.ad+' yeniden açınca kaldığı yer',ilk and re.search('progression":([0-9.]{5})',ilk).group(1)==re.search('progression":([0-9.]{5})',d.sql(q)).group(1),(ilk,d.sql(q),t)); say(t); d.shot('16-menu')
        say(d.ad,'KONSOL',[l[-260:] for l in d.adb('logcat','-d','-s','chromium').split('\n') if 'CONSOLE' in l][-8:])
if bolum=='sabit':
    for d in (A,B):
        d.sh('settings put system accelerometer_rotation 0'); d.sh('settings put system user_rotation 0')
        d.sh('am start -n test.saldirgan/.SendBook --es id f'); time.sleep(20); h=lambda:[t for t in d.texts() if t.startswith(('Sabit','betik'))]; say(d.ad,h())
        for g in ('swipe 900 1100 100 1100 150','swipe 900 1100 100 1100 500','swipe 1000 1900 100 1900 300','tap 1050 1100','swipe 100 1100 900 1100 300'): d.sh('input '+g); time.sleep(3); say(d.ad,g,h())
        d.shot('f3')
if bolum=='eski':
    # Eski Android'in sanal Wi-Fi'i NAT arkasinda: bulma denenemez, ama disari baglanabilir (TLS 1.2 + Keystore).
    B.syncscreen(); B.tap('Cihaz eşleştir'); time.sleep(4); p=B.ports(); say('kapı',p)
    A.adb('logcat','-c'); A.sh(f'am start -n test.saldirgan/.Attack --es mode pair --es host {B.ip()} --ei port {p[0]}'); time.sleep(6)
    l=A.adb('logcat','-d','-s','SALDIRI'); say(l[-300:]); say(B.texts()); k=re.search(r'kod (\d{6})',l); ok('eski Android ile kod aynı',k and k.group(1)[:3]+' '+k.group(1)[3:] in B.texts())
    A.syncscreen(); A.tap('Cihaz eşleştir'); ok('eski Android ekran açılıyor, adını duyuruyor',bool(wait(lambda:A.has('Bu cihazın adı'),20)),A.texts()); A.shot('eski')
for d in (A,B):
    c=d.crash(); ok(d.ad+' çökme yok',P not in c,c[-3000:])
say('KALANLAR',fails); sys.exit(bool(fails))
