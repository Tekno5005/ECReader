# Alt panel kapandiktan sonra: her adimda resim, pencere sayisi, gunluk. Eski ve yeni surum.
from yardim import *
apk=sys.argv[1]; shutil.copy(f'/tmp/{apk}.apk','/tmp/x.apk'); shutil.copy('/tmp/x.apk','/tmp/yeni.apk'); api=setup(['/tmp/k/alice.epub'])
def pen(): return len(sh(f'dumpsys window windows | grep -E "Window #.*{P}"').splitlines())
def adim(ad): print('ADIM',ad,'pencere',pen(),'menu',menude(),'cubuk',cubuk(),re.findall(r'SECIM *: (.*)',sh('logcat -d -s SECIM'))[-6:]); sh('logcat -c'); cek(ad)
for ne in ('geri','disari'):
    open_book('alice.epub','LIGHT','HORIZONTAL',[],loc(A%2,.3)); xy(540,1100); tap('Görünüm ayarları'); adim(ne+'-1-panel')
    sh('input keyevent 4') if ne=='geri' else sh('input tap 540 420'); time.sleep(3); adim(ne+'-2-kapandi')
    xy(540,1100); adim(ne+'-3-dokun'); xy(540,1100); adim(ne+'-4-dokun')
    p=current(); w=orta(p); press(w); adim(ne+'-5-uzunbas'); press(w); adim(ne+'-6-uzunbas')
end()
