# Cok vurgulu bolum: acilis suresi ve cizilen vurgu sayisi
from yardim import *
P_=alice(); uzun=(P_*12)[:4000]; kisa=P_[:140]
for ad,ps in (('kisa',kisa),('uzun',uzun)): epub(f'/tmp/k/{ad}.epub',[''.join(f'<p>{x}</p>' for x in ps)],ad); print(ad,sum(map(len,ps)),'harf')
api=setup(['/tmp/k/kisa.epub','/tmp/k/uzun.epub'])
def ekle(ps,n):
    def f(c,key):
        c.execute('delete from annotations'); T=''.join(ps); s=len(T)//(n+1) if n else 1
        for i in range(n):
            a=i*s+20; c.execute("insert into annotations(uid,bookKey,kind,locator,progress,label,quote,note,createdAt,updatedAt,deleted) values(?,?,?,?,0.1,'x',?,null,5,5,0)",(f'u{i}',key,2+i%4,json.dumps({**loc('c0.xhtml',a/len(T)),'text':{'before':T[max(0,a-200):a],'highlight':T[a:a+40],'after':T[a+40:a+240]}}),T[a:a+40]))
    return f
SAY={'CONTINUOUS':"(function(){"+DOCS+"var n=0;DOCS.forEach(d=>[2,3,4,5].forEach(k=>{var h=d[0].defaultView.CSS.highlights.get('ecr-mark-'+k);if(h)n+=h.size}));return n})()",'HORIZONTAL':"document.querySelectorAll('[data-group=highlights] > div, #highlights > div').length||[...document.querySelectorAll('div')].filter(d=>/r2-highlight/.test(d.className)).length"}
for ad,ps in (('kisa',kisa),('uzun',uzun)):
    for turn in ('HORIZONTAL','CONTINUOUS'):
        for n in (0,300):
            t0=[]
            for k in range(3):
                open_book(ad+'.epub','LIGHT',turn,[],loc('c0.xhtml',0.0),more=ekle(ps,n),t=1); s=wait(lambda: (lambda p: p and ev(p,SAY[turn]) or None)(current()) if n else sh('logcat -d -s ECReaderAcilis').count('ilk sayfa'),40); time.sleep(3)
                l=re.findall(r'(\d+) ms',sh('logcat -d -s ECReaderAcilis')); t0.append(l[-1] if l else '?')
            p=current(); s=ev(p,SAY[turn]) if p else None; print(ad,turn,n,'vurgu: acilis',t0,'cizilen',s)
            if n and turn=='CONTINUOUS': ok(f'{ad} {turn} hepsi cizildi',s and s>=n*.95,s); print('  highlight ms',ev(p,"(function(){return performance.now()})()"))
            if n: cek(f'{ad}-{turn}')
print(sh('logcat -d -s ECReaderAcilis')[-800:]); end()
