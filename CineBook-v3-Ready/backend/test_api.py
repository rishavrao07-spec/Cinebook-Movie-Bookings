"""Integration tests using Python standard library; isolated temporary data."""
import concurrent.futures, json, os, pathlib, socket, subprocess, tempfile, time, shutil, datetime, collections
from urllib.request import urlopen, Request
from urllib.error import HTTPError
from urllib.parse import urlencode
root=pathlib.Path(__file__).resolve().parent
with tempfile.TemporaryDirectory() as temp:
    out=pathlib.Path(temp)/'classes';out.mkdir()
    # Always test advance booking with a future fixture in the isolated copy,
    # even after the nine real announced release dates have passed.
    shutil.copytree(root/'catalog', pathlib.Path(temp)/'catalog')
    path=pathlib.Path(temp)/'catalog/movies.tsv'
    rows=[l.split('\t') for l in path.read_text(encoding='utf-8').splitlines() if l and not l.startswith('#')]
    assert len(rows)==609
    assert collections.Counter(r[9] for r in rows if r[14]<='2026-12-17')=={'Hollywood':200,'Bollywood':200,'Tollywood':200}
    future=(datetime.date.today()+datetime.timedelta(days=45)).isoformat()
    fixture=['testfuture','Test-only Upcoming Movie','Drama','English','Not announced','Not announced','Isolated test fixture','Test cinema','250','Hollywood',future[:4],'Test director','Test cast','https://example.com',future]
    with path.open('a',encoding='utf-8') as f:f.write('\t'.join(fixture)+'\n')
    subprocess.run(['javac','-encoding','UTF-8','-d',str(out),str(root/'src/CineBookServer.java')],check=True)
    with socket.socket() as s:s.bind(('127.0.0.1',0));port=s.getsockname()[1]
    def request(path, body=None, cookie=''):
        req=Request(f'http://127.0.0.1:{port}/api/{path}',data=urlencode(body).encode() if body is not None else None,headers={'Cookie':cookie} if cookie else {})
        try:
            with urlopen(req,timeout=6) as r:return r.status,json.load(r),r.headers.get('Set-Cookie','').split(';')[0]
        except HTTPError as e:return e.code,json.load(e),''
    def start():
        p=subprocess.Popen(['java','-cp',str(out),'CineBookServer'],cwd=temp,env={**os.environ,'PORT':str(port)},stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        for _ in range(50):
            try:request('movies');return p
            except OSError:time.sleep(.1)
        p.terminate();p.wait();raise RuntimeError('Server did not start')
    def stop(p):p.terminate();p.wait(timeout=5)
    p=start()
    creds={'name':'Test User','email':'test@example.com','password':'TestPassword123!'}
    try:
        status,cat,_=request('movies');assert status==200 and len(cat['movies'])==610 and {m['industry'] for m in cat['movies']}=={'Hollywood','Bollywood','Tollywood'}
        show='interstellar_'+cat['dates'][1]+'_18:00'; seats='seats?'+urlencode({'show':show})
        assert request('my-bookings')[0]==401
        assert request('bookings',{'show':show,'seats':'A1'})[0]==401
        assert request('register',{**creds,'password':'short'})[0]==400
        status,user,cookie=request('register',creds);assert status==201 and user['email']==creds['email'] and cookie
        assert request('register',creds)[0]==409
        assert request('login',{**creds,'password':'wrong'})[0]==401
        assert request('me',cookie=cookie)[1]==user
        assert creds['password'] not in (pathlib.Path(temp)/'data/users.tsv').read_text()
        status,ticket,_=request('bookings',{'show':show,'seats':'A1,A2','email':'other@example.com'},cookie);assert status==201 and ticket['total']==560 and ticket['name']==user['name']
        assert request(seats)[1]['booked']==['A1','A2']
        assert request('bookings',{'show':show,'seats':'A1'},cookie)[0]==409
        assert request('bookings',{'show':show,'seats':'Z9'},cookie)[0]==400
        assert request('my-bookings',cookie=cookie)[1]==[ticket]
        status,plan,_=request('showtimes?movie=testfuture');assert status==200 and plan['upcoming'] and plan['releaseDate']==future and plan['dates'][0]==future and len(plan['dates'])==7
        before=(datetime.date.fromisoformat(future)-datetime.timedelta(days=1)).isoformat()
        after=(datetime.date.fromisoformat(future)+datetime.timedelta(days=7)).isoformat()
        assert request('seats?'+urlencode({'show':'testfuture_'+before+'_18:00'}))[0]==400
        assert request('bookings',{'show':'testfuture_'+before+'_18:00','seats':'B1'},cookie)[0]==400
        assert request('bookings',{'show':'testfuture_'+after+'_18:00','seats':'B1'},cookie)[0]==400
        advance_show='testfuture_'+future+'_18:00'
        assert request('bookings',{'show':advance_show,'seats':'B1'})[0]==401
        status,advance,_=request('bookings',{'show':advance_show,'seats':'B1,B2'},cookie)
        assert status==201 and advance['advance'] and advance['status']=='PRE-BOOKED (DEMO)' and advance['total']==500
        assert request('bookings',{'show':advance_show,'seats':'B2'},cookie)[0]==409
        assert request('seats?'+urlencode({'show':advance_show}))[1]['booked']==['B1','B2']
        status,_,other=request('register',{'name':'Other User','email':'other@example.com','password':'AnotherPassword123!' });assert status==201
        assert request('my-bookings',cookie=other)[1]==[]
        assert request('lookup',{'reference':ticket['reference']},other)[0]==404
        assert request('lookup',{'reference':advance['reference']},other)[0]==404
        assert request('lookup',{'reference':ticket['reference']},cookie)[1]==ticket
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            statuses=list(pool.map(lambda _: request('bookings',{'show':show,'seats':'C3'},cookie)[0],range(2)))
        assert sorted(statuses)==[201,409]
        assert request('logout',{},cookie)[0]==200 and request('me',cookie=cookie)[0]==401
        print('PASS: 600-film snapshot, registration, authentication, regular and advance reservations, date validation, account isolation, race protection, logout')
    finally:stop(p)
    p=start()
    try:
        assert request('me',cookie=cookie)[0]==401
        status,_,cookie=request('login',creds);assert status==200
        assert len(request('my-bookings',cookie=cookie)[1])==3
        assert request('lookup',{'reference':advance['reference']},cookie)[1]['advance'] is True
        assert request('seats?'+urlencode({'show':advance_show}))[1]['booked']==['B1','B2']
        assert request(seats)[1]['booked']==['A1','A2','C3']
        print('PASS: accounts and reservations persist across restart; sessions expire on restart')
    finally:stop(p)
