from yardim import *
api=setup(['/tmp/k/alice.epub']); at=loc(A%2,0.3)
O.EK=dict(text_action='HIGHLIGHT',quick_highlight='PINK')
for tur in range(5):
    stop(); edit(lambda c:c.execute('delete from annotations')); open_book('alice.epub','LIGHT','HORIZONTAL',[],at); p=current()
    w=orta(p,'[A-Za-z]{5,}',.4)
    if tur%2==0: press(w); print(tur,'tek',canli())
    v=visible(p,'[a-z]{4,}'); a=min([x for x in v if x[2]>w[2]+150],key=lambda x:x[2]*10+x[1]); s=[x for x in v if abs(x[2]-a[2])<5 and x[1]>a[1]]; b=s[-1] if s else a
    n0=len(canli()); surukle(*m(a),*m(b)); n=canli(); ok(f'{tur} satirda',len(n)==n0+1,(a[0],b[0],n)); cek(f'{tur}-satir')
    k=min([x for x in v if x[2]>b[2]+200],key=lambda x:x[2]*10+x[1]); n0=len(n); surukle(k[1]+k[3]/2,k[2]+k[4]/2,O.W*.7,k[2]+k[4]*3.6); n=canli(); ok(f'{tur} satirlar',len(n)==n0+1,n); cek(f'{tur}-satirlar')
    print('   kalan',selected(p),texts()[:5])
end()
