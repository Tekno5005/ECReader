# PDF, TXT, DOCX, eklenti bolumu
from ortak import *
import shutil; shutil.copy('samples/alice-ch1-2.pdf','/tmp/k/alice.pdf'); al=alice(); open('/tmp/k/duz.txt','w').write('\n\n'.join(re.sub(r'\s+',' ',p) for p in al[:60])); docx('/tmp/k/belge.docx',[re.sub(r'\s+',' ',p).replace('&','&amp;').replace('<','') for p in al[:40]])
api=setup(['/tmp/k/alice.pdf','/tmp/k/duz.txt','/tmp/k/belge.docx']); V=['Rabbit','curious','sister','book','very tired','conversations','daisies','pictures']
for theme in ('LIGHT','NIGHT','SEPIA'): open_book('alice.pdf',theme,'HORIZONTAL',V,'pdf:0:0.0'); shot('c-pdf-'+theme,720)
open_book('alice.pdf','LIGHT','VERTICAL',V,'pdf:1:0.2'); shot('c-pdf-dikey',720)
x,y=W//2,H//2
sh(f'input swipe {x} {y} {x} {y} 900'); time.sleep(3); shot('c-pdf-panel'); print(texts())
if api>=35 and nodes('Sözlüğe ekle'): tap('Sözlüğe ekle',True); sh('input keyevent 4'); time.sleep(2); shot('c-pdf-eklendi',720); print(db('select word from vocabulary order by id desc limit 1'))
for f in ('duz.txt','belge.docx'):
    open_book(f,'LIGHT','HORIZONTAL',V,t=8); shot('c-'+f)
    if api>=30: m=counts(marked(current())); print(f,m); ok(f+' cizildi',sum(m.values())>3,m)
print('\n# eklenti bolumu'); stop(); prefs(theme_mode='SEPIA'); print(adb('install','-r','/tmp/ornek.apk').strip()[-40:]); start(4); tap('Diğer'); tap('Eklentiler'); print(texts()); shot('c-ek1')
sw=[n for n in dump().iter() if n.get('checkable')=='true']
if sw: x1,y1,x2,y2=box(sw[0]); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}'); time.sleep(2)
print(texts()); 
for l in ('Etkinleştir','Güven','Açmak için dokunun'):
    if nodes(l): tap(l)
print(texts()); shot('c-ek2'); 
if nodes('Alice'): tap('Alice'); time.sleep(2); print(texts()); shot('c-ek3'); f=[n for n in nodes('Rabbit')] or [n for n in nodes('1')]; 
if nodes('Oku'): tap('Oku')
elif f: x1,y1,x2,y2=box(f[0]); sh(f'input tap {(x1+x2)//2} {(y1+y2)//2}')
time.sleep(3); shot('c-eklenti-bolum'); print(texts())
end()
