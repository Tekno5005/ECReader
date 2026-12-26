# EPUB: temalar, eslesme, ekleme, silme, not, komsu bolum, yerlesim
from ortak import *
import shutil; shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); epub('/tmp/k/tur.epub',[TR],'Turkce')
api=setup(['/tmp/k/alice.epub','/tmp/k/tur.epub'])
V=['Rabbit','curious','sister','book','very tired','conversations','daisies','pictures']
VAR=api>=30
print('\n# temalar, uc gorunum')
for turn in ('HORIZONTAL','VERTICAL','CONTINUOUS'):
    for theme in ('LIGHT','NIGHT','SEPIA') if turn=='HORIZONTAL' or api==35 and turn=='CONTINUOUS' else ('LIGHT',):
        open_book('alice.epub',theme,turn,V,loc(A%1)); shot(f'a-{turn}-{theme}')
        if not VAR: continue
        p=current(); m=counts(marked(p)); print(turn,theme,m)
        print('stil',ev(p,"(function(){"+DOCS+"var d=DOCS[DOCS.length>1?1:0][0],c=d.defaultView.getComputedStyle(d.querySelector('p'),'::highlight(ecr-word)');return [c.textDecoration,c.textUnderlineOffset,c.color,d.adoptedStyleSheets.length,d.adoptedStyleSheets.length&&d.adoptedStyleSheets[0].cssRules.length&&d.adoptedStyleSheets[0].cssRules[0].cssText,d.defaultView.CSS.highlights.size]})()"))
        ok(f'{turn} {theme} cizildi',m.get('rabbit',0)>=3 and m.get('very tired')==1 and set(m)<=set(v.lower() for v in V),m)
if VAR:
    print('\n# yerlesim degismiyor')
    for turn in ('HORIZONTAL','CONTINUOUS'):
        open_book('alice.epub','LIGHT',turn,V,loc(A%1)); p=current()
        r=ev(p,"(function(){"+DOCS+"var d=DOCS.map(x=>x[0]).sort((x,y)=>(y.defaultView.CSS.highlights.get('ecr-word')||{size:0}).size-(x.defaultView.CSS.highlights.get('ecr-word')||{size:0}).size)[0];function m(){return JSON.stringify([d.scrollingElement.scrollWidth,d.scrollingElement.scrollHeight,[...d.querySelectorAll('p')].map(e=>{var r=e.getBoundingClientRect();return [r.left,r.top,r.width,r.height]})])}var h=d.defaultView.CSS.highlights,k=h.get('ecr-word'),a=m();h.delete('ecr-word');var b=m();h.set('ecr-word',k);return [a===b,k.size,a.length]})()"); print(r); ok(turn+' yerlesim ayni',r and r[0] and r[1]>5,r)
    print('\n# komsu bolumler onceden cizili')
    open_book('alice.epub','LIGHT','HORIZONTAL',V,loc(A%2)); ps=pages(); r=[(q['url'][-25:],q['d'].get('screenX'),len(marked(q) or [])) for q in ps]; print(r); ok('en az 3 bolum yuklu ve cizili',len(r)>=3 and all(n>0 for *_,n in r),r)
    print('\n# okurken ekleme')
    p=current(); before=counts(marked(p)); vis=visible(p); w=next(x for x in sorted(vis,key=lambda x:abs(x[2]-H/2)) if x[0].lower() not in before and x[0].islower())
    press(w); print(w,selected(p)); tap('Sözlüğe ekle',True); r=wait(lambda: (lambda m: m if w[0].lower() in m else None)(counts(marked(p))),10); print(r); ok('eklenen kelime hemen cizildi',bool(r)); time.sleep(3); shot('a-eklendi')
    sh('input keyevent 4'); time.sleep(2); print(texts()[:12])
    print('\n# silme ve geri alma, uygulama kapanmadan')
    tap('Diğer') if nodes('Diğer') else None; tap('Sözlüğüm'); tap(w[0],True); tap('Sil',True); shot('a-silme'); sh('input keyevent 4'); time.sleep(2)
    print(db('select word,deleted from vocabulary'))
    if nodes('Alice'): tap('Alice'); time.sleep(5); p=current(); m=counts(marked(p)); print(m); ok('silinen kelimenin cizgisi yok',w[0].lower() not in m and len(m)>1,m)
    print('\n# not ile birlikte')
    def note(c,key):
        c.execute("delete from annotations"); c.execute("insert into annotations(uid,bookKey,kind,locator,progress,quote,note,createdAt,updatedAt,deleted) values('n1',?,1,?,0.1,'q','not',1,1,0)",(key,json.dumps({**loc(A%1,0.05),'text':{'before':'suddenly a White ','highlight':'Rabbit with pink eyes ran close by her','after':'.'}})))
    for turn in ('HORIZONTAL','CONTINUOUS'):
        open_book('alice.epub','LIGHT',turn,V,loc(A%1,0.12),note); shot('a-not-'+turn)
        p=current(); x=next((x for x in visible(p,'Rabbit')),None)
        if x: press(x); shot('a-secim-'+turn)
    print('\n# Turkce ve bicim')
    T=['ışık','insan','vampire','ağaç','give up','note','won']
    for turn in ('HORIZONTAL','CONTINUOUS'):
        open_book('tur.epub','LIGHT',turn,T); m=marked(current()); print(m); shot('a-tur-'+turn)
        want={'ışık':3,'IŞIK':0}; c={}
        for x in m or []: c[x]=c.get(x,0)+1
        ok(turn+' beklenen yerler',c=={'Işık':1,'ışık':2,'IŞIK':1,'İnsan':1,'insan':1,'İNSAN':1,'Vampire':1,'vam\u00adpire':1,'vampire':1,'ağaç':2,'give up':1,'Give\n up':1,'note':2,'won':1},c)
end()
