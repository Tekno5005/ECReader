# Uzun kitap: acilis suresi ve cizim maliyeti
from ortak import *
al=[re.sub(r'\s+',' ',p).replace('&','&amp;').replace('<','') for p in alice()]; big=''.join(f'<p>{p}</p>' for p in al*8); epub('/tmp/k/uzun.epub',[big,big[:200000],big[:200000]],'Uzun')
allw=sorted(set(w.lower() for p in al for w in re.findall('[A-Za-z]{4,}',p))); print('bolum',len(big),'kelime',len(allw))
api=setup(['/tmp/k/uzun.epub'])
def total():
    m=re.findall(r'TOPLAM: (\d+) ms',sh('logcat -d -s ECReaderAcilis')); return int(m[0]) if m else None
open_book('uzun.epub','LIGHT','HORIZONTAL',[],t=15)
R={}
for i in range(4):
    for ad,ws in (('0 kelime',[]),('300 kelime',allw[::8][:300]),(f'{len(allw)} kelime',allw)):
        for turn in ('HORIZONTAL','CONTINUOUS'):
            open_book('uzun.epub','LIGHT',turn,ws,t=1); v=wait(total,40); R.setdefault((turn,ad),[]).append(v)
            if len(ws)>300 and i==3:
                p=wait(current,20); t0=time.time(); n=wait(lambda: (lambda k:k if k else None)(ev(p,"(function(){"+DOCS+"var h=DOCS[0][0].defaultView.CSS.highlights.get('ecr-word');return h?h.size:0})()")),40); print(turn,'cizgi sayisi',n)
                print(turn,'maliyet ms [metin, metin uzunlugu, cizim]',ev(p,"(function(){"+DOCS+"var d=DOCS[0][0],a=performance.now(),t=ecrWords.text(d),b=performance.now();var f=[],m,x=/[A-Za-z]{4,}/g;while(m=x.exec(t))f.push(m.index,m.index+m[0].length);var c=performance.now();ecrWords.draw(d,f);return [b-a,t.length,performance.now()-c,f.length/2]})()"))
                if turn=='CONTINUOUS': print('uygulamada arama ms',ev(p,"(function(){"+DOCS+"var t=ecrWords.text(DOCS[0][0]),a=performance.now(),r=EcrNative.savedWordsIn(t);return [performance.now()-a,r.length]})()"))
                time.sleep(6); shot('d-uzun-'+turn)
for k,v in R.items(): print('ACILIS',k,v)
end()
