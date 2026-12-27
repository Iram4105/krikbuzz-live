# Krikbuzz Live — Architecture

## System overview

```mermaid
flowchart TB
  Fan[Fan browser: React + Vite]
  Admin[Admin browser]
  API[Spring Boot REST API]
  WS[WebSocket endpoint]
  Mongo[(MongoDB)]
  Redis[(Redis)]
  LLM[Configured LLM provider]

  Fan -->|HTTP /api/auth, /api/matches| API
  Admin -->|JWT-protected admin actions| API
  Fan <-->|WebSocket match feed| WS
  WS --> API
  API <--> Mongo
  API <--> Redis
  API -. optional commentary / moderation .-> LLM
```

The React client uses REST for account actions, match snapshots, predictions, chat and Ask Match. It uses a WebSocket connection for live match events and reconnect replay. Spring Boot owns authorization and business rules. MongoDB stores durable match and fan data. Redis provides coordination, locks, rate limiting and pub/sub support. The LLM provider is optional; template commentary is used as a fallback.

## Required HTTP endpoints

The endpoint paths and HTTP method names below are the implemented API contract. Keep these paths stable for the client and evaluator.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` | Health response |
| POST | `/api/auth/signup` | Create a fan account |
| POST | `/api/auth/login` | Authenticate and issue JWT |
| GET | `/api/matches` | List match snapshots |
| GET | `/api/matches/{id}/balls?since={seq}` | Fetch balls after a sequence |
| POST | `/api/matches/{id}/simulate` | Admin-only: bowl the next demo ball |
| POST | `/api/matches/{id}/predictions` | Submit a fan prediction |
| GET | `/api/matches/{id}/leaderboard` | Read scored leaderboard |
| GET | `/api/matches/{id}/chat` | Read recent chat |
| POST | `/api/matches/{id}/chat` | Send a moderated chat message |
| POST | `/api/matches/{id}/ask` | Ask a grounded match question |

WebSocket endpoint and message/event names are defined by `WebSocketConfig`, `MatchSocketHandler` and `MatchHubService`; keep their existing names and payload fields unchanged when extending the protocol. Ball events use monotonically increasing `seq` values.

## Data model

| Collection / model | Important fields | Purpose / indexes |
|---|---|---|
| `users` / `User` | email, passwordHash, name, role | Accounts; unique email |
| `matches` / `MatchDoc` | _id, innings, runs, wickets, legalBalls, lastSeq, status | Current scoreboard snapshot |
| `balls` / `BallDoc` | matchId, innings, overNum, ballInOver, seq, eventLabel, totals, expireAt | Immutable delivery/event history; unique (matchId, seq); TTL on expireAt |
| `predictions` / `Prediction` | matchId, innings, overNum, userId, bucket, scored, points | Fan picks and score; unique (matchId, innings, overNum, userId) |
| `chat` / `ChatDoc` | matchId, userId, name, text, at | Approved chat messages |

## Reconnect and replay

The client reconnects with `since={last sequence seen}`. The server registers the socket and buffers new live frames, reads stored balls with `seq > since` in ascending order, then flushes buffered frames while dropping duplicates. If a live event reveals a sequence gap, missing balls are read from MongoDB first. The client also ignores any sequence it has already processed. Replay is limited by the retention window because demo balls expire after 24 hours.

## Prediction lifecycle

A fan submits one of the exact buckets `0-5`, `6-10` or `11+` for an eligible over. The backend checks authentication, role, innings/over eligibility and whether the over has started. A per-match Redis lock coordinates prediction insertion with the ball simulator, and a unique MongoDB index on (matchId, innings, overNum, userId) is the final duplicate guard.

Scoring is 10 points for an exact bucket, 3 for an adjacent bucket and 0 otherwise. The current main-branch implementation invokes scoring when the over/innings completes. **A crash between persisting the final ball and completing scoring can leave picks unscored.** A recovery/concurrency improvement is proposed in PR #1 and is not part of main until reviewed, tested and merged.

## Grounded answers and AI fallback

- Ask Match uses stored match/ball data and fixed response rules; it does not use an unrestricted model to invent match statistics. Unsupported questions are refused.
- Commentary generation receives a ball event rather than a full statistical context. Generated lines containing digits are dropped. This limits fabricated numeric claims but does not guarantee every descriptive detail is factual.
- If the LLM provider is unavailable or rate-limited, template commentary is used. Provider HTTP 429 responses were observed during production log review on 27 December 2026.
- Chat moderation has a bounded word-list fallback; the current implementation's LLM moderation failure mode should be treated as a known limitation.

## Trade-offs and known limitations

- A Redis lock per match coordinates sequence assignment, simulator operations and prediction eligibility. The configured lock lease can expire during a long operation; lease renewal or fencing tokens would provide stronger protection.
- Ball and match writes are not a single database transaction. The next ball can repair the scoreboard from the previous persisted ball.
- Redis pub/sub is at-most-once. Ball gaps are recovered from MongoDB; a missed chat event is visible again after history reload.
- Prediction scoring currently runs inline after the over. A process interruption at that point can leave predictions unscored; see the recovery limitation above.
- JWTs cannot be revoked before their seven-day expiry.
- The LLM moderator can fail open when slow; the word-list fallback is not equivalent to robust model moderation.
- Offline scorecard support is a localStorage cache, not a complete PWA.
- Demo ball history expires after 24 hours.

## Scaling considerations at 100,000 fans

1. **WebSocket fan-out:** sending from a single Redis listener thread can increase latency as sockets per instance grow. Use per-room send workers or a dedicated realtime gateway and horizontal instances.
2. **Reconnect storms:** reconnects can create many MongoDB replay queries. Cache recent events in Redis and add reconnect jitter.
3. **Leaderboard reads:** recomputing totals from all scored picks becomes expensive. Maintain an incrementally updated Redis sorted set or materialized leaderboard.
4. **Shared infrastructure:** use highly available Redis and MongoDB deployments, connection pooling, backpressure, per-user limits and monitoring.
5. **API abuse:** rate-limit authentication and Ask Match endpoints and add request-size/time limits.
