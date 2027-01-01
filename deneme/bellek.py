# kelime cevirirken bellek: her yinelemede Java yigini, GC satirlari, cokmede butun gunluk
from yardim import *
import dosyalar; dosyalar.uret()
F=['alice.epub','alice.pdf','cizgi.cbz','metin.txt','roman.fb2','belge.docx','tablo.xlsx','sunu.pptx']; api=setup(['/tmp/k/'+f for f in F]); turn=sys.argv[1]
print(sh('getprop | grep dalvik.vm.heap')); sh("logcat -P ''; logcat -G 8M"); WK=sys.argv[2] if len(sys.argv)>2 else None
def yig():
    m=sh(f'dumpsys meminfo {P}'); return ' '.join(re.findall(r'(?m)^\s*(Dalvik Heap .*|Native Heap .*|TOTAL .*)$',m)[:3])
def gc(): return [l[19:200] for l in sh('logcat -d').splitlines() if re.search(r'GC freed|Clamp|OutOfMemory|Throwing|Alloc|blocking GC|WaitForGc',l) and ('ecreade' in l)]
for k in range(12):
    open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3)); p=wait(current,20)
    if not p: ok(f'{k} acildi',False,onde()); continue
    w=orta(p,'(?<![A-Za-z])[a-z]{5,}(?![a-z])'); a=yig(); press(w); tap('Çevir',True); time.sleep(2); o=onde(); print(f'\n{k}',w[0],'onde',o); print('  once',a); print('  sonra',yig()); print('  ','\n   '.join(gc()[-14:]))
    if not ok(f'{k} uygulama acik',o): print(sh('logcat -d | grep -v "chromium\\|sysui_multi\\|Skipping invisible" | grep -E " $(logcat -d | grep -m1 -oE "PID: [0-9]+" | cut -c6-) " | tail -400'))
end()
