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
def request(path, body=None):
    headers = {}
    if body is not None:
        csrf = request("/auth/csrf")
        headers = {"Content-Type": "application/json", csrf["headerName"]: csrf["token"]}
    with client.open(urllib.request.Request(base+path, data=None if body is None else json.dumps(body).encode(), headers=headers), timeout=15) as response:
        raw = response.read()
        return json.loads(raw) if raw else None

email = "ci-"+uuid.uuid4().hex+"@example.com"
credentials = {"email":email,"password":"RuntimeTest123!"}
request("/auth/register",credentials)
request("/auth/verification/request",{"email":email})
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
request("/auth/verification/confirm",{"token":token})
request("/auth/login",credentials)
assert request("/me")["email"] == email
wallet = request("/wallet")
assert wallet["balance"] == 50000 and wallet["reserved"] == 0
room = request("/rooms",{"title":"CI auction","mode":"ENGLISH","visibility":"PUBLIC","participantLimit":10})
rid = room["id"]
request("/rooms/"+rid+"/lots",{"title":"CI lot","description":"Smoke test","basePrice":100,"reserve":100,"increment":10,"quantity":1,"durationSeconds":10})
snapshot = request("/rooms/"+rid+"/snapshot")
assert snapshot["lots"], "Lot not persisted"
print("Runtime smoke passed")
