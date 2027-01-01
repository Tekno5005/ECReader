# Her seferinde ilk acilis gibi (JIT profili silinmis): kelimeye bas, Cevir. CDP gerekmez, yayin surumunde de calisir.
from yardim import *
turn=sys.argv[1]; api=setup(['/tmp/k/alice.epub']); sh("logcat -P ''; logcat -G 8M"); n=0
for k in range(36):
    stop(); r=sh(f'cmd package compile --reset {P}').strip()
    open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3))
    press([0,467,1078,159,66]); f=nodes('Çevir',True)
    if not f: print(k,'cubuk yok',onde(),r); cek(f'yok-{k}') if k<2 else None; continue
    x1,y1,x2,y2=box(f[0]); xy((x1+x2)//2,(y1+y2)//2,3); o=onde(); n+=1; print(k,'onde',o,r if k<2 else '')
    if k==0: cek('ilk'); print(texts()[:5])
    if not ok(f'{k} uygulama acik',o): print(sh('logcat -d | grep -v "chromium\\|sysui_multi\\|Skipping invisible" | grep -E "no5005|AndroidRuntime|ECReader" | tail -330'))
print('DENEME',n); end()
