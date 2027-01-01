import re,struct,subprocess,sys,zipfile,glob,os
BT=sorted(glob.glob(os.environ['ANDROID_HOME']+'/build-tools/*'))[-1]
def dex(b):
    u=lambda o:struct.unpack_from('<I',b,o)[0]
    sn,so,tn,to=u(56),u(60),u(64),u(68); cn,co=u(96),u(100)
    S=[]
    for i in range(sn):
        o=u(so+4*i)
        while b[o]&0x80:o+=1
        o+=1; S.append(b[o:b.index(0,o)].decode('utf8','replace'))
    T=[S[u(to+4*i)] for i in range(tn)]
    return S,[T[u(co+32*i)][1:-1].replace('/','.') for i in range(cn)]
class Apk:
    def __init__(s,p):
        s.p=p; z=s.z=zipfile.ZipFile(p); s.size=os.path.getsize(p)
        s.info={i.filename:i for i in z.infolist()}; s.S=set(); s.C=set()
        for n in s.info:
            if re.fullmatch(r'classes\d*\.dex',n):
                a,c=dex(z.read(n)); s.S|=set(a); s.C|=set(c)
    def aapt(s,*a): return subprocess.run([BT+'/aapt2','dump',*a,s.p],capture_output=True,text=True).stdout
    def manifest(s): return subprocess.run([BT+'/aapt2','dump','xmltree',s.p,'--file','AndroidManifest.xml'],capture_output=True,text=True).stdout
def strip(m): return [re.sub(r' \(line=\d+\)','',l) for l in m.splitlines()]
eski,yeni=Apk(sys.argv[1]),Apk(sys.argv[2])
for ad,a in (('ESKI',eski),('YENI',yeni)):
    g=lambda f:sum(i.compress_size for n,i in a.info.items() if f(n))
    print(f"{ad} boyut={a.size} dex={g(lambda n:n.endswith('.dex'))} arsc={g(lambda n:n=='resources.arsc')} res={g(lambda n:n.startswith('res/'))} sinif={len(a.C)} dosya={len(a.info)}")
import difflib
print('--- MANIFEST FARKI'); print('\n'.join(difflib.unified_diff(strip(eski.manifest()),strip(yeni.manifest()),lineterm='',n=0)))
print('--- YENI MANIFEST'); print('\n'.join(strip(yeni.manifest())))
print('--- CIKAN DOSYALAR'); [print(n,eski.info[n].file_size) for n in sorted(set(eski.info)-set(yeni.info))]
print('--- KALAN DOSYALAR'); [print(n,i.file_size,i.compress_size,'' if n in eski.info and eski.info[n].CRC==i.CRC else 'DEGISTI') for n,i in yeni.info.items()]
names=set(re.findall(r'"([\w$.]+)"',yeni.manifest()))
print('--- MANIFESTTEKI SINIFLAR'); [print(n,'VAR' if n in yeni.C else 'YOK') for n in sorted(names) if n in eski.C]
print('--- SERVISLER')
for n in yeni.info:
    if n.startswith('META-INF/services/'):
        for l in yeni.z.read(n).decode().split(): print(n,l,l in yeni.C)
print('--- ADI METIN OLARAK GECEN AMA SINIFI KALMAYAN (eskide sinif)')
for s in sorted(yeni.S):
    c=s.replace('/','.'); c=c[1:-1] if c.startswith('L') and c.endswith(';') else c
    if not (s.startswith('L') and s.endswith(';')) and c in eski.C and c not in yeni.C: print(s)
print('--- ADI METIN OLARAK GECEN VE KALAN'); [print(s) for s in sorted(yeni.S) if s in yeni.C]
print('--- EKLENTI SINIFLARI eski/yeni')
for c in sorted(x for x in eski.C if 'tekno5005' in x): print('VAR' if c in yeni.C else 'yok',c)
def res(a): return set(re.findall(r'^\s+resource 0x\w+ (\S+)',a.aapt('resources'),re.M))
r,e=res(yeni),res(eski)
print('--- KAYNAK eski',len(e),'yeni',len(r)); print('\n'.join(sorted(r)))
print('--- DILLER'); print(yeni.aapt('configurations').split())
d=subprocess.run([BT+'/dexdump',yeni.p],capture_output=True,text=True).stdout
print('--- URETICILER')
for cls in ('StudyActivity','StudyViewModel'):
    m=re.search(r"Class descriptor  : 'Lio/github/tekno5005/ecreader/plugin/calis/"+cls+r";'.*?(?=Class #|\Z)",d,re.S)
    print(cls, re.findall(r"name\s+: '([^']+)'\s+type\s+: '([^']+)'",m.group(0)) if m else 'YOK')
