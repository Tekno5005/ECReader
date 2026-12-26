# 0.1.2 -> 0.1.4
from ortak import *
K=ilk('v012'); T=int(time.time()*1000); ok('eski surum 6',db('pragma user_version')[0][0]==6)
def seed(c):
    c.execute("insert into shelves(id,name,createdAt) values(1,'Eskiler',1)"); [c.execute('insert into shelf_books values(1,?)',(K[f],)) for f in ('holmes-3.epub','dracula.epub')]
    c.execute("insert into book_marks(bookKey,favorite,toRead,finished,hidden,customTitle,updatedAt) values(?,1,1,0,0,'Emma (benim)',5)",(K['emma.epub'],))
    c.execute("insert into reading_positions values(?,'{}',0.4,?,2,5)",(K['alice.epub'],T)); c.execute("insert into vocabulary(uid,word,normalized,sentence,createdAt,updatedAt,deleted) values('u1','run','run','x',1,1,0)")
edit(seed); TAB=('folders','reading_positions','vocabulary','shelves','shelf_books'); once={t:db(f'select * from {t} order by 1,2') for t in TAB}
kur('yeni'); sh('logcat -c'); start(8); ok('surum 9',db('pragma user_version')[0][0]==9); wait(lambda:pending()==0,90); time.sleep(3)
for t in TAB: s=set(db(f'select * from {t} order by 1,2')); ok(t+': eski satirlar duruyor',set(once[t])<=s,set(once[t])-s)
ok('isaret duruyor',db("select favorite,toRead,customTitle from book_marks where favorite=1")==[(1,1,'Emma (benim)')]); ok('15 kitap',db('select count(*) from books')[0][0]==15); print(shelves()); bitir()
