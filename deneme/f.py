# Tema, kitap betikleri ve okuma suresi ile birlikte
from ortak import *
import ortak, shutil, hashlib
shutil.copy('samples/alice.epub','/tmp/k/alice.epub'); shutil.copy('samples/alice-ch1-2.pdf','/tmp/k/alice.pdf')
B='<h1 id="b">Script</h1>'+''.join(f'<p>The rabbit number {i} was curious about the book and his sister.</p>' for i in range(30))+'<script>document.getElementById("b").textContent="CALISTI"</script>'
epub('/tmp/k/betik.epub',[B,B],'Betikli')
api=setup(['/tmp/k/alice.epub','/tmp/k/alice.pdf','/tmp/k/betik.epub']); V=['Rabbit','curious','sister','book','very tired','pictures']
print('\n# betikli kitap')
for turn in ('HORIZONTAL','VERTICAL','CONTINUOUS'):
    open_book('betik.epub','LIGHT',turn,V); p=current(); h=ev(p,"(function(){"+DOCS+"return DOCS.map(d=>d[0].getElementById('b')).filter(x=>x).map(x=>x.textContent)})()"); print(h)
    ok(turn+' kitabin betigi calismadi',h and set(h)=={'Script'},h)
    if api>=30: m=counts(marked(p)); print(m); ok(turn+' cizildi',all(m.get(x,0)>=30 for x in ('rabbit','curious','book','sister')),m)
print('\n# kurulu tema')
for t in ('piksel','ai1'):
    f=f'deneme/tema-{t}.json'; name=json.load(open(f))['name']; d=bytearray(hashlib.md5(name.encode()).digest()); d[6]=d[6]&0x0f|0x30; d[8]=d[8]&0x3f|0x80
    import uuid; i=str(uuid.UUID(bytes=bytes(d))); stop(); adb('push',f,'/data/local/tmp/t'); sh('chmod 644 /data/local/tmp/t'); print(sh(f"run-as {P} sh -c 'mkdir -p files/themes; cp /data/local/tmp/t files/themes/{i}; ls files/themes'"))
    ortak.EK={'installed_theme':i}
    for turn,theme in (('HORIZONTAL','LIGHT'),('CONTINUOUS','NIGHT')):
        open_book('alice.epub',theme,turn,V,loc(A%1)); p=current(); v=[x for x in visible(p) if x[2]>60]; w=min(v,key=lambda x:abs(x[2]-H/2)); press(w); s=selected(p); b=bar(); shot(f'f-{t}-{turn}-{theme}'); print(s,b)
        ok(f'{t} {turn} cubuk',s and b and (b[3]<=s[1][1]+2 or b[1]>=s[1][3]),(s,b))
        if api>=30: ok(f'{t} {turn} cizildi',len(marked(p))>3)
    open_book('alice.pdf','LIGHT','VERTICAL',V,'pdf:1:0.2'); shot(f'f-{t}-pdf'); stop(); start(1)
ortak.EK={}
print('\n# okuma suresi')
def total(): return sum(m for m,in db('select millis from reading_days'))
for f,turn,at in (('alice.epub','HORIZONTAL',loc(A%1)),('alice.epub','CONTINUOUS',loc(A%1)),('alice.pdf','VERTICAL','pdf:1:0.2')):
    a=total(); t0=time.time(); open_book(f,'LIGHT',turn,V,at,t=4)
    if f.endswith('epub'): p=current(); w=min([x for x in visible(p) if x[2]>60],key=lambda x:abs(x[2]-H/2)); press(w); ok(f'{turn} cubuk acik',bool(bar()))
    t1=time.time(); time.sleep(20); t2=time.time(); sh('input keyevent 3'); time.sleep(2); d=(total()-a)/1000; print(f,turn,d); ok(f'{f} {turn} sure sayildi',t2-t1<=d<=time.time()-t0,(d,t2-t1,time.time()-t0))
end()
