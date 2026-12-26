# Gecici: seri bilgili ornek EPUB'lar uretir.
import zipfile, io, sys, os, random
from PIL import Image, ImageDraw, ImageFont
def font(n):
    for f in ('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf','/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf'):
        if os.path.exists(f): return ImageFont.truetype(f,n)
    return ImageFont.load_default(n)
def cover(title, author, color, seed):
    im=Image.new('RGB',(600,900),color); d=ImageDraw.Draw(im); r=random.Random(seed)
    for _ in range(7):
        x,y,s=r.randint(0,600),r.randint(330,900),r.randint(60,220); c=tuple(min(255,int(v*r.uniform(.6,1.7))) for v in color)
        d.ellipse((x-s,y-s,x+s,y+s),outline=c,width=14)
    y=70
    for w in title.split(): d.text((45,y),w,font=font(74),fill='white'); y+=88
    d.text((45,830),author,font=font(34),fill='white')
    b=io.BytesIO(); im.save(b,'JPEG',quality=85); return b.getvalue()
def epub(path,title,author,color,meta='',seed=1):
    ch=''.join(f'<p>{title}, deneme metni {i}. Bu kitap yalnizca deneme icindir.</p>' for i in range(60))
    with zipfile.ZipFile(path,'w') as z:
        z.writestr('mimetype','application/epub+zip',zipfile.ZIP_STORED)
        z.writestr('META-INF/container.xml','<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="c.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr('c.opf',f'''<?xml version="1.0" encoding="utf-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="i"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="i">deneme-{seed}</dc:identifier><dc:title>{title}</dc:title><dc:creator>{author}</dc:creator><dc:language>tr</dc:language><meta property="dcterms:modified">2026-12-25T00:00:00Z</meta><meta name="cover" content="k"/>{meta}</metadata><manifest><item id="k" href="k.jpg" media-type="image/jpeg" properties="cover-image"/><item id="n" href="n.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>''')
        z.writestr('k.jpg',cover(title,author,color,seed))
        z.writestr('n.xhtml','<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>n</title></head><body><nav epub:type="toc"><ol><li><a href="a.xhtml">1</a></li></ol></nav></body></html>')
        z.writestr('a.xhtml',f'<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{title}</title></head><body><h1>{title}</h1>{ch}</body></html>')
def calibre(s,i): return f'<meta name="calibre:series" content="{s}"/><meta name="calibre:series_index" content="{i}"/>'
def epub3(s,i): return f'<meta property="belongs-to-collection" id="s">{s}</meta><meta refines="#s" property="collection-type">series</meta><meta refines="#s" property="group-position">{i}</meta>'
H='Arthur Conan Doyle'; S='Sherlock Holmes'
BOOKS=[ # dosya, baslik, yazar, renk, meta
 ('holmes-4.epub','Korku Vadisi',H,(94,40,60),calibre(S,'4.0')),
 ('holmes-1.epub','Kızıl Dosya',H,(140,34,34),calibre(S,'1.0')),
 ('holmes-2.epub','Dörtlerin İmzası',H,(36,70,110),calibre(S,'2.0')),
 ('holmes-3.epub','Baskerville Tazısı',H,(40,86,62),calibre(S,'3.0')),
 ('holmes-5.epub','Holmes Anıları',H,(110,84,30),calibre(S,'5.0')),
 ('oz-2.epub','Oz Diyarı','L. Frank Baum',(30,110,80),epub3('Oz','2')),
 ('oz-1.epub','Oz Büyücüsü','L. Frank Baum',(60,120,40),epub3('Oz','1')),
 ('tarzan.epub','Tarzan','E. R. Burroughs',(70,90,30),calibre('Tarzan Serisi','1')),
 ('alice.epub','Alice Harikalar Diyarında','Lewis Carroll',(90,60,140),''),
 ('dracula.epub','Dracula','Bram Stoker',(60,20,24),''),
 ('moby.epub','Moby Dick','Herman Melville',(24,70,96),''),
 ('emma.epub','Emma','Jane Austen',(150,100,110),''),
 ('dunya 1.epub','Dünya Tarihi 1','H. G. Wells',(80,80,90),''),
 ('dunya 2.epub','Dünya Tarihi 2','H. G. Wells',(90,70,60),''),
 ('dunya 10.epub','Dünya Tarihi 10','H. G. Wells',(50,60,80),''),
]
LATE=('holmes-6.epub','Son Selam',H,(70,50,100),calibre('sherlock holmes','6'))
if __name__=='__main__':
    out=sys.argv[1]; os.makedirs(out+'/ilk',exist_ok=True); os.makedirs(out+'/sonra',exist_ok=True)
    for n,b in enumerate(BOOKS): epub(f'{out}/ilk/{b[0]}',*b[1:],seed=n+1)
    epub(f'{out}/sonra/{LATE[0]}',*LATE[1:],seed=99)
