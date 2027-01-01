import sys,re,subprocess,os,glob,zipfile
sys.argv=[sys.argv[0]]+sys.argv[1:]
src=open('olcum/bak.py').read().split('eski,yeni=')[0]; exec(src)
def types(a):
    T=set()
    for n in a.info:
        if re.fullmatch(r'classes\d*\.dex',n):
            b=a.z.read(n); S,_=dex(b); u=lambda o:struct.unpack_from('<I',b,o)[0]
            T|={S[u(u(68)+4*i)] for i in range(u(64))}
    return {t.lstrip('[')[1:-1].replace('/','.') for t in T if t.lstrip('[').startswith('L')}
fw=lambda t:re.match(r'(android|java|javax|dalvik|libcore|org\.json|org\.xml|org\.w3c|sun|com\.android)\.',t)
for p in sys.argv[1:]:
    a=Apk(p); print('=====',p,len(a.C))
    print('--- TANIMSIZ TURLER'); print('\n'.join(sorted(t for t in types(a) if t not in a.C and not fw(t))))
    print('--- .so ICINDEKI SINIF ADLARI')
    so=[n for n in a.info if n.startswith('lib/arm64') and n.endswith('.so')]
    for n in so:
        for s in sorted(set(re.findall(rb'androidx/[\w/$]+',a.z.read(n)))): c=s.decode().replace('/','.'); print(n,c,c in a.C)
    print('--- SERVISLER',[n for n in a.info if n.startswith('META-INF/services/')])
    d=subprocess.run([BT+'/dexdump','-d',a.p],capture_output=True,text=True).stdout
    cls=meth=''
    for l in d.splitlines():
        m=re.search(r"Class descriptor  : '(.*)'",l)
        if m: cls=m[1]
        m=re.search(r"^      name          : '(.*)'",l)
        if m: meth=m[1]
        if re.search(r'ServiceLoader|"androidx.savedstate.SavedStateRegistry"|Class;\.forName|getDeclaredConstructor|getDeclaredField|getDeclaredMethod|getIdentifier|, Lkotlinx/coroutines/android/AndroidDispatcherFactory;',l) and '|' in l: print(cls,meth,l.split('|',1)[1][:200])
    if 'calis' in p or 'yeni' in p:
        print('--- KOD')
        on=False
        for l in d.splitlines():
            m=re.search(r"Class descriptor  : '(.*)'",l)
            if m: on=m[1] in('Lio/github/tekno5005/ecreader/plugin/calis/StudyActivity;','Lkotlinx/coroutines/internal/MainDispatcherLoader;','Lkotlinx/coroutines/android/AndroidDispatcherFactory;','Landroidx/lifecycle/WeakReference;','Lkotlinx/coroutines/Dispatchers;')
            if on and (m or '|' in l or ' name ' in l): print(l.split('|',1)[-1][:180])
