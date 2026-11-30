"""Local Docker HTTP concurrency benchmark; no external targets."""
import concurrent.futures
import json
import math
import time
import urllib.request
from threading import Barrier

URL = "http://localhost:8080/actuator/health"
CLIENTS = 100
ROUNDS = 5
barrier = Barrier(CLIENTS, timeout=30)

def client(_):
    samples = []
    barrier.wait()
    for _ in range(ROUNDS):
        start = time.perf_counter()
        ok = False
        try:
            with urllib.request.urlopen(URL, timeout=10) as response:
                ok = response.status == 200 and json.load(response)["status"] == "UP"
        except (OSError, ValueError):
            pass
        samples.append((1000 * (time.perf_counter() - start), ok))
    return samples

start = time.perf_counter()
with concurrent.futures.ThreadPoolExecutor(max_workers=CLIENTS) as pool:
    samples = [sample for batch in pool.map(client, range(CLIENTS)) for sample in batch]
elapsed = time.perf_counter() - start
latencies = sorted(x[0] for x in samples)
def percentile(p):
    return round(latencies[math.ceil(len(latencies)*p)-1], 2)
result = {"endpoint": "/actuator/health", "clients": CLIENTS,
          "requests": len(samples), "errors": sum(not x[1] for x in samples),
          "p50_ms": percentile(.50), "p95_ms": percentile(.95),
          "p99_ms": percentile(.99), "requests_per_second": round(len(samples)/elapsed, 2)}
with open("load-results.json", "w") as f:
    json.dump(result, f, indent=2)
print(json.dumps(result, indent=2))
assert result["errors"] == 0, "Concurrent health requests failed"
