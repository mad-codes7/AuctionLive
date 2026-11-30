# Realtime transport
Native authenticated WebSocket /ws?room=<uuid> delivers version-only invalidations via Redis Pub/Sub and committed PostgreSQL outbox. Frontend reconnects with exponential backoff and refreshes snapshots on events and every five seconds. English snapshots include recent bid amounts and sequences. Lot configuration now accepts description, base, reserve, increment and duration.
Pending: STOMP, Redis Streams replay, active session revocation, connection limits, proxy origin verification, immediate outbid release and runtime tests.
