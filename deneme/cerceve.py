# Cubuklar, ust ve alt bilgi: metin ortulmuyor, menu acilinca kaymiyor, yer korunuyor.
from ortak import *
KISIM=sys.argv[1] if len(sys.argv)>1 else ""
setup('/tmp/yeni.apk'); W,H=size()
if API>=28: cutout(True)
ALL=dict(reading_status_bar=True,reading_navigation_bar=True,reading_header=True,reading_footer=True); INFO=dict(reading_header=True,reading_footer=True)
M={'yatay':('alice.epub',dict(epub_page_turn='HORIZONTAL')),'dikey':('alice.epub',dict(epub_page_turn='VERTICAL')),'devamli':('alice.epub',dict(epub_page_turn='CONTINUOUS')),
 'pdf-dikey':('alice.pdf',dict(pdf_page_turn='VERTICAL')),'pdf-yatay':('alice.pdf',dict(pdf_page_turn='HORIZONTAL'))}
def quiet(f):
    if f.endswith('pdf'): xy(W/2,H/2)
if KISIM in ('a','b'):
  for name,(f,kw) in list(M.items())[:3] if KISIM=='a' else list(M.items())[3:]:
    print('\n#',name)
    if name=='dikey': book(f,epub_page_turn='HORIZONTAL'); [xy(W*.9,H*.5) for _ in range(6)]; time.sleep(2); book(f,keep=True,**kw)
    else: book(f,**kw)
    quiet(f)
    for _ in range(3): sh(f'input swipe {W//2} {int(H*.7)} {W//2} {int(H*.3)} 300') if 'dikey' in name or name=='devamli' else xy(W*.9,H*.5)
    time.sleep(2.5); plain=img(); p0=pos(); print('  konum',p0)
    book(f,keep=True,**kw,**INFO); quiet(f); time.sleep(1); i=img(); t=texts(); print('  ',t); p1=pos()
    ok(name+': alt bilgi yaziyor',any(re.match(r'Sayfa \d+ / \d+',x) for x in t) and any(re.match(r'%\d+$',x) for x in t),t)
    ok(name+': saat yaziyor',any(re.match(r'\d+:\d\d',x) for x in t),t); show(name+'-bilgi',i)
    if name=='yatay': ok('sayfali EPUB: metin hic kaymadi',diff(plain,i,top=int(H*.12),bottom=int(H*.08))<40,diff(plain,i,top=int(H*.12),bottom=int(H*.08)))
    book(f,keep=True,**kw,**ALL); quiet(f); time.sleep(2); c=img(); p2=pos(); show(name+'-hepsi',c); print('  konum',p1,p2)
    ok(name+': kayitli yer ayni',p0 and abs(p0[0][1]-p2[0][1])<.012 and abs(p0[0][1]-p1[0][1])<.012,(p0,p1,p2))
    xy(W/2,H/2); m=img(); show(name+'-menu',m); ok(name+': menu acildi',API==26 or has('Yer imleri ve notlar'),texts()); xy(W/2,H/2,2.5); d=img()
    ok(name+': menu acilip kapaninca ayni',diff(c,d,top=200)<40,diff(c,d,top=200))
    y=(int(H*.35),int(H*.35)); ok(name+': menu acikken metin oynamadi',diff(c,m,*y)<40,diff(c,m,*y))
if KISIM=='c':
  f,kw=M['yatay']
  for tema in ('NIGHT','SEPIA','SYSTEM'):
    if tema=='SYSTEM': sh('cmd uimode night yes'); time.sleep(2)
    book(f,theme_mode=tema,**kw,**ALL); xy(W*.9,H*.5); show('tema-'+tema)
  book('alice.pdf',theme_mode='SYSTEM',pdf_page_turn='VERTICAL',**ALL); quiet('x.pdf'); show('pdf-sistem-koyu'); sh('cmd uimode night no')
  print('\n# yan cevirme, dugmeli cubuk')
  sh('cmd overlay enable com.android.internal.systemui.navbar.threebutton'); time.sleep(3)
  book(f,**kw,**ALL); show('dugmeli-dikey-ekran')
  book(f,screen_orientation='LANDSCAPE',**kw,**ALL); show('dugmeli-yatay-ekran'); s=size(); ok('yatay yon uygulandi',s[0]>s[1],s)
  book('alice.epub',screen_orientation='LANDSCAPE',epub_page_turn='CONTINUOUS',**ALL); show('devamli-yatay-ekran')
  book('alice.pdf',screen_orientation='LANDSCAPE',pdf_page_turn='HORIZONTAL',**ALL); show('pdf-yatay-ekran')
  book(f,screen_orientation='LANDSCAPE',**kw,**INFO); show('bilgi-yatay-ekran')
  print('\n# buyuk yazi'); sh('settings put system font_scale 1.8'); time.sleep(2); book(f,**kw,**INFO); show('buyuk-yazi'); sh('settings put system font_scale 1.0')
done()
