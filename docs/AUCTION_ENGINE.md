# English auction engine
POST /api/v1/rooms/{roomId}/lots/{lotId}/start, /bids, /settle. Bid body: requestId (UUID), amount (integer credits).
Room lock serializes same-room operations; wallet locks prevent overspending across rooms. Settlement locks wallets in UUID order. Bid requests are idempotent. Database clock determines deadline. Outbox version increments in the same transaction.
A scheduled task scans persisted expired English lots every second and retries failures; settlement is idempotent under the room lock. Owner settlement remains available.
Limitations: all participants' latest bids remain reserved until settlement; immediate outbid release, cancellation, pause, other modes, websocket relay and frontend integration pending. Runtime and restart tests pending.
