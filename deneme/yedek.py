# Android yedegi: seri yedekten doner mi
from ortak import *
K=ilk('yeni'); paketle(anahtarlar=[K[f] for f in H5]); edit(lambda c:c.execute("insert or replace into book_marks(bookKey,favorite,toRead,finished,hidden,customSeriesIndex,coverHidden,shelfDecided,updatedAt) values(?,1,0,0,0,9,0,0,1)",(K['holmes-1.epub'],)))
start(4); sh('input keyevent 3'); once=db('select * from series_books order by 1'); print(once)
print(sh('bmgr enable true; bmgr list transports'))
for tr in ('android/com.android.internal.backup.LocalTransport','com.android.localtransport/.LocalTransport'): print(sh('bmgr transport '+tr))
print(sh(f'bmgr backupnow {P}')); print(adb('uninstall',P)); kur('yeni'); time.sleep(5)
print(sh('dumpsys backup | grep -i "token\\|Ancestral" | head'))
start(5)
if not db('select count(*) from series_books')[0][0]: stop(); print(sh(f'bmgr restore 1 {P}')); time.sleep(5); start(5)
son=db('select * from series_books order by 1'); ok('seri yedekten dondu',son==once and len(son)==5,son); ok('isaretler dondu',db('select favorite,customSeriesIndex from book_marks where favorite=1')==[(1,9.0)])
bitir()
