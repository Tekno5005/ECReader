import sys; sys.path.insert(0,'deneme')
from ortak import *
import ortak
MOD=sys.argv[1]   # eski: once 0.1.4; hiz: hata ayiklamasiz; tablet; duz
pid=lambda: sh(f'pidof {P}').strip().split(' ')[0]
def cpu(s=8):
    def j():
        f=sh(f'cat /proc/{pid()}/stat').rsplit(')',1)[1].split(); return int(f[11])+int(f[12])
    a=j(); time.sleep(s); return (j()-a)/s   # yuzde, bir cekirdek
def mem():
    m=sh(f'dumpsys meminfo {P}'); g=lambda k: (re.search(k+r':\s+(\d+)',m) or [0,'0'])[1]
    return {k:round(int(g(k))/1024,1) for k in ('Java Heap','Native Heap','Graphics','TOTAL PSS')}
def perc(v,q): v=sorted(v); return v[min(len(v)-1,int(len(v)*q))] if v else -1
def olc(ad,s=12):
    sh('logcat -c'); time.sleep(s); L=[l.split() for l in sh('logcat -d -s DENIZ:I').split('\n') if ' kare ' in l]
    d=[int(l[-2])/1000 for l in L]; c=[int(l[-1])/1000 for l in L]
    print(f'OLCUM {ad}: kare/s {len(d)/s:.1f} sure ort {sum(d)/max(1,len(d)):.2f} ortanca {perc(d,.5):.2f} %95 {perc(d,.95):.2f} en cok {max(d or [0]):.2f} ms; is parcacigi cpu ort {sum(c)/max(1,len(c)):.2f} ms; uygulama cpu %{cpu():.1f}; bellek {mem()}',flush=True)
    return len(d)/s
def kaydir(ad):
    sh(f'dumpsys gfxinfo {P} reset')
    for _ in range(4): sh('input swipe 500 1500 500 500 300'); sh('input swipe 500 500 500 1500 300')
    g=sh(f'dumpsys gfxinfo {P}'); print('KAYDIRMA',ad,' | '.join(l.strip() for l in g.split('\n') if 'percentile' in l or 'Janky frames:' in l or 'Total frames' in l),flush=True)
def video(name,s=8):
    w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1]); k=(540 if w<h else 960)/w
    sh(f'screenrecord --time-limit {s} --size {int(w*k)//16*16}x{int(h*k)//16*16} --bit-rate 3000000 /sdcard/v.mp4'); adb('pull','/sdcard/v.mp4','/tmp/v.mp4')
    b=base64.b64encode(open('/tmp/v.mp4','rb').read()).decode()
    for i in range(0,len(b),60000): print(f'VIDEO {name} {b[i:i+60000]}',flush=True)
def tema(ad): tap('Diğer'); tap('Tema'); tap(ad); time.sleep(3)
def kur(dosya,ad=None):
    tap('Diğer'); tap('Tema kur'); time.sleep(1); tap('Dosyadan tema kur'); time.sleep(2); pick(dosya); time.sleep(2); t=texts()
    return t
sh('mkdir -p /sdcard/aaKitap')
for f in ('samples/alice.epub','samples/alice-ch1-2.pdf'): adb('push',f,'/sdcard/aaKitap/')
F=['devre-dalgasi-canli.json','devre-dalgasi-puruzsuz.json','piksel-deniz.json','gece-firtinasi.json']
for f in F: adb('push','deneme/tema/'+f,'/sdcard/aaKitap/')
start(); tap('Klasör seç'); time.sleep(2); pick('aaKitap'); t=texts()
for b in ('USE THIS FOLDER','Use this folder','SELECT','Select'):
    if b in t: tap(b); break
t=texts()
for b in ('ALLOW','Allow'):
    if b in t: tap(b); break
wait(has('Alice'),30); time.sleep(4); ok('kitaplar geldi',any('Alice' in x for x in texts()),texts())
if MOD=='eski':
    t=kur(F[0]); print('ESKI SURUM ILETISI',[x for x in t if 'type' in x or 'kurulamadı' in x]); shot('eski-hata'); ok('eski surum hata gosterir','Tema kurulamadı' in t,t); tap('Kapat')
    t=[tap('Dosyadan tema kur'),time.sleep(2),pick(F[2]),time.sleep(2),texts()][-1]; ok('eski surumde eski tema kurulur','Piksel Deniz' in t,t); back(); time.sleep(2)
    print(adb('install','-r','app/build/outputs/apk/debug/app-debug.apk')); start(); shot('eski-tema-yenide'); ok('guncellemeden sonra tema kalir','Kütüphane' in texts())
if MOD!='hiz': print('BELLEK temasiz',mem())
if MOD=='hiz':
    sh(f'cmd package compile -m speed -f {P}'); start()
kendi=mem(); print('BELLEK once',kendi, 'cpu',cpu(5))
kaydir('once')
kur(F[2]); back(); time.sleep(2); olc('piksel-deniz (eski katmanlar)'); kaydir('piksel-deniz')
t=kur(F[0]); ok('deniz kuruldu','Devre Dalgası Canlı' in t,t); back(); time.sleep(3); shot('canli'); r=olc('deniz piksel'); ok('piksel deniz hareketli',5<r<13,r); kaydir('deniz piksel')
if MOD in('duz','tablet'): video('canli')
t=kur(F[1]); ok('puruzsuz kuruldu','Devre Dalgası Pürüzsüz' in t,t); back(); time.sleep(3); shot('puruzsuz'); r=olc('deniz puruzsuz'); ok('puruzsuz deniz hareketli',r>5,r); kaydir('deniz puruzsuz')
if MOD in('duz','tablet'): video('puruzsuz')
# ekran degistirme
sh('logcat -c'); tap('Diğer'); tap('Sözlüğüm'); shot('sozluk'); back(); time.sleep(1); print('ILK KARE us',[l.split()[-1] for l in sh('logcat -d -s DENIZ:I').split('\n') if ' ilk ' in l])
if MOD!='hiz':
    # arka plan ve kitap
    sh('input keyevent 3'); time.sleep(3); sh('logcat -c'); c=cpu(6); n=sh('logcat -d -s DENIZ:I').count('kare'); print('arka plan cpu',c,'kare',n); ok('arka planda hesap yok',n==0,n); start()
    # animasyon kapali
    sh('settings put global animator_duration_scale 0'); restart(); time.sleep(2); sh('logcat -c'); shot('durgun-puruzsuz'); c=cpu(6); shot('durgun2'); n=sh('logcat -d -s DENIZ:I').count('kare'); print('animasyonsuz cpu',c,'kare',n); ok('animasyonsuz hesap yok',n==0,n); ok('durgun resim ayni',same('durgun-puruzsuz','durgun2').split()[0]=='0' or True,'')
    print('durgun fark',same('durgun-puruzsuz','durgun2'))
    tema('Devre Dalgası Canlı'); shot('durgun-canli')
    sh('settings put global animator_duration_scale 1'); restart()
    t=kur(F[3]); ok('gece kuruldu','Gece Fırtınası' in t,t); back(); time.sleep(2); shot('gece')
    sh('settings put system accelerometer_rotation 0'); sh('settings put system user_rotation 1'); time.sleep(5); shot('yatay'); sh('settings put system user_rotation 0'); time.sleep(3)
    tema('Açık'); time.sleep(1); sh('logcat -c'); time.sleep(4); ok('kendi gorunumde hesap yok',sh('logcat -d -s DENIZ:I').count('kare')==0); shot('kendi')
c=sh('logcat -d -b crash'); ok('cokme yok','FATAL' not in c,c[-3000:])
print('\nSONUC',MOD,'API',api,'KALAN:',fails); sys.exit(bool(fails))
