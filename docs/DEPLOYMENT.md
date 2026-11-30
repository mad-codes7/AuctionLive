# Deployment and operations

## Local environment

Use Docker Compose from the repository root. Configure .env from .env.example. Keep database credentials outside Git. The frontend and Mailpit ports bind to loopback; PostgreSQL and Redis are internal services.

## Health and troubleshooting

- docker compose ps
- docker compose logs --tail=100 backend
- curl http://localhost:8080/actuator/health
- docker compose restart backend

PostgreSQL stores authoritative auction state. Redis uses an append-only file with every-second synchronization and a persistent volume. Graceful backend and Redis restart tests passed CI; abrupt crash and prolonged outage recovery are not yet established.

## Data protection

Keep pgdata and redisdata volumes. Use tested PostgreSQL backups and restore procedures before storing important data. Redis persistence is not a substitute for database backups. Never run volume deletion against an environment containing data you need.

## Public deployment checklist (not yet verified)

- Configure TLS and a trusted public origin.
- Replace Mailpit with a production email provider and validate delivery.
- Configure secrets securely and review cookie, proxy and origin settings.
- Establish backup, restore, monitoring and alerting procedures.
- Provision administrators through an authorized operational process.
- Complete full browser acceptance, security review and authenticated bidding load tests.
- Validate the deployment in a staging environment before exposing it publicly.

This repository currently provides a local demonstration environment, not a certified production service.
