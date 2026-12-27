# Krikbuzz Live

Real-time cricket match centre: Spring Boot (Java 21), MongoDB, Redis, React.

## Run locally (PowerShell)
    docker compose up -d
    $env:JWT_SECRET="a-long-random-string-at-least-32-chars"
    $env:ADMIN_EMAIL="admin@example.com"; $env:ADMIN_PASSWORD="choose-one"
    $env:FAN_EMAIL="fan@example.com";     $env:FAN_PASSWORD="choose-one"
    $env:LLM_API_KEY=""   # optional
    mvn -f backend\pom.xml spring-boot:run

Second terminal:

    cd client
    npm install
    npm run dev      # http://localhost:5173

Spring does not read `.env` files; set the variables in the shell or on the host.

## Test
    mvn -f backend\pom.xml test
    node --test tests/contract.test.mjs     # server must be running
    node tests/fanout.mjs

Two instances (G1): start a second backend with `$env:PORT="8081"`, then run the tests with `$env:BASE_URL`.

## Deploy
The root `Dockerfile` builds client and server into one service. Deploy it on an always-on host that supports
WebSockets, with MongoDB Atlas and a hosted Redis. Set `MONGODB_URI`, `REDIS_URL` (`rediss://...` for TLS),
`JWT_SECRET`, `ADMIN_*`, `FAN_*`, `LLM_*`. Sleeping free tiers stop the demo feed.

## Test logins
Seeded from `ADMIN_EMAIL`/`ADMIN_PASSWORD` and `FAN_EMAIL`/`FAN_PASSWORD`. Share the values with
reviewers privately. Signup always creates a `fan`.

## API notes
- `over` in predictions is 0-based (same as `overNum` on balls).
- Demo innings numbers keep increasing on each loop.
- Demo balls expire after 24 hours so a free database does not fill up; replay covers that window.

## Feature status
Code is written for M1-M7, the demo simulator and G1. At the time of writing only the client build and
script syntax had been checked: the Java had not been compiled against Spring, and no end-to-end test had run.
Update this section after running the tests above. The offline scorecard is a localStorage cache, not a PWA.

## AI usage log
- Claude (Anthropic): wrote and revised backend, client, tests and docs from my specification.
- Runtime AI (optional): commentary and chat moderation through Gemini, Groq or OpenRouter.
- Add your own review and changes here.
