# Architecture

```mermaid
flowchart LR
  B[React client] -- REST --> A[Spring Boot, N instances]
  B <-- WebSocket --> A
  A <--> M[(MongoDB)]
  A -- publish --> R[(Redis: pub/sub, locks, rate limit)]
  R -- every frame --> A
  A -. async, optional .-> L[LLM API]
```

## Data model
| Collection | Contents | Indexes |
|---|---|---|
| users | email, BCrypt hash, name, role | unique email |
| matches | scoreboard, lastSeq, batters on strike | _id |
| balls | one per delivery, with score totals after it | unique (matchId, seq); TTL on expireAt |
| predictions | pick, result, points | unique (matchId, innings, overNum, userId) |
| chat | approved messages | (matchId, at) |

## How reconnect replay works
The client reconnects with `since=<last seq seen>`. The server registers the socket first, buffering live
frames, then sends stored balls with `seq > since` in order (500 per query), then flushes the buffer,
dropping anything already sent. If a later live ball skips a number, the missing balls are read from MongoDB
first. The client also ignores any `seq` it has already seen.

## How hallucination is prevented
- "Ask the match" uses no model. Numbers are computed from stored balls and put into fixed sentences.
  Any unrecognised word, or an incomplete innings in storage, produces a refusal.
- Commentary is generated from a one-line event with no statistics, and lines containing digits are dropped.
  This stops invented numbers, not every invented detail. The template line is the fallback.

## Trade-offs
- A Redis lock per match keeps `seq` monotonic and prevents predictions racing the first ball of an over.
- The ball and match writes are not a transaction; the next ball repairs the scoreboard from the last ball.
- Pub/sub is at-most-once. Ball gaps are filled from MongoDB; a lost chat frame reappears on reload.
- Scoring runs inline after the over. A crash at that moment leaves picks unscored (no retry job yet).
- The LLM moderator fails open: if it is slow, only the word list applies.
- JWTs cannot be revoked before they expire (7 days).

## What breaks first at 100,000 fans
1. WebSocket fan-out: each instance sends on one Redis listener thread, so latency grows with sockets
   per instance. Fix: per-room send workers, more instances, or a dedicated gateway.
2. Reconnect storms: every socket queries MongoDB for replay. Fix: cache recent balls in Redis, add jitter.
3. Leaderboard: recomputed from all scored picks every over. Fix: a Redis sorted set.
4. Redis as a single node, and the unthrottled `/ask` and auth endpoints.
