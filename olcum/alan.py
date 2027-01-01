import sys,re
exec(open('olcum/bak.py').read().split('eski,yeni=')[0])
a=Apk(sys.argv[1]); d=subprocess.run([BT+'/dexdump','-d',a.p],capture_output=True,text=True).stdout
F={}; R=[]; cls=meth=''; fields=False; reg={}
for l in d.splitlines():
    m=re.search(r"Class descriptor  : '(.*)'",l)
    if m: cls=m[1]; F[cls]=set(); fields=False
    if 'Static fields' in l or 'Instance fields' in l: fields=True
    if 'Direct methods' in l or 'Virtual methods' in l: fields=False
    m=re.search(r"^      name          : '(.*)'",l)
    if m:
        meth=m[1]; reg={}
        if fields: F[cls].add(m[1])
    if '|' not in l: continue
    c=l.split('|',1)[1]
    m=re.search(r'const-(class|string(?:/jumbo)?) (v\d+), (.*?) // ',c)
    if m: reg[m[2]]=m[3].strip('"')
    m=re.search(r'invoke-virtual \{(v\d+), (v\d+)\}, Ljava/lang/Class;\.getDeclaredField:',c)
    if m: R.append((cls,meth,reg.get(m[1]),reg.get(m[2])))
iyi=0
for c,m,k,f in R:
    if k in F and f in F[k]: iyi+=1
    else: print('BAK',c,m,k,f)
print('alan',len(R),'uyan',iyi)
for c in ('androidx/lifecycle/ReportFragment','kotlinx/coroutines/android/AndroidDispatcherFactory','kotlinx/coroutines/android/AndroidExceptionPreHandler','androidx/savedstate/Recreator'):
    m=re.search(r"Class descriptor  : 'L"+c+r";'.*?(?=Class #|\Z)",d,re.S); print(c,re.findall(r"name\s+: '(<init>)'\s+type\s+: '([^']+)'\s+access\s+: (.*)",m[0]) if m else 'YOK')
