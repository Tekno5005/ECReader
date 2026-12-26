# Raflar + istatistik + tema; tema yokken main ile piksel farki
import zipfile, io, time as _t, datetime
src=open('deneme/tema.py').read().split("sh('mkdir -p /sdcard/aaKitap')")[0]
exec(src)
DB='ecreader.db'
def epub(n):
    out=f'/tmp/deniz{n}.epub'; zi=zipfile.ZipFile('samples/alice.epub'); zo=zipfile.ZipFile(out,'w')
    for i in zi.infolist():
        b=zi.read(i)
        if i.filename.endswith('.opf'):
            b=b.decode().replace("Alice's Adventures in Wonderland",f'Deniz {n}').replace('</metadata>',f'<meta property="belongs-to-collection" id="c">Deniz Serisi</meta><meta refines="#c" property="collection-type">series</meta><meta refines="#c" property="group-position">{n}</meta></metadata>',1).encode()
        if i.filename.endswith('_cover.jpg'):
            open('/tmp/c.jpg','wb').write(b); subprocess.run(f'convert /tmp/c.jpg -modulate 100,100,{100+n*40} /tmp/c2.jpg',shell=True); b=open('/tmp/c2.jpg','rb').read()
        zo.writestr(i,b)
    zo.close(); return out
sh('mkdir -p /sdcard/aaKitap')
for n in (1,2,3,4): adb('push',epub(n),'/sdcard/aaKitap/')
adb('push','samples/alice.epub','/sdcard/aaKitap/'); adb('push','deneme/tema/piksel.json','/sdcard/aaKitap/')
def saat():
    sh('settings put global sysui_demo_allowed 1')
    for c in ('enter','clock -e hhmm 1000','notifications -e visible false','battery -e level 100 -e plugged false','network -e wifi show -e level 4 -e mobile hide'): sh('am broadcast -a com.android.systemui.demo -e command '+c)
def govde(a,b):
    H=int(re.search(r'x(\d+)',sh('wm size')).group(1))
    for x in (a,b): subprocess.run(f'convert /tmp/{x}.png -crop x{H-160}+0+160 +repage /tmp/{x}-g.png',shell=True)
    return same(a+'-g',b+'-g')
def menu(m): tap('Diğer'); return tap(m)
def ekranlar(t):
    time.sleep(2); shot(t+'-1liste')
    tap('Izgara görünümü'); time.sleep(2); shot(t+'-2izgara'); tap('Liste görünümü')
    tap('Deniz Serisi'); time.sleep(2); shot(t+'-3raf')
    tap('Rafı düzenle'); time.sleep(2); sh('input keyevent 111') ; time.sleep(1); shot(t+'-4duzenle'); 
    if 'Raf adı' in texts(): tap('Vazgeç')
    if 'Kütüphane' not in texts(): back()
    menu('Okuma istatistikleri'); time.sleep(2); shot(t+'-5istatistik'); print([x for x in texts()][:14]); sh('input swipe 540 1700 540 500 500'); time.sleep(3); shot(t+'-6istatistik-alt'); back()
    for i,m in enumerate(('Sözlüğüm','Eklentiler','Eşitleme')): menu(m); time.sleep(1); shot(f'{t}-{7+i}{("sozluk","eklenti","esitleme")[i]}'); back()
    ok(t+' kutuphaneye donus','Kütüphane' in texts(),texts())
start(); tap('Klasör seç'); time.sleep(2); pick('aaKitap'); t=texts()
for b in ('USE THIS FOLDER','Use this folder','SELECT','Select'):
    if b in t: tap(b); break
t=texts()
for b in ('ALLOW','Allow'):
    if b in t: tap(b); break
ok('raf kendiliginden',bool(wait(has('Deniz Serisi'),40)),texts())
if fails: shot('x'); print(sh('logcat -d -b crash')[-2000:]); sys.exit(1)
time.sleep(4)
# istatistik kayitlari
sh(f'am force-stop {P}'); time.sleep(1)
for s in ('','-wal','-shm'):
    d=adb('exec-out',f'run-as {P} cat databases/{DB}{s}',bin=True)
    if os.path.exists('/tmp/s.db'+s): os.remove('/tmp/s.db'+s)
    if d and b'No such file' not in d[:200]: open('/tmp/s.db'+s,'wb').write(d)
if os.path.exists('/tmp/s.db-shm'): os.remove('/tmp/s.db-shm')
c=sqlite3.connect('/tmp/s.db'); bugun=int(sh('date +%s'))//86400
for i in range(80):
    if i%6!=4: c.execute('insert or replace into reading_days values (?,?)',(bugun-i,((i*17)%75)*60000))
c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
adb('push','/tmp/s.db','/data/local/tmp/s.db'); sh('chmod 644 /data/local/tmp/s.db'); print(sh(f'run-as {P} rm -f databases/{DB}-wal databases/{DB}-shm; run-as {P} cp /data/local/tmp/s.db databases/{DB}'))
saat(); restart(); ekranlar('A')
print(adb('install','-r','app/build/outputs/apk/debug/app-debug.apk')); saat(); start(); ekranlar('B')
for n in ('1liste','2izgara','3raf','4duzenle','5istatistik','6istatistik-alt','7sozluk','8eklenti','9esitleme'):
    r=govde('A-'+n,'B-'+n); print('fark main-dal',n,r); ok('ayni '+n,r.split()[0] in ('0','0e+00'),r)
# tema
menu('Tema kur'); tap('Dosyadan tema kur'); time.sleep(2); pick('piksel.json'); time.sleep(2); ok('kuruldu','Piksel Deniz' in texts(),texts()); back()
ekranlar('C')
tap('Diğer'); shot('C-menu'); back()
menu('Yeni raf'); time.sleep(1); shot('C-yeniraf'); 
if 'Kütüphane' not in texts(): back()
if 'Kütüphane' not in texts(): back()
menu('Eşitleme'); tap('Cihaz eşleştir'); time.sleep(3); shot('C-eslestir'); print(texts()[:12]); back(); back()
r=rate(5); print('kare/s',r); ok('sahne hareketli',5<r<20,r)
menu('Okuma istatistikleri'); r=rate(5); print('kare/s istatistik',r); back()
# kendi gorunume donus
menu('Tema'); tap('Sistem'); time.sleep(2); restart(); time.sleep(2); shot('D-1liste'); r=govde('A-1liste','D-1liste'); print('donus farki',r); ok('donuste ayni',r.split()[0] in ('0','0e+00'),r)
c=sh('logcat -d -b crash'); ok('cokme yok','FATAL' not in c,c[-3000:])
print('\nSONUC RAF API',api,'KALAN:',fails); sys.exit(bool(fails))
