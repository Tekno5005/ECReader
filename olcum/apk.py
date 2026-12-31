import zipfile,sys,struct,collections
def size(p,depth=2):
    z=zipfile.ZipFile(p); d=collections.Counter()
    for i in z.infolist():
        k=i.filename
        if k.startswith('classes') and k.endswith('.dex'): k='*.dex'
        else: k='/'.join(k.split('/')[:depth])
        d[k]+=i.compress_size
    return d
if __name__=='__main__':
    for p in sys.argv[2:]:
        import os
        print(p,os.path.getsize(p))
        for k,v in size(p,int(sys.argv[1])).most_common(28): print('  %9d %s'%(v,k))
