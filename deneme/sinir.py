# Uygulamanin Java bellek siniri elle verilir: kapanma 16 MB siniriyla aciklaniyor mu
from yardim import *
turn,lim=sys.argv[1:3]; adb('root'); time.sleep(3); adb('wait-for-device'); print('once',sh('getprop | grep dalvik.vm.heap').strip())
sh(f'setprop dalvik.vm.heapgrowthlimit {lim}; setprop dalvik.vm.heapsize {lim}'); sh('stop; setprop sys.boot_completed 0; start'); time.sleep(10)
ok('yeniden basladi',wait(lambda:sh('getprop sys.boot_completed').strip()=='1',150)); time.sleep(25); print('sonra',sh('getprop | grep dalvik.vm.heap').strip()); adb('shell','wm','dismiss-keyguard')
api=setup(['/tmp/k/alice.epub']); sh("logcat -P ''; logcat -G 8M"); a=k_=0
for k in range(10):
    open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3)); press([0,467,1078,159,66]); f=nodes('Çevir',True)
    if not f: print(k,'cubuk yok',onde(),re.findall(r'growth limit \d+',sh('logcat -d'))[:1]); continue
    x1,y1,x2,y2=box(f[0]); xy((x1+x2)//2,(y1+y2)//2,3); o=onde(); a+=o; k_+=not o; print(k,'onde',o,re.findall(r'growth limit \d+',sh('logcat -d'))[:1])
print('OZET',lim,'acik',a,'kapandi',k_); end()
