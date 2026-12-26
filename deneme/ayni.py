# Hicbir ayar acilmamisken eski ve yeni surum ayni gorunup ayni mi davraniyor?
from ortak import *
MODES={'yatay':('alice.epub',dict(epub_page_turn='HORIZONTAL')),'dikey':('alice.epub',dict(epub_page_turn='VERTICAL')),'devamli':('alice.epub',dict(epub_page_turn='CONTINUOUS')),
 'ters':('ters.epub',dict(epub_page_turn='HORIZONTAL')),'pdf-dikey':('alice.pdf',dict(pdf_page_turn='VERTICAL')),'pdf-yatay':('alice.pdf',dict(pdf_page_turn='HORIZONTAL'))}
def run():
    W,H=size(); r={}
    for name,(f,kw) in MODES.items():
        book(f,**kw)
        if f.endswith('pdf'): xy(W/2,H/2)
        s=[img()]
        for x,y in ((.9,.5),(.9,.2),(.1,.8),(.5,.5),(.5,.5),(.5,.1),(.5,.9),(.28,.5),(.72,.5)):
            xy(W*x,H*y,2.2); s.append(img())
        r[name]=s
    return r
setup('/tmp/eski.apk')
if API>=28: cutout(True)
a=run(); print(adb('install','-r','/tmp/yeni.apk').strip()[-60:]); b=run()
for name in MODES:
    d=[diff(x,y,top=150) for x,y in zip(a[name],b[name])]
    if not ok(f'{name}: 10 adimda ayni goruntu',max(d)<40,d):
        i=d.index(max(d)); show(f'{name}-eski-{i}',a[name][i]); show(f'{name}-yeni-{i}',b[name][i])
    print('   farkli adimlar:',sum(diff(a[name][0],z,top=150)>40 for z in a[name]))
done()
