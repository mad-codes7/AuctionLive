"""Exercise real HTTP, session cookies, CSRF, mail verification and wallet persistence."""
import json
import time
import urllib.request
import urllib.error
import http.cookiejar
import re
import uuid

base = "http://localhost:8080/api/v1"
client = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def request(path, body=None, session=None):
    session = session or client
    headers = {}
    if body is not None:
        csrf = request("/auth/csrf", session=session)
        headers = {"Content-Type": "application/json", csrf["headerName"]: csrf["token"]}
    with session.open(urllib.request.Request(base+path, data=None if body is None else json.dumps(body).encode(), headers=headers), timeout=15) as response:
        raw = response.read()
        return json.loads(raw) if raw else None

def account(session):
    email = "ci-"+uuid.uuid4().hex+"@example.com"
    credentials = {"email":email,"password":"RuntimeTest123!"}
    request("/auth/register",credentials,session)
    request("/auth/verification/request",{"email":email},session)
    token = None
    for _ in range(20):
        with urllib.request.urlopen("http://localhost:8025/api/v1/messages") as r:
            messages = json.load(r)["messages"]
        for m in messages:
            if any(x["Address"] == email for x in m["To"]):
                with urllib.request.urlopen("http://localhost:8025/api/v1/message/"+m["ID"]) as r:
                    msg = json.load(r)
                match = re.search(r"#verify=([A-Za-z0-9_-]+)",msg.get("Text",""))
                if match:
                    token = match.group(1)
                    break
        if token: break
        time.sleep(1)
    assert token, "Verification email missing"
    request("/auth/verification/confirm",{"token":token},session)
    request("/auth/login",credentials,session)
    assert request("/me",session=session)["email"] == email
    wallet = request("/wallet",session=session)
    assert wallet["balance"] == 50000 and wallet["reserved"] == 0

account(client)
room = request("/rooms",{"title":"CI auction","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})
rid = room["id"]
request("/rooms/"+rid+"/lots",{"title":"CI lot","description":"Smoke test","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":10})
snapshot = request("/rooms/"+rid+"/snapshot")
assert snapshot["lots"], "Lot not persisted"
print("Runtime smoke passed")

# Two independent authenticated bidders, competing at the same minimum.
from concurrent.futures import ThreadPoolExecutor
a,b = [urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())) for _ in range(2)]
for session in (a,b):
    account(session)
    request("/rooms/"+rid+"/join",{"spectator":False},session)
lot = snapshot["lots"][0]["id"]
path = "/rooms/"+rid+"/lots/"+lot
request(path+"/start",{})
def offer(session):
    payload = {"requestId":str(uuid.uuid4()),"amount":100}
    try:
        result = request(path+"/bids",payload,session)
        assert request(path+"/bids",payload,session)["id"] == result["id"]
        return True
    except urllib.error.HTTPError as e:
        if e.code not in (400,409): raise
        return False
with ThreadPoolExecutor(max_workers=2) as pool:
    accepted = list(pool.map(offer,(a,b)))
assert sum(accepted)==1, accepted
winner, loser = (a,b) if accepted[0] else (b,a)
assert request("/wallet",session=winner)["reserved"] == 100
assert request("/wallet",session=loser)["reserved"] == 0
for _ in range(25):
    state = request("/rooms/"+rid+"/snapshot")
    if state["lots"][0]["status"]=="SOLD": break
    time.sleep(1)
assert state["lots"][0]["status"]=="SOLD"
assert request("/wallet",session=winner)["balance"] == 49900
assert request("/wallet",session=winner)["reserved"] == 0
assert request("/wallet",session=loser)["balance"] == 50000
request(path+"/settle",{})
assert request("/wallet",session=winner)["balance"] == 49900
print("Concurrent bidding, idempotency and settlement passed")

# Confidential offers and second-price settlement.
room = request("/rooms",{"title":"CI Vickrey","mode":"VICKREY","visibility":"PUBLIC","participantLimit":10})
rid = room["id"]
lot = request("/rooms/"+rid+"/lots",{"title":"Private lot","description":"Second price","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":10})["id"]
for session in (a,b):
    request("/rooms/"+rid+"/join",{"spectator":False},session)
path = "/rooms/"+rid+"/lots/"+lot
before_a = request("/wallet",session=a)["balance"]
before_b = request("/wallet",session=b)["balance"]
request(path+"/start",{})
request(path+"/bids",{"requestId":str(uuid.uuid4()),"amount":300},a)
request(path+"/bids",{"requestId":str(uuid.uuid4()),"amount":200},b)
private = request("/rooms/"+rid+"/snapshot",session=b)
assert private["lots"][0].get("current_price") is None
assert not private.get("bids",{}).get(lot)
for _ in range(25):
    state = request("/rooms/"+rid+"/snapshot")
    if state["lots"][0]["status"]=="SOLD": break
    time.sleep(1)
assert state["lots"][0]["status"]=="SOLD"
assert request("/wallet",session=a)["balance"] == before_a-200
assert request("/wallet",session=b)["balance"] == before_b
assert request("/wallet",session=a)["reserved"] == 0
assert request("/wallet",session=b)["reserved"] == 0
print("Vickrey confidentiality and second-price settlement passed")

# Real STOMP subscription and event delivery through the reverse proxy.
import websocket
room = request("/rooms",{"title":"CI STOMP","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})
rid = room["id"]
lot = request("/rooms/"+rid+"/lots",{"title":"Socket lot","description":"","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":30})["id"]
jar = next(h.cookiejar for h in client.handlers if isinstance(h,urllib.request.HTTPCookieProcessor))
cookie = "; ".join(c.name+"="+c.value for c in jar)
ws = websocket.create_connection("ws://localhost:8080/ws/stomp",cookie=cookie,subprotocols=["v12.stomp"],timeout=10)
try:
    ws.send("CONNECT\naccept-version:1.2\nhost:localhost\nheart-beat:0,0\n\n\x00")
    assert "CONNECTED" in ws.recv()
    ws.send("SUBSCRIBE\nid:room\ndestination:/topic/rooms/"+rid+"\nack:auto\n\n\x00")
    time.sleep(1)
    request("/rooms/"+rid+"/lots/"+lot+"/start",{})
    frame = ws.recv()
    assert "MESSAGE" in frame and "version" in frame, frame
finally:
    ws.close()
print("STOMP room delivery passed")

# Additional real settlement scenarios; reuse independent verified accounts.
def scenario(mode, quantity=1, reserve=100):
    room = request("/rooms",{"title":"CI "+mode,"mode":mode,"visibility":"PUBLIC","participantLimit":10})
    rid = room["id"]
    lot = request("/rooms/"+rid+"/lots",{"title":"Mode test","description":"","basePrice":100,"reserve":reserve,"increment":10,"quantity":quantity,"durationSeconds":10})["id"]
    for session in (a,b):
        request("/rooms/"+rid+"/join",{"spectator":False},session)
    path = "/rooms/"+rid+"/lots/"+lot
    request(path+"/start",{})
    return rid,lot,path

def bid_at(path, amount, session):
    return request(path+"/bids",{"requestId":str(uuid.uuid4()),"amount":amount},session)

def settled(rid, lot, expected="SOLD"):
    for _ in range(25):
        snap = request("/rooms/"+rid+"/snapshot")
        status = next(x["status"] for x in snap["lots"] if x["id"]==lot)
        if status in ("SOLD","UNSOLD"): break
        time.sleep(1)
    assert status == expected, (rid,status,expected)

for mode,quantity,charges in [("SEALED",1,(300,0)),("SILENT",1,(0,310)),("MULTI_UNIT",2,(300,310))]:
    balances = [request("/wallet",session=x)["balance"] for x in (a,b)]
    rid,lot,path = scenario(mode,quantity)
    bid_at(path,300,a)
    bid_at(path,310 if mode!="SEALED" else 200,b)
    settled(rid,lot)
    for session,balance,charge in zip((a,b),balances,charges):
        wallet = request("/wallet",session=session)
        assert wallet["balance"] == balance-charge, (mode,wallet,charge)
        assert wallet["reserved"] == 0
    print(mode+" settlement passed")

# A reserve above all offers must release the reservation without charging.
before = request("/wallet",session=a)["balance"]
rid,lot,path = scenario("ENGLISH",reserve=1000)
bid_at(path,100,a)
settled(rid,lot,"UNSOLD")
wallet = request("/wallet",session=a)
assert wallet["balance"] == before and wallet["reserved"] == 0
print("Unmet reserve releases credits")

# Reverse and IPL require owner setup before opening the lot.
def prepared(mode, reserve):
    rid = request("/rooms",{"title":"CI "+mode,"mode":mode,"visibility":"PUBLIC","participantLimit":10})["id"]
    lot = request("/rooms/"+rid+"/lots",{"title":"Prepared lot","description":"","basePrice":100,"reserve":reserve,"increment":10,"quantity":1,"durationSeconds":10})["id"]
    for session in (a,b):
        request("/rooms/"+rid+"/join",{"spectator":False},session)
    members = {m["email"]:m["user_id"] for m in request("/rooms/"+rid+"/suppliers")}
    return rid,lot,"/rooms/"+rid+"/lots/"+lot,[members[request("/me",session=x)["email"]] for x in (a,b)]

rid,lot,path,users = prepared("REVERSE",100)
request("/rooms/"+rid+"/suppliers/"+users[0],{})
request("/rooms/"+rid+"/suppliers/"+users[1],{})
balances = [request("/wallet",session=x)["balance"] for x in (a,b)]
request(path+"/start",{})
bid_at(path,100,a)
bid_at(path,90,b)
settled(rid,lot)
for session,balance in zip((a,b),balances):
    wallet = request("/wallet",session=session)
    assert wallet["balance"] == balance and wallet["reserved"] == 0
print("Reverse auction leaves supplier wallets unchanged")

rid,lot,path,users = prepared("IPL",100)
for name,uid in zip(("Alpha","Beta"),users):
    request("/rooms/"+rid+"/teams",{"ownerId":uid,"name":name,"purse":1000})
request("/rooms/"+rid+"/players",{"lotId":lot,"category":"BATTER"})
request(path+"/start",{})
bid_at(path,100,a)
bid_at(path,110,b)
settled(rid,lot)
teams = {t["name"]:t for t in request("/rooms/"+rid+"/teams")}
assert teams["Alpha"]["purse"] == 1000 and teams["Beta"]["purse"] == 890
assert teams["Beta"]["squad_size"] == 1
assert all(t["reserved"] == 0 for t in teams.values())
for session,balance in zip((a,b),balances):
    assert request("/wallet",session=session)["balance"] == balance
print("IPL team purse and player allocation passed")

# Dutch: accept the server's current ask and settle immediately.
before = request("/wallet",session=a)["balance"]
rid,lot,path = scenario("DUTCH",reserve=80)
ask = request("/rooms/"+rid+"/snapshot",session=a)["lots"][0]["current_price"]
bid_at(path,ask,a)
settled(rid,lot)
wallet = request("/wallet",session=a)
assert wallet["balance"] == before-ask and wallet["reserved"] == 0
print("Dutch acceptance and settlement passed")

# Two simultaneous rooms cannot reserve more than the same wallet owns.
balance = request("/wallet",session=a)["balance"]
r1,l1,p1 = scenario("ENGLISH")
r2,l2,p2 = scenario("ENGLISH")
amount = balance//2+1
def competing(path):
    try:
        bid_at(path,amount,a)
        return True
    except urllib.error.HTTPError as e:
        if e.code != 409: raise
        return False
# Sequential HTTP requests still exercise overlapping live reservations.
assert competing(p1)
assert not competing(p2)
wallet = request("/wallet",session=a)
assert wallet["reserved"] == amount and wallet["available"] == balance-amount
settled(r1,l1)
settled(r2,l2,"UNSOLD")
wallet = request("/wallet",session=a)
assert wallet["balance"] == balance-amount and wallet["reserved"] == 0
print("Cross-room overspending protection passed")

# Access control: private invitations, owner-only mutations and spectator bids.
def rejected(call, codes=(403,)):
    try:
        call()
    except urllib.error.HTTPError as e:
        assert e.code in codes, (e.code,codes)
        return
    raise AssertionError("Unauthorized request succeeded")

private = request("/rooms",{"title":"CI access control","mode":"ENGLISH","visibility":"PRIVATE","participantLimit":10})
rid = private["id"]
lot = request("/rooms/"+rid+"/lots",{"title":"Access test","description":"","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":10})["id"]
path = "/rooms/"+rid+"/lots/"+lot
rejected(lambda: request("/rooms/"+rid+"/snapshot",session=a))
rejected(lambda: request("/rooms/"+rid+"/join",{"inviteCode":"wrong","spectator":False},a))
request("/rooms/"+rid+"/join",{"inviteCode":private["inviteCode"],"spectator":True},a)
request("/rooms/"+rid+"/join",{"inviteCode":private["inviteCode"],"spectator":False},b)
rejected(lambda: request(path+"/start",{},b))
request(path+"/start",{})
rejected(lambda: bid_at(path,100,a))
rejected(lambda: request(path+"/auto-bid",{"maxAmount":300},a))
bid_at(path,100,b)
settled(rid,lot)
print("Private invitations, owner authorization and spectator restrictions passed")

# CSRF cannot be bypassed by an authenticated cookie.
def without_csrf():
    with b.open(urllib.request.Request(base+"/rooms",data=json.dumps({"title":"No CSRF","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10}).encode(),headers={"Content-Type":"application/json"}),timeout=15):
        pass
rejected(without_csrf)
print("CSRF enforcement passed")

# Auto-bid must respond to a competing manual bid without exceeding its cap.
rid,lot,path = scenario("ENGLISH")
before = request("/wallet",session=b)["balance"]
bid_at(path,100,a)
request(path+"/auto-bid",{"maxAmount":120},b)
for _ in range(20):
    if request("/wallet",session=b)["reserved"] == 110: break
    time.sleep(.25)
assert request("/wallet",session=b)["reserved"] == 110
bid_at(path,120,a)
settled(rid,lot)
assert request("/wallet",session=b)["balance"] == before
assert request("/wallet",session=b)["reserved"] == 0
print("Automatic counterbid and maximum cap passed")

# Pausing blocks bids; resuming restores the countdown; cancellation releases holds.
rid,lot,path = scenario("ENGLISH")
before = request("/wallet",session=b)["balance"]
bid_at(path,100,b)
request("/rooms/"+rid+"/lifecycle/pause",{})
rejected(lambda: bid_at(path,110,a),(409,))
time.sleep(1)
assert request("/rooms/"+rid+"/snapshot")["room"]["state"] == "PAUSED"
request("/rooms/"+rid+"/lifecycle/resume",{})
assert request("/rooms/"+rid+"/snapshot")["room"]["state"] == "LIVE"
request("/rooms/"+rid+"/lifecycle/cancel",{})
wallet = request("/wallet",session=b)
assert wallet["balance"] == before and wallet["reserved"] == 0
assert request("/rooms/"+rid+"/snapshot")["room"]["state"] == "CANCELLED"
print("Pause, resume and cancellation reservation release passed")

# Engagement and reports through authenticated HTTP.
rid = request("/rooms",{"title":"CI engagement","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})["id"]
lot = request("/rooms/"+rid+"/lots",{"title":"Report lot","description":"","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":10})["id"]
for session in (a,b):
    request("/rooms/"+rid+"/join",{"spectator":False},session)
request("/rooms/"+rid+"/anti-sniping",{"window":20,"extension":3,"limit":1})
request("/rooms/"+rid+"/chat",{"body":"Auction begins","announcement":True})
request("/rooms/"+rid+"/chat",{"body":"Ready","announcement":False},a)
rejected(lambda: request("/rooms/"+rid+"/chat",{"body":"Fake announcement","announcement":True},a))
chat = request("/rooms/"+rid+"/chat",session=b)
assert [m["body"] for m in chat] == ["Auction begins","Ready"]
request("/rooms/"+rid+"/watch",{},a)
assert any(r["id"] == rid for r in request("/rooms/watchlist",session=a))
path = "/rooms/"+rid+"/lots/"+lot
request(path+"/start",{})
deadline = request("/rooms/"+rid+"/snapshot")["lots"][0]["deadline"]
bid_at(path,100,a)
extended = request("/rooms/"+rid+"/snapshot")["lots"][0]["deadline"]
assert extended != deadline
bid_at(path,110,b)
assert request("/rooms/"+rid+"/snapshot")["lots"][0]["deadline"] == extended
settled(rid,lot)
reports = "/rooms/"+rid+"/reports"
summary = request(reports+"/summary")
assert summary["sold"] == 1 and summary["total_credits"] == 110
assert request(reports+"/results")[0]["amount"] == 110
assert [r["amount"] for r in request(reports+"/replay")] == [100,110]
with a.open(base+reports+"/results.csv",timeout=15) as response:
    import csv, io
    rows = list(csv.DictReader(io.StringIO(response.read().decode())))
    assert rows[0]["title"] == "Report lot" and rows[0]["credits"] == "110"
print("Anti-sniping cap, chat, watchlist, analytics, replay and CSV passed")

# Notifications are private, persistent and individually markable as read.
outbid = next(n for n in request("/rooms/notifications",session=a) if n["lot_id"]==lot and n["kind"]=="OUTBID")
winner_notice = next(n for n in request("/rooms/notifications",session=b) if n["lot_id"]==lot and n["kind"]=="WINNER")
assert not any(n["id"]==winner_notice["id"] for n in request("/rooms/notifications",session=a))
request("/rooms/notifications/"+winner_notice["id"]+"/read",{},a)
assert next(n for n in request("/rooms/notifications",session=b) if n["id"]==winner_notice["id"])["read_at"] is None
request("/rooms/notifications/"+outbid["id"]+"/read",{},a)
assert next(n for n in request("/rooms/notifications",session=a) if n["id"]==outbid["id"])["read_at"] is not None
print("Notification isolation and read status passed")

# Normal accounts cannot inspect administrative data or adjust credits.
for endpoint in ("/admin/overview","/admin/users","/admin/audit"):
    rejected(lambda: request(endpoint,session=a))
rejected(lambda: request("/admin/users/"+str(uuid.uuid4())+"/credits",{"requestId":str(uuid.uuid4()),"amount":100,"reason":"Unauthorized test"},a))
print("Administrative authorization passed")

# PDF export uses the same member-only settled results.
with a.open(base+reports+"/results.pdf",timeout=15) as response:
    assert response.headers.get_content_type() == "application/pdf"
    pdf = response.read()
    assert pdf.startswith(b"%PDF-") and b"%%EOF" in pdf[-100:]
print("PDF report export passed")

# Restart the application while an accepted bid remains reserved.
import subprocess
rid = request("/rooms",{"title":"Restart recovery","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})["id"]
lot = request("/rooms/"+rid+"/lots",{"title":"Persistent lot","description":"","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":20})["id"]
request("/rooms/"+rid+"/join",{"spectator":False},a)
path = "/rooms/"+rid+"/lots/"+lot
before = request("/wallet",session=a)["balance"]
request(path+"/start",{})
bid_at(path,100,a)
assert request("/wallet",session=a)["reserved"] == 100
subprocess.run(["docker","compose","restart","backend"],check=True,timeout=90)
for _ in range(90):
    try:
        with urllib.request.urlopen("http://localhost:8080/actuator/health",timeout=3) as response:
            if json.load(response)["status"] == "UP": break
    except (OSError,urllib.error.URLError): pass
    time.sleep(2)
else:
    raise AssertionError("Backend did not recover")
settled(rid,lot)
wallet = request("/wallet",session=a)
assert wallet["balance"] == before-100 and wallet["reserved"] == 0
request(path+"/settle",{})
assert request("/wallet",session=a)["balance"] == before-100
print("Backend restart, overdue settlement and exactly-once debit passed")

# Graceful Redis restart must preserve existing sessions and durable auction results.
subprocess.run(["docker","compose","restart","redis"],check=True,timeout=90)
for _ in range(60):
    try:
        if request("/wallet",session=a)["balance"] == before-100: break
    except (OSError,urllib.error.URLError): pass
    time.sleep(2)
else:
    raise AssertionError("Redis session recovery failed")
assert request("/rooms/"+rid+"/snapshot",session=a)["lots"][0]["status"] == "SOLD"
assert request("/wallet",session=a)["reserved"] == 0
print("Redis graceful restart, session persistence and settled auction recovery passed")

# Concurrent authenticated snapshot reads across independent bidder sessions.
import math
from threading import Barrier
rid = request("/rooms",{"title":"Concurrent snapshot benchmark","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})["id"]
for session in (a,b):
    request("/rooms/"+rid+"/join",{"spectator":False},session)
gate = Barrier(2,timeout=10)
def read_batch(session):
    gate.wait()
    durations = []
    for _ in range(20):
        started = time.perf_counter()
        snapshot = request("/rooms/"+rid+"/snapshot",session=session)
        assert snapshot["room"]["id"] == rid
        durations.append((time.perf_counter()-started)*1000)
    return durations
with ThreadPoolExecutor(max_workers=2) as pool:
    durations = sorted(x for batch in pool.map(read_batch,(a,b)) for x in batch)
print("Authenticated snapshot benchmark: requests=40 p95_ms=%.2f" % durations[math.ceil(len(durations)*.95)-1])
