# Dosyayi baska uygulamadan acma, sistem dosya seciciyle klasor ekleme ve tema kurma
from yardim import *
import dosyalar; dosyalar.uret()
api=setup(['/tmp/k/alice.epub']); sh('mkdir -p /sdcard/Documents/Kitaplar'); [adb('push',f'/tmp/k/{f}','/sdcard/Documents/Kitaplar/') for f in ('metin.txt','belge.docx','alice.pdf')]
adb('push','deneme/tema/ai1.json','/sdcard/Download/sakura.json'); [adb('push',f'/tmp/k/{f}',f'/sdcard/Download/dis-{f}') for f in ('roman.fb2','belge.docx','alice.epub')]
print(sh('content call --uri content://media/ --method scan_volume --arg external_primary')[:200]); [sh(f'am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///storage/emulated/0/Download/dis-{f}') for f in ('roman.fb2','belge.docx','alice.epub')]; time.sleep(5)
q=sh('content query --uri content://media/external/file --projection _id:_data'); 
MIME={'dis-roman.fb2':'application/x-fictionbook+xml','dis-belge.docx':'application/vnd.openxmlformats-officedocument.wordprocessingml.document','dis-alice.epub':'application/epub+zip'}
for f,m in MIME.items():
    i=re.search(r'_id=(\d+), _data=\S*'+re.escape(f),q); print('\n#',f,i and i.group(1))
    if not ok(f+' medyada',bool(i),q[-600:]): continue
    stop(); n=db('select count(*) from books')[0][0]; print(sh(f"su 2000 am start -W --grant-read-uri-permission -a android.intent.action.VIEW -t '{m}' -d content://media/external/file/{i.group(1)} {P}").strip()[-300:]); time.sleep(10); cek('dis-'+f); p=wait(current,10); print(texts()[:6]); ok(f+' disaridan acildi',bool(p),texts()); print(n,db('select fileName from books'))
print('\n# klasor ekleme'); stop(); start(5); xy(840,2080 if api<30 else 2150); time.sleep(4); cek('secici'); print(texts()[:40])
if not nodes('Kitaplar'):
    tap('Show roots') if nodes('Show roots') else None; print(texts()[:30]); x=next((x for x in ('sdk_gphone','Android SDK','Documents') if nodes(x)),None); tap(x) if x else None; time.sleep(2)
if not nodes('Kitaplar') and nodes('Documents'): tap('Documents',True); time.sleep(2)
tap('Kitaplar'); time.sleep(2); cek('secici-2'); print(texts()); t=next((x for x in ('Use this folder','USE THIS FOLDER','Allow access to') if nodes(x)),None); tap(t) if t else None; time.sleep(2); a=next((x for x in ('Allow','ALLOW') if nodes(x,True)),None); tap(a,True) if a else None
ok('klasordeki 3 dosya tarandi',bool(wait(lambda:db("select count(*) from books where documentUri like '%externalstorage%'")[0][0]==3,40)),db('select fileName,documentUri from books')); start(3); cek('klasor-sonra')
print('\n# tema kurma'); tap('Ayarlar',True); sh('input swipe 500 1700 500 900 300'); time.sleep(1); tap('Tema kur',True); tap('Dosyadan tema kur'); time.sleep(4); print(texts()[:30])
if not nodes('sakura'):
    tap('Show roots') if nodes('Show roots') else None; time.sleep(1); tap('Downloads'); time.sleep(3)
tap('sakura'); time.sleep(5); t=texts(); cek('tema-kuruldu'); ok('tema dosyadan kuruldu',any('Sakura' in x for x in t),t)
end()
