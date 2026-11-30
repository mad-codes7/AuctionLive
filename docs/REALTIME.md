# Realtime transport
Initial native WebSocket endpoint /ws?room=<uuid> sends version-only invalidations to authenticated room members. Redis Pub/Sub relays committed outbox events across instances. Membership is rechecked before delivery. Snapshot polling remains the recovery path. Publication is at-least-once on retries, and Pub/Sub is not durable.
Pending: frontend socket integration, STOMP, Redis Streams replay, session revocation on existing sockets, connection limits, proxy origin verification, integration/load tests. No runtime verification yet.
