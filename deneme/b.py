# Secim cubugunun yeri
from ortak import *
import shutil; shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); api=setup(['/tmp/k/alice.epub'])
DP=int(re.findall(r'\d+',sh('wm density'))[-1])/160
def dene(ad,w,cek=True):
    W,H=ekran(); p=current(); sh('logcat -c'); press(w); s=selected(p); b=bar()
    if cek: shot('b-'+ad)
    if not s or not b: ok(ad,False,(w,s,b)); print(sh('logcat -d -s CUBUK')[-3500:]); return
    t,(l,tp,r,bt)=s; ust=b[3]<=tp+2; gap=(tp-b[3]) if ust else (b[1]-bt)
    print(f'  {ad}: secim={t!r} {l,tp,r,bt} cubuk={b} {"ustte" if ust else "altta"} aralik={gap/DP:.0f}dp ortalama farki={((b[0]+b[2])-(l+r))/2/DP:.0f}dp')
    ok(ad,(b[3]<=tp+2 or b[1]>=bt+32*DP) and gap/DP<60 and b[0]>=0 and b[2]<=W and b[1]>=0 and b[3]<=H,(s,b)) or print(sh('logcat -d -s CUBUK')[-3500:]); return s,b,ust
def kapat(): sh('input keyevent 4'); time.sleep(1)
def yerler(ad,sade=False):
    W,H=ekran(); p=current(); v=visible(p); print(ad,len(v),p['d'])
    v=[x for x in v if x[2]>60]
    M=min(v,key=lambda x:abs(x[2]-H/2)+abs(x[1]+x[3]/2-W/2)); T=min(v,key=lambda x:(x[2],x[1])); B=max(v,key=lambda x:(x[2],x[1]))
    r=dene(ad+'-orta',M); r and ok(ad+' orta: ustte',r[2]); kapat(); r=dene(ad+'-ust',T); kapat()
    r=dene(ad+'-alt',B); r and ok(ad+' alt: ustte',r[2]); kapat()
    if not sade:
        mid=[x for x in v if H*.3<x[2]<H*.7]; dene(ad+'-sol',min(mid,key=lambda x:x[1])); kapat(); dene(ad+'-sag',max(mid,key=lambda x:x[1]+x[3])); kapat()
if api<30:
    # Eski WebView: CDP metin yeri yine okunur
    pass
for turn in ('HORIZONTAL','VERTICAL','CONTINUOUS'):
    open_book('alice.epub','LIGHT',turn,['Rabbit'],loc(A%2,0.3)); yerler(turn,sade=turn=='VERTICAL')
print('\n# kaydirma ve tutamac (devamli)')
p=current(); v=visible(p); M=min(v,key=lambda x:abs(x[2]-H*.6)); r=dene('kaydirma-once',M,False)
if r:
    s,b,_=r; pr=subprocess.Popen(['adb','shell',f'input swipe {W//2} {int(H*.8)} {W//2} {int(H*.6)} 2500']); time.sleep(1.2); shot('b-kaydirirken'); pr.wait(); time.sleep(1.5)
    s2=selected(p); b2=bar(); shot('b-kaydirma-sonra'); print(s2,b2); ok('kaydirmadan sonra cubuk secimle gitti',s2 and b2 and s2[1][1]<s[1][1]-100 and 0<=s2[1][1]-b2[3]<60*DP,(s,s2,b,b2))
    l,tp,r_,bt=s2[1]; hy=bt+int(10*DP)
    pr=subprocess.Popen(['adb','shell',f'input swipe {r_+int(6*DP)} {hy} {min(W-60,r_+260)} {hy+220} 2500']); time.sleep(1.5); shot('b-tutamac-suruklenirken'); pr.wait(); time.sleep(1.5); s3=selected(p); b3=bar(); shot('b-tutamac-sonra'); print(s3,b3); ok('tutamac sonrasi cubuk secimin yaninda',s3 and b3 and len(s3[0])>len(s2[0]) and (b3[3]<=s3[1][1]+2),(s2,s3,b3)); kapat()
print('\n# secili kelime ekrandan cikinca'); 
open_book('alice.epub','LIGHT','CONTINUOUS',['Rabbit'],loc(A%2,0.3)); p=current(); M=min(visible(p),key=lambda x:abs(x[2]-H*.3)); press(M); sh(f'input swipe {W//2} {int(H*.85)} {W//2} {int(H*.2)} 900'); time.sleep(2); print(selected(p),bar()); ok('secim ekranda degilken cubuk yok',bar() is None); kapat()
if api>=30:
    print('\n# Fold acik, yatay'); 
    size(1812,2176,420); open_book('alice.epub','LIGHT','HORIZONTAL',['Rabbit'],loc(A%2,0.3)); yerler('fold',True)
    size(2340,1080,440); open_book('alice.epub','LIGHT','HORIZONTAL',['Rabbit'],loc(A%2,0.3)); yerler('yatay',True); size(0,0,0)
end()
