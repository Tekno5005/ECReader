# Gecici: her turden ornek dosya. python-docx, openpyxl, python-pptx, Pillow gerekir.
import zipfile, os
from PIL import Image, ImageDraw
D='/tmp/k/'; os.makedirs(D,exist_ok=True)
PAR=['Rabbit holes are deeper than anyone imagined, said the traveller to the window.','Işık söndü, sonra ağaçların gölgesi büyüdü; İstanbul uyudu.']
def uret():
    im=[]
    for i in range(6):
        p=Image.new('RGB',(600,900),(200+i*8,210,220)); ImageDraw.Draw(p).rectangle((100,100+i*60,500,200+i*60),fill=(180,30,30)); im.append(p)
    with zipfile.ZipFile(D+'cizgi.cbz','w') as z:
        for i,p in enumerate(im): p.save('/tmp/p.png'); z.write('/tmp/p.png',f'{i:02}.png')
    open(D+'metin.txt','w').write('BÖLÜM 1\n\n'+'\n\n'.join(PAR*40))
    p=''.join(f'<p>{x}</p>' for x in PAR*30)
    open(D+'roman.fb2','w').write(f'<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>Roman FB2</book-title><lang>en</lang></title-info></description><body><section><title><p>Birinci</p></title>{p}</section></body></FictionBook>')
    import docx, openpyxl, pptx
    from openpyxl.chart import BarChart, Reference
    d=docx.Document(); d.add_heading('Belge başlığı',1)
    for x in PAR*20: d.add_paragraph(x)
    t=d.add_table(2,2); t.style='Table Grid'; t.cell(0,0).text='Hücre'; im[0].save('/tmp/p.png'); d.add_picture('/tmp/p.png',width=docx.shared.Cm(4)); d.save(D+'belge.docx')
    w=openpyxl.Workbook(); s=w.active; s.append(['Traveller','Sayı']); [s.append([f'Rabbit {i}',i*1.5]) for i in range(30)]; s['C1']='=SUM(B2:B31)'; s['B3'].number_format='#,##0.00 "TL"'
    c=BarChart(); c.add_data(Reference(s,min_col=2,min_row=1,max_row=8),titles_from_data=True); s.add_chart(c,'E2'); w.save(D+'tablo.xlsx')
    p=pptx.Presentation(); l=p.slides.add_slide(p.slide_layouts[1]); l.shapes.title.text='Slayt başlığı'; l.placeholders[1].text=PAR[0]; l.shapes.add_picture('/tmp/p.png',0,0,width=pptx.util.Cm(3)); p.save(D+'sunu.pptx')
