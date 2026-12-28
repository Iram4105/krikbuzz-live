<div align="center">

<img src="assets/krikbuzz-banner.svg" alt="Krikbuzz Live — Every ball. Every moment." width="100%" />

# Krikbuzz Live

### A real-time cricket match centre

[![Live demo](https://img.shields.io/badge/Live%20Demo-Open%20Krikbuzz-0b7a57?style=for-the-badge)](https://krikbuzz-live-b78l.onrender.com/)
[![CI](https://github.com/Iram4105/krikbuzz-live/actions/workflows/ci.yml/badge.svg)](https://github.com/Iram4105/krikbuzz-live/actions/workflows/ci.yml)
[![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)](https://www.oracle.com/java/technologies/downloads/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4-6DB33F?logo=springboot)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-149eca?logo=react)](https://react.dev/)

</div>

**A real-time cricket match centre** built with Java 21, Spring Boot 3.4, WebSockets, MongoDB, Redis, React and Vite. Fans can follow a live demo match, make over predictions, chat, view a leaderboard and ask match-related questions.

- **Live demo:** https://krikbuzz-live-b78l.onrender.com/
- **Repository:** https://github.com/Iram4105/krikbuzz-live

## Project summary

Krikbuzz Live streams ball-by-ball cricket updates and a live scoreboard to connected fans.
Fans can predict the run bucket for an upcoming over, participate in match chat and compete on a points leaderboard.
The backend uses persistent match data and WebSocket updates, with Redis support for coordination and cross-instance messaging.

## Features

| Area | What it does | Status |
|---|---|---|
| Authentication & roles (M1) | Fan signup/login, seeded admin, role-protected admin actions, password hashing and JWT authentication | Implemented; local contract tests reported passing |
| Live match feed (M2) | Match score, innings, overs, run rate and ball-by-ball events | Live demo verified through production API |
| Realtime (M3) | WebSocket live updates and replay from a sequence cursor | Implemented; 50-client local fan-out test reported passing |
| Predictions (M4) | 0–5, 6–10 and 11+ buckets; one pick per fan/over; exact/adjacent scoring; leaderboard | Implemented; recovery/concurrency improvements are in an open PR and require test validation |
| Fan chat (M5) | Realtime chat, rate limiting and abuse moderation | Implemented; local contract tests reported passing |
| Grounded match Q&A (M6) | Match questions answered from stored match data; unsupported questions are refused | Implemented with rule-based answers |
| Product quality (M7) | Responsive client, loading/empty states and cached last score | Implemented; offline cache is not a full PWA |
| Redis coordination (G1) | Redis-backed match coordination and messaging | Implemented; two-instance production behaviour still needs independent verification |

## Submission checklist and evaluator quick start

- Repository visibility: public.
- Repository creation date: 22 December 2026 (verify this satisfies the event unlock timestamp in the official brief).
- Environment template: [`.env.example`](.env.example) (copy to your local environment; never put real values in Git).
- Test login accounts: seeded from `ADMIN_EMAIL` / `ADMIN_PASSWORD` and `FAN_EMAIL` / `FAN_PASSWORD`; use the evaluator credentials supplied privately by the project owner. No real passwords are published here.
- Evaluator should open the live URL in an incognito/private window and verify signup/login, live match feed, prediction, chat and Ask Match.

### Exact API contract (keep paths and method names unchanged)

- `GET /api/health`
- `POST /api/auth/signup`
- `POST /api/auth/login`
- `GET /api/matches`
- `GET /api/matches/{id}/balls?since={seq}`
- `POST /api/matches/{id}/simulate`
- `POST /api/matches/{id}/predictions`
- `GET /api/matches/{id}/leaderboard`
- `GET /api/matches/{id}/chat`
- `POST /api/matches/{id}/chat`
- `POST /api/matches/{id}/ask`

The WebSocket route and event/message names are defined in `WebSocketConfig`, `MatchSocketHandler` and `MatchHubService`; retain the exact existing route and payload contract when modifying realtime functionality. See [ARCHITECTURE.md](ARCHITECTURE.md).

## Production deployment

The application is deployed at:

https://krikbuzz-live-b78l.onrender.com/

Production checks performed on 27 December 2026 from a local Windows CMD session:

| Check | Observed result |
|---|---|
| `GET /api/health` | HTTP 200; `{"status":"ok"}` |
| `GET /api/matches` | HTTP 200; valid JSON containing the `demo` match |
| Root page `HEAD /` | HTTP 200 |
| Match sequence | `lastSeq` increased from 3786 to 3791 across five observations |
| Browser live feed | User verified that the live commentary/feed continued updating |

These checks confirm the deployment responded at the time tested; they do not guarantee uninterrupted availability. Render Free instances may spin down after inactivity, causing cold-start delays.

## Tech stack

- **Backend:** Java 21, Spring Boot 3.4, Spring WebSocket, Spring Data MongoDB, Spring Data Redis
- **Frontend:** React, Vite
- **Data/services:** MongoDB, Redis
- **AI integrations:** Configurable LLM provider for commentary/moderation
- **Deployment:** Docker, Render

## Run locally (Windows CMD)

### Prerequisites

- JDK 21
- Maven
- Node.js and npm
- Docker Desktop (for local MongoDB/Redis), or accessible MongoDB and Redis instances

### 1. Start data services

From the repository root:

```cmd
docker compose up -d
```

### 2. Configure environment variables

Set values in the same CMD window. Use your own strong secret and local/hosted service URLs.

```cmd
set "JWT_SECRET=replace-with-a-long-random-secret-at-least-32-characters"
set "ADMIN_EMAIL=admin@example.com"
set "ADMIN_PASSWORD=replace-with-a-local-admin-password"
set "FAN_EMAIL=fan@example.com"
set "FAN_PASSWORD=replace-with-a-local-fan-password"
set "LLM_API_KEY="
```

Configure the variables documented in [`.env.example`](.env.example), including `MONGODB_URI`, `REDIS_URL`, and the selected LLM provider/model variables if your environment requires them. Do not commit real passwords, tokens, API keys or production connection strings.

Spring does not automatically load a plain `.env` file; export variables in the shell or configure them in your deployment platform.

### 3. Start backend

```cmd
mvn -f backend\pom.xml spring-boot:run
```

### 4. Start frontend (second CMD window)

```cmd
cd client
npm install
npm run dev
```

Open the Vite URL printed in the terminal (normally http://localhost:5173).

## Tests

Run backend unit tests:

```cmd
mvn -f backend\pom.xml test
```

With the backend running and test environment configured, run contract tests:

```cmd
node --test tests\contract.test.mjs
```

Run the 50-client WebSocket fan-out script:

```cmd
node tests\fanout.mjs
```

The contract test creates disposable fan accounts and test records. Use a dedicated test database/match; do not point destructive or data-generating tests at production unless you have explicitly reviewed their effects.

**Test evidence note:** The project developer reported that the existing contract suite (8 tests) and 50-client fan-out test passed locally. These results have not been independently rerun as part of this README update. The fan-out script measures client-to-client receive spread; it is not a complete publish-to-client latency benchmark and does not, by itself, prove two-instance Redis fan-out.

## Demo accounts

The backend seeds accounts from `ADMIN_EMAIL` / `ADMIN_PASSWORD` and `FAN_EMAIL` / `FAN_PASSWORD`. Configure disposable reviewer credentials in the deployment environment and share them with reviewers through the hackathon's private channel, not in this public README. Public signup creates a fan account; it cannot create an admin.

## API and implementation notes

- Prediction `over` values are zero-based, matching `overNum` on ball records.
- Demo innings numbers increase as the simulator loops.
- Demo ball history expires after 24 hours; replay is limited to the retained history.
- Offline scorecard support uses a localStorage cache. It is not a full installable PWA or a complete offline application.
- Ask Match uses deterministic, rule-based answers over stored match data; it is not an unrestricted LLM chat interface.
- Commentary may fall back to template text when the configured LLM provider is unavailable or rate-limited.
- LLM provider rate limiting (HTTP 429) was observed in production logs on 27 December 2026. The live match feed continued to update during the browser check.

## Architecture and trade-offs

See [ARCHITECTURE.md](ARCHITECTURE.md) for the component overview, data model, realtime replay approach, Redis coordination and scaling trade-offs.

Known engineering considerations include recovery of prediction scoring after an interrupted process, Redis lock lease expiry, and the need to validate two-instance fan-out under a real shared Redis deployment. A prediction-scoring recovery and concurrency improvement is under review in [PR #1](https://github.com/Iram4105/krikbuzz-live/pull/1); do not treat those proposed changes as production-tested until CI/local tests pass and the PR is merged.

## AI usage log

- AI coding assistance (Claude/ChatGPT): used to help draft and revise implementation, tests and documentation based on the project specification.
- Runtime AI integrations: configurable LLM provider for generated commentary and chat moderation. Provider availability and rate limits can affect generated responses.
- Project author: review generated changes, validate behaviour, and remain responsible for the final implementation and submission.

## Security

- Never commit `.env` files, credentials, API keys, JWT secrets or production database URLs.
- Use a strong, unique production `JWT_SECRET`; do not rely on development fallback values.
- Use disposable reviewer accounts and rotate their passwords after judging.
