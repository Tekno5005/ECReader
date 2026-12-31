# class + method inventory of an APK, plain parser (no code execution)
import zipfile,struct,sys,collections
def uleb(b,o):
    r=s=0
    while True:
        x=b[o]; o+=1; r|=(x&127)<<s; s+=7
        if x<128: return r,o
def load(p):
    z=zipfile.ZipFile(p); C={}; S=set()
    for n in z.namelist():
        if not(n.startswith('classes') and n.endswith('.dex')): continue
        b=z.read(n); H=struct.unpack_from('<20I',b,32)
        # header fields from 0x20: file_size,header_size,endian,link_size,link_off,map_off,string_ids_size,off,type,off,proto,off,field,off,method,off,class,off
        ss,so,ts,to,ps,po,fs,fo,ms,mo,cs,co=H[6:18]
        def st(i):
            o=struct.unpack_from('<I',b,so+4*i)[0]; _,o=uleb(b,o); e=b.index(0,o); return b[o:e].decode('utf-8','replace')
        strs=[st(i) for i in range(ss)]; S.update(strs)
        T=[strs[struct.unpack_from('<I',b,to+4*i)[0]] for i in range(ts)]
        M=[(struct.unpack_from('<HHI',b,mo+8*i)) for i in range(ms)]
        F=[(struct.unpack_from('<HHI',b,fo+8*i)) for i in range(fs)]
        for i in range(cs):
            c,acc,sup,ifo,src,ann,data,sv=struct.unpack_from('<8I',b,co+32*i)
            me=[];fi=[]
            if data:
                o=data; a,o=uleb(b,o);d,o=uleb(b,o);e,o=uleb(b,o);f,o=uleb(b,o)
                for k in (a,d):
                    x=0
                    for _ in range(k):
                        q,o=uleb(b,o);_a,o=uleb(b,o);x+=q;fi.append(strs[F[x][2]])
                for k in (e,f):
                    x=0
                    for _ in range(k):
                        q,o=uleb(b,o);_a,o=uleb(b,o);_c,o=uleb(b,o);x+=q;me.append(strs[M[x][2]])
            C[T[c]]=dict(sup=T[sup] if sup!=0xffffffff else None,m=me,f=fi,acc=acc)
    return C,S
if __name__=='__main__':
    for p in sys.argv[1:]:
        C,S=load(p); d=collections.Counter('/'.join(c[1:].split('/')[:3]) for c in C); print(p,len(C),sum(len(v['m']) for v in C.values())); print(d.most_common(25))
