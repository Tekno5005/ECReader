import zipfile,struct,sys
def uleb(b,o):
    r=s=0
    while True:
        x=b[o]; o+=1; r|=(x&127)<<s; s+=7
        if x<128: return r,o
u=lambda b,o:struct.unpack_from('<I',b,o)[0]
z=zipfile.ZipFile(sys.argv[1])
for n in sorted(z.namelist()):
    if not(n.startswith('classes') and n.endswith('.dex')): continue
    b=z.read(n); ss,so,ts,to,ps,po,fs,fo,ms,mo,cs,co=struct.unpack_from('<12I',b,56)
    def st(i):
        o=u(b,so+4*i); _,o=uleb(b,o); return b[o:b.index(0,o)].decode('utf-8','replace')
    ty=lambda i:st(u(b,to+4*i))
    for i in range(cs):
        a=u(b,co+32*i+20)
        if not a: continue
        _,f,m,p=struct.unpack_from('<4I',b,a); o=a+16+8*f
        for k in range(m):
            mi,so_=struct.unpack_from('<2I',b,o+8*k)
            for e in range(u(b,so_)):
                it=u(b,so_+4+4*e); vis=b[it]; t,_=uleb(b,it+1)
                if ty(t)=='Landroid/webkit/JavascriptInterface;':
                    print('KOPRU',ty(struct.unpack_from('<H',b,mo+8*mi)[0]),st(u(b,mo+8*mi+4)),'vis',vis)
