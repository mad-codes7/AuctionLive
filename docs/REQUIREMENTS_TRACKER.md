# Requirements tracker

Implementation is not equivalent to acceptance. Evidence below refers to completed CI runs, not merely authored tests.

| Phase | Verified evidence | Remaining acceptance |
|---|---|---|
| 1 Foundation | Registration, verification, basic browser theme persistence (46397808763) | Profile and recovery edge cases, accessibility audit |
| 2 Core auction | Concurrent bid, wallet reservation, settlement and idempotency (46396200465) | Full management UI acceptance |
| 3 Realtime and IPL | STOMP delivery (46387061654), IPL allocation (46395351393) | Full reconnect and spectator browser workflow |
| 4 Modes | All eight modes, including Dutch (46395836986) | Additional mode-specific edge cases |
| 5 Advanced | Auto-bid/lifecycle (46396200465), engagement and CSV (46396409520), notification isolation (46396564579), PDF (46396792179) | Complete browser acceptance |
| 6 Readiness | Admin access denial (46396564579), basic browser smoke (46397808763), backend restart (46399306190), graceful Redis restart (46400264232) | Authorized admin operations, abrupt outage recovery, authenticated load, deployment |

## Administrative acceptance checklist

- Non-admin access denial: verified.
- Authorized overview, user pagination and audit retrieval: pending.
- Credit adjustment: verify positive and negative amounts, identical request replay, conflicting replay and protection of reserved credits.
- Account suspension: verify existing sessions are revoked, new login is denied and reactivation restores access.
- Self-suspension prevention and audit reason validation: pending.
- Run privileged acceptance checks only against a disposable local test database.

## Performance

The 100-client health benchmark and two-session authenticated snapshot benchmark are authored; results are pending. Neither establishes the target of 100 concurrent authenticated bidders or P95 bid latency below 500 ms.

No production-readiness claim until all specification acceptance criteria are evidenced.
