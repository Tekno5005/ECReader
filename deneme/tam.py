from yardim import *
import dosyalar; dosyalar.uret()
turn=sys.argv[1]; F=['alice.epub','alice.pdf','cizgi.cbz','metin.txt','roman.fb2','belge.docx','tablo.xlsx','sunu.pptx']; api=29

KUT=lambda:bool(nodes('Ayarlar',True))
def menu_ac():
    for x,y in ((.5,.5),(.5,.12),(.98,.5)):
        if menude(): return True
        xy(O.W*x,O.H*y)
    return menude()

def dongu():
    for f in F:
        print('\n#',f); open_book(f,'LIGHT',turn,[],t=9); ok(f+': acildi',bool(sh(f'pidof {P}').strip()) and not KUT(),texts()[:12]); cek(f'{f}-{turn}')
        if f not in ('alice.pdf','cizgi.cbz') and O.APK!='e019':
            p=wait(current,20); v=visible(p,'[A-Za-z]{4,}') if p else []; ok(f+': metin gorunuyor',len(v)>0,ev(p,"document.documentElement.outerHTML.slice(0,600)") if p else 'WebView yok'); print('   ',[x[0] for x in v[:8]])
        def cevir():
            if turn=='HORIZONTAL': sh(f'input swipe {int(O.W*.85)} {int(O.H*.5)} {int(O.W*.15)} {int(O.H*.5)} 200')
            else: sh(f'input swipe {int(O.W*.5)} {int(O.H*.75)} {int(O.W*.5)} {int(O.H*.25)} 200')
            time.sleep(3)
        a=db('select locator from reading_positions')
        cevir()
        if a==db('select locator from reading_positions'): print('    ikinci kaydirma'); cevir(); cek(f'{f}-2')
        b=db('select locator from reading_positions'); print('    konum',a!=b,str(b)[:130])
        if f not in ('sunu.pptx','tablo.xlsx'): ok(f+': konum kaydedildi',bool(b) and a!=b,(a,b))
        if ok(f+': menu acildi',menu_ac(),texts()):
            tap('Görünüm ayarları'); time.sleep(1); ok(f+': gorunum paneli',len(texts())>5); cek(f'{f}-panel') if f in ('alice.epub','alice.pdf') else None; kapat()
            if nodes('İçindekiler',True): tap('İçindekiler',True); print('    icindekiler',texts()[:6]); kapat()
            elif menu_ac() and nodes('İçindekiler',True): tap('İçindekiler',True); print('    icindekiler',texts()[:6]); kapat()

for r in range(6):
    print('\n##### kurulum',r); adb('uninstall',P); setup(['/tmp/k/'+f for f in F]); sh("logcat -P ''; logcat -G 8M"); dongu()
    for k in range(2):
        open_book('alice.epub','LIGHT',turn,[],loc(A%2,0.3)); press([0,467,1078,159,66]); f=nodes('Çevir',True)
        if not f: print('SONDA',r,k,'cubuk yok',onde()); continue
        x1,y1,x2,y2=box(f[0]); xy((x1+x2)//2,(y1+y2)//2,3); o=onde(); print('SONDA',r,k,'onde',o)
        if not ok(f'SONDA {r} {k} uygulama acik',o): print(sh('logcat -d | grep -v "chromium\\|sysui_multi\\|Skipping invisible" | grep -E "no5005|AndroidRuntime|ECReader" | tail -330')); break
end()
