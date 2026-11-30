"""Production-shaped smoke test for the IPL-only auction flow."""
import json, time, urllib.request, http.cookiejar, uuid
base="http://localhost:8080/api/v1"
def session():
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def request(path,body=None,client=None):
    client=client or host
    headers={}
    if body is not None:
        csrf=request("/auth/csrf",client=client)
        headers={"Content-Type":"application/json",csrf["headerName"]:csrf["token"]}
    with client.open(urllib.request.Request(base+path,data=None if body is None else json.dumps(body).encode(),headers=headers),timeout=20) as response:
        raw=response.read()
        return json.loads(raw) if raw else None
def account(client):
    email="ipl-ci-"+uuid.uuid4().hex+"@example.com"
    credentials={"email":email,"password":"RuntimeTest123!"}
    request("/auth/register",credentials,client)
    request("/auth/login",credentials,client)
    assert request("/me",client=client)["email"]==email
    return request("/me",client=client)
host=session();guest=session()
owner=account(host);player=account(guest)
room=request("/rooms",{"title":"IPL CI Auction","mode":"IPL","visibility":"PUBLIC","participantLimit":20})
rid=room["id"]
request("/rooms/"+rid+"/join",{"spectator":False},guest)
members=request("/rooms/"+rid+"/manage/participants",client=host)
ids={m["email"]:m["id"] for m in members}
setup=request("/rooms/"+rid+"/ipl/franchises",{"assignments":[{"userId":ids[owner["email"]],"franchise":"Chennai Super Kings"},{"userId":ids[player["email"]],"franchise":"Mumbai Indians"}]},host)
assert setup["teamCount"]==8 and setup["humanTeams"]==2 and setup["botTeams"]==6,setup
teams=request("/rooms/"+rid+"/teams",client=host)
assert len(teams)==8 and sum(1 for t in teams if t["bot"])==6
lot=request("/rooms/"+rid+"/lots",{"title":"Cameron Green","description":"2026 auction pool smoke test","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":20,"playerCategory":"ALL-ROUNDER"})
lotid=lot["id"]
request("/rooms/"+rid+"/lots/"+lotid+"/start",{},host)
seen_bot=False
for _ in range(18):
    snap=request("/rooms/"+rid+"/snapshot",client=host)
    bids=snap.get("bids",{}).get(lotid,[])
    if any(b["bidder_id"] not in (ids[owner["email"]],ids[player["email"]]) for b in bids):
        seen_bot=True;break
    time.sleep(1)
assert seen_bot,"AI franchises did not place a counterbid"
assert len(request("/rooms/"+rid+"/squads",client=host))==0
print("IPL-only registration, 8 franchises, 6 AI teams and AI bidding passed")
