# Uzun basip surukleyince ve tutamaci cekince menu: her okuma bicimi, bolumun degisik yerleri.
from yardim import *
api=setup(['/tmp/k/alice.epub'])
for turn in ('HORIZONTAL','VERTICAL','CONTINUOUS'):
    for prog in (0.0,0.3,0.6):
        open_book('alice.epub','LIGHT',turn,[],loc(A%2,prog)); p=current(); ad=f'{turn} {prog}'
        v=[x for x in visible(p,'(?<![A-Za-z])[a-z]{4,}(?![a-z’])') if O.H*.2<x[2]<O.H*.7]; a=v[len(v)//3]
        surukle(*m(a),a[1]+a[3]/2+20,a[2]+a[4]*3.5); s=selected(p); c=cubuk(); ok(ad+' asagi',bool(s) and c==MENU,(a,s,c))
        time.sleep(2.5); ok(ad+' menu duruyor',cubuk()==MENU)
        if s:
            x,y=s[1][2],s[1][3]; last=ev(p,"(function(){"+DOCS+"for(var d of DOCS){var s=d[0].defaultView.getSelection();if(s.rangeCount&&!s.isCollapsed){var q=s.getRangeAt(0).getClientRects(),b=q[q.length-1],k=devicePixelRatio;return [(b.right+d[1])*k,(b.bottom+d[2])*k]}}})()")
            x,y=last[0]+p['d'].get('screenX',0),last[1]+p['d'].get('screenY',0)
            surukle(x+18,y+30,x+18-60,y+30+a[4]*3,bekle=.2); s2=selected(p); c=cubuk(); cek(ad.replace(' ','-')); print('  tutamac',(x,y),s[0][-25:],'->',s2 and s2[0][-25:]); ok(ad+' tutamactan sonra',bool(s2) and s2[0]!=s[0] and c==MENU,c)
        geri() if cubuk() or selected(p) else None; ok(ad+' geri kapatti',not selected(p) and not cubuk())
        l=[x for x in v if abs(x[2]-a[2])<5]; surukle(*m(l[0]),*m(l[-1])) if len(l)>1 else None; ok(ad+' satirda',cubuk()==MENU or len(l)<2,(l,selected(p)))
end()
