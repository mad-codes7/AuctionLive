# AuctionLive
Real-time multi-mode virtual-credit auctions.
## Status
Infrastructure and basic account/session/wallet flows authored; build and runtime verification pending. Email verification, password reset, rate limiting, roles and auction workflows are not implemented yet.
## Proposed local setup
Install Docker with Compose, copy .env.example to .env, choose a local database password, then run docker compose up --build -d.
Open http://localhost:8080 (default). New accounts receive 50,000 virtual credits as a provisional local demo grant. Do not expose this development build publicly.
See docs/REQUIREMENTS_TRACKER.md for outstanding scope.
