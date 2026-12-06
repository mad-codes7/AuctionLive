# AuctionLive

Real-time, multi-mode auction platform using virtual credits only.

## Features

- Eight auction modes: English, IPL, Dutch, Reverse, Sealed, Vickrey, Silent and Multi-unit.
- Public and private rooms, invitations, spectator access and lot management.
- Server-authoritative bids, reservations, automatic settlement and wallet ledger.
- STOMP WebSocket updates, chat, notifications, watchlists and automatic bidding.
- Analytics, replay, CSV and PDF results.
- Email verification, account recovery, profile and session management.
- Administrative account controls and audit logs.
- Responsive Apple Minimal and Obsidian themes.

## Technology

React, TypeScript, Vite, Java 21, Spring Boot, PostgreSQL, Redis, Nginx, Docker Compose and GitHub Actions.

## Run locally

Install Git and Docker Desktop (or Docker Engine with Compose).

```sh
git clone https://github.com/mad-codes7/AuctionLive.git
cd AuctionLive
```

Copy .env.example to .env (PowerShell: Copy-Item .env.example .env; Linux/macOS: cp .env.example .env). Set a unique local POSTGRES_PASSWORD in .env.

```sh
docker compose up -d --build
docker compose ps
```

Open http://localhost:8080 and register. Open http://localhost:8025 to retrieve the local verification email. Verify the account and sign in. New accounts receive 50,000 virtual credits by default.

For logs: docker compose logs -f backend

Stop without deleting data: docker compose down

Do not use docker compose down -v unless you intend to erase local database and Redis volumes.

## Demo

Register and verify two accounts using separate browser profiles. Create a public English room, add a lot, join as the second account, start the lot and submit a bid. Wait for settlement, inspect the wallet and download results.

## Verification

[GitHub Actions](https://github.com/mad-codes7/AuctionLive/actions) runs backend and frontend builds, Docker runtime integration, restart recovery, baseline load tests and basic browser smoke tests.

See [requirements tracker](docs/REQUIREMENTS_TRACKER.md) and [deployment guide](docs/DEPLOYMENT.md).

## Scope

No real money or payment processing. Local demo deployment is supported; public production deployment, complete multi-user browser acceptance, authorized admin acceptance and full-scale authenticated bidding performance are not yet verified.

### IPL 2027 auction catalogue

New IPL rooms default to all 282 players in the [official BCCI auction list](https://www.iplt20.com/news/article/tata-ipl-2027-player-auction-list-announced), in the published order across 39 sets. Reserve prices are in lakh rupees; bidding increments and the eight-team format are simulator rules. Hosts can start with any subset of sets. Existing rooms keep their previously saved players.
