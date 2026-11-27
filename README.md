# webhook-relay

[![CI](https://github.com/carlsum/webhook-relay/actions/workflows/ci.yml/badge.svg)](https://github.com/carlsum/webhook-relay/actions/workflows/ci.yml)

A webhook delivery service. Your systems publish events to one API; webhook-relay delivers them to
every subscribed URL, signed, with retries, and shows what happened in a dashboard.

- **Reliable delivery**: each delivery is a job on [job-queue](https://github.com/carlsum/job-queue),
  retried with exponential backoff and jitter, and marked failed after its last attempt. Failed (or
  successful) deliveries can be sent again from the dashboard.
- **All or nothing**: a message, its deliveries and their jobs are written in **one database
  transaction**, so an event is never half-published.
- **Signed webhooks** in the [Standard Webhooks](https://www.standardwebhooks.com/) format, so receivers
  can verify them with existing libraries.
- **Safe to retry**: an `Idempotency-Key` header makes a repeated publish return the original message.
- **Protected API**: API keys stored only as SHA-256 hashes, and per-client rate limiting with
  [rate-limiter](https://github.com/carlsum/rate-limiter), reported in `RateLimit-*` headers.
- **SSRF protection**: endpoints can't point the server at its own network (`localhost`, private
  ranges, cloud metadata at `169.254.169.254`), checked at registration and again before every send.
- **React dashboard**: delivery status, attempt history with response codes, endpoint management.

Java 21, Spring Boot 4, PostgreSQL 18, React 19 + TypeScript, Vite.

## Try it

Needs only Java 21 and Maven: Node.js and PostgreSQL are downloaded by the build.

```
mvn verify                 # builds the dashboard, runs all tests, packages one jar
mvn spring-boot:test-run   # starts the app in dev mode with an embedded PostgreSQL
```

Open http://localhost:8080 and sign in with the API key printed when the app starts (a new random key
each run, so no key is ever committed). Dev mode registers a demo endpoint that fails 30% of requests,
so retries show up in the dashboard. Data is discarded when the app stops.

For frontend work, also run `npm run dev` in `frontend/`: Vite serves the dashboard on port 5173 with
hot reload and forwards API calls to Spring Boot. Without a local Node.js, use the copy the build
downloaded: `frontend/node/npm run dev`.

## API

All endpoints are under `/api/v1` and need `Authorization: Bearer <api key>`. Errors are
[RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details.

```bash
# Register an endpoint (the response includes its signing secret)
curl -X POST localhost:8080/api/v1/endpoints -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" \
  -d '{"url": "https://example.com/webhooks", "eventTypes": ["order.created"]}'

# Publish an event
curl -X POST localhost:8080/api/v1/messages -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" -H "Idempotency-Key: order-42-created" \
  -d '{"eventType": "order.created", "payload": {"orderId": 42}}'
```

| Method and path | |
|---|---|
| `POST /endpoints` | Register a URL, optionally for some event types only |
| `GET /endpoints`, `GET /endpoints/{id}` | List endpoints; one endpoint includes its signing secret |
| `PATCH /endpoints/{id}` | Enable or disable: `{"enabled": false}` |
| `DELETE /endpoints/{id}` | Delete an endpoint and its deliveries |
| `POST /messages` | Publish an event (202), or replay an `Idempotency-Key` (200) |
| `GET /messages/{id}` | A message and its deliveries |
| `GET /deliveries?status=failed&before=<cursor>` | Deliveries, newest first, cursor-paginated |
| `GET /deliveries/{id}` | A delivery with its payload and every attempt |
| `POST /deliveries/{id}/retry` | Send a finished delivery again |
| `GET /stats` | Counts for the dashboard |

Each webhook is a `POST` with the event's payload as the body and these headers:

| Header | |
|---|---|
| `webhook-id` | The message ID, the same on every retry: receivers use it to drop duplicates |
| `webhook-timestamp` | Unix seconds: receivers reject old requests to stop replays |
| `webhook-signature` | `v1,` + base64 HMAC-SHA256 of `id.timestamp.body` with the endpoint's secret |

## Design notes

**Why delivery goes through a job queue in the same database.** Publishing writes the message, one
delivery per subscribed endpoint, and one job per delivery, in a single transaction. If anything fails,
none of it exists; if it commits, every delivery will be attempted. With a separate message broker, the
API would need an outbox table to avoid publishing to the broker and then failing to commit (or the
reverse).

**At-least-once, so receivers deduplicate.** A worker can deliver a webhook and crash before recording
it, and then the job runs again. Exactly-once delivery over HTTP isn't possible, so, as with Stripe and
other webhook providers, every attempt carries the same `webhook-id` and receivers drop repeats.

**Rate limiting after authentication.** Interceptors first resolve the API key to a client, then rate
limit that client, so one noisy client can't use up the limit for everyone. Idle clients' limiter
state is evicted every minute, so memory stays bounded.

**Two SSRF checks.** A URL is checked when registered (scheme, `localhost`, private IP literals), and
the host is resolved and checked again before each send, because a DNS name can change what it points
to. Redirects aren't followed, since a redirect could lead to an internal address. (A complete defense
would also pin the checked IP address for the connection; see next steps.)

**Plain SQL.** Persistence uses Spring's `JdbcClient` with hand-written SQL: the queries matter
(keyset pagination on time-ordered UUIDv7 IDs, a single statement that records an attempt and updates
its delivery, joins against the job queue to show the next retry time), so they are written out rather
than generated.

**Starting and stopping cleanly.** The delivery worker is a `SmartLifecycle` bean: it starts after the
application (including Flyway migrations) is ready, and on shutdown stops claiming work and lets
in-flight deliveries finish before the connection pool closes.

## Project layout

```
src/main/java/.../webhookrelay
  endpoints/    registering URLs, signing secrets, SSRF checks
  messages/     publishing events, idempotency keys
  deliveries/   delivery jobs, HTTP sending and signing, attempt history, retries
  web/          API key auth, rate limiting, error responses
  dev/          dev-mode demo receiver and seed data
src/main/resources/db/migration   Flyway migrations (the job queue's table and the app's)
frontend/                          React dashboard (Vite + TypeScript)
```

## Possible next steps

- Pin each connection to the IP address that passed the SSRF check
- Per-endpoint secret rotation, with both secrets valid during a grace period
- A circuit breaker per endpoint, so a dead endpoint stops consuming retries
- Retention: delete old messages and attempts
- Metrics (Micrometer) for delivery latency and failure rate per endpoint
- A Dockerfile and a docker-compose setup with PostgreSQL

## License

[MIT](LICENSE)
