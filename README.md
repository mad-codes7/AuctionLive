# AuctionLive
Real-time multi-mode virtual-credit auctions.

## Development status
Initial infrastructure scaffold only. Authentication and auction workflows are not implemented. Build and runtime verification pending.

## Proposed local setup
Install Docker with Compose, copy .env.example to .env, choose a local database password, then run:
```sh
docker compose up --build -d
docker compose ps
```
Open http://localhost:8080 (default). The foundation screen checks actual backend health.
See docs/REQUIREMENTS_TRACKER.md for outstanding scope.
