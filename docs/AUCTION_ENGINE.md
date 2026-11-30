# English auction engine
Initial transactional endpoints: POST /api/v1/rooms/{roomId}/lots/{lotId}/start, /bids, /settle. Bid body: requestId (UUID), amount (integer credits).
Room lock serializes same-room operations; wallet locks prevent overspending across rooms. Settlement locks wallets in UUID order. Bid requests are idempotent. Server database clock determines deadline. Outbox version increments in the same transaction.
Interim limitations: all participants' latest bids remain reserved until settlement; release on outbid is pending. Settlement requires owner action after expiry; automatic scheduler, cancellation, pause, other modes, websocket relay and frontend integration are pending. No runtime tests yet.
