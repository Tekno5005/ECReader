import sys,glob,os,re,gzip,base64,collections
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import apk,dexinfo
def dump(name,text):
    b=base64.b64encode(gzip.compress(text.encode(),9)).decode()
    print('BAS '+name)
    for i in range(0,len(b),4000): print('B64 '+b[i:i+4000])
    print('SON '+name)
for p in sorted(glob.glob('*/build/outputs/apk/release/*.apk')):
    print('APK',p,os.path.getsize(p))
    for k,v in apk.size(p,1).most_common(12): print('  BOY %9d %s'%(v,k))
    C,S=dexinfo.load(p)
    d=collections.Counter('/'.join(c[1:].split('/')[:3]) for c in C)
    print('  SINIF',len(C),'YONTEM',sum(len(v['m']) for v in C.values())); print('  ',d.most_common(30))
    dump(p,'\n'.join('%s|%s|%s|%s'%(c,v['sup'],','.join(v['m']),','.join(v['f'])) for c,v in sorted(C.items())))
    dump(p+'.metin','\n'.join(sorted(x for x in S if re.fullmatch(r'[\w$]+([./][\w$]+){2,}',x))))
    import zipfile
    dump(p+'.liste','\n'.join('%d %d %s'%(i.compress_size,i.file_size,i.filename) for i in zipfile.ZipFile(p).infolist()))
for m in glob.glob('*/build/outputs/mapping/release'):
    dump(m+'/configuration',open(m+'/configuration.txt').read())
    u=open(m+'/usage.txt').read(); out=[];keep=False
    for l in u.splitlines():
        if l and not l[0].isspace(): keep=l.startswith(('io.github.tekno5005','eu.kanade','mihon'))
        if keep: out.append(l)
    dump(m+'/usage-app','\n'.join(out)); 
for f in glob.glob('cikti/*'):
    if os.path.isfile(f) and not f.endswith('.html'): dump(f,open(f,errors='replace').read())
