# AI Support-Ticket Triage Service

A Spring Boot REST API that classifies support tickets with Claude:
submit a ticket's subject and body, get back a schema-guaranteed
`{category, priority, sentiment, suggestedReply}` JSON object — never a
malformed or half-parsed response. A second endpoint processes an entire
ticket backlog through the Message Batches API instead of one call per
ticket, at half the per-token cost.

Built with Java 21, Spring Boot 3, the official
[`anthropic-java`](https://github.com/anthropics/anthropic-sdk-java) SDK.

## Why this project exists

The other four projects in this portfolio
([distributed-url-shortener](https://github.com/Sanamuni123/distributed-url-shortener),
[distributed-cache](https://github.com/Sanamuni123/distributed-cache),
[distributed-autocomplete](https://github.com/Sanamuni123/distributed-autocomplete),
[distributed-task-scheduler](https://github.com/Sanamuni123/distributed-task-scheduler))
are all classic distributed-systems/DSA interview topics. This one is
deliberately different: it demonstrates production LLM integration —
the part of "AI engineering" that isn't a Jupyter notebook. The two
things that matter most for a backend calling an LLM in production are
covered here: **never trust free-form text parsing** (structured outputs)
and **don't pay per-request prices for bulk work** (Message Batches).

## Architecture

```
                 ┌────────────────────────┐
   HTTP  ──────▶ │   TriageController      │
                 └───────────┬────────────┘
                             │
                 ┌───────────▼────────────┐
                 │   ClaudeTriageService    │  ← all business logic:
                 │  (JSON parsing, batch    │    schema building, response
                 │   orchestration)         │    mapping, status checks
                 └───────────┬────────────┘
                             │  ClaudeGateway (interface)
                 ┌───────────▼────────────┐
                 │  AnthropicClaudeGateway  │  ← the only class that
                 │  (com.anthropic.* SDK)   │    imports com.anthropic.*
                 └───────────┬────────────┘
                             │
                      Claude API (claude-haiku-4-5)
```

## Design decisions & trade-offs

### 1. The Anthropic SDK sits behind a `ClaudeGateway` port

[`ClaudeGateway`](src/main/java/com/sanamuni/triage/gateway/ClaudeGateway.java)
is a small interface I own; [`AnthropicClaudeGateway`](src/main/java/com/sanamuni/triage/gateway/AnthropicClaudeGateway.java)
is the only class in the codebase that touches `com.anthropic.*` types.
`ClaudeTriageService` depends on the interface, not the SDK.

**Why:** third-party SDK response types (`Message`, `MessageBatch`,
`MessageBatchIndividualResponse`, ...) are deep, builder-constructed
object graphs I don't control — mocking them directly in tests would be
brittle and would couple every test to the SDK's internal shape. Isolating
the SDK behind a port I define means the entire service layer (schema
construction, JSON parsing, batch status/result mapping) is unit-tested
against a plain Mockito mock of my own interface, with zero network
calls and zero SDK-shaped test fixtures. It also means a future SDK
version bump, or even swapping providers, only touches one class.

### 2. Structured outputs via a raw JSON schema, not free-form prompting

[`AnthropicClaudeGateway.buildOutputConfig`](src/main/java/com/sanamuni/triage/gateway/AnthropicClaudeGateway.java)
builds an `OutputConfig`/`JsonOutputFormat` schema (`type`, `properties`,
`required`, `additionalProperties: false`) and passes it on every request.
Claude's response is then guaranteed to parse into
[`TriageResult`](src/main/java/com/sanamuni/triage/api/dto/TriageResult.java)
via plain Jackson — no "ask the model to reply in JSON and hope," no
regex-extracting a code fence, no retry-on-malformed-output loop. This is
the single most load-bearing detail for using an LLM inside a backend
that other services call synchronously.

### 3. Bulk backlog processing via the Message Batches API

`POST /api/v1/tickets/batch` submits one structured-output request per
ticket as a single Message Batch (`client.messages().batches().create(...)`)
instead of looping over `create()` calls. Batches are processed
asynchronously (usually within an hour, guaranteed within 24h) at **50%
of the standard per-token price** — for a backlog of hundreds or
thousands of stale tickets, that's the difference between "expensive" and
"free lunch." Status is polled via `GET /batch/{id}/status`, and results
are streamed back via `GET /batch/{id}/results` once processing has ended.

### 4. Model choice: `claude-haiku-4-5`, not a larger model

Ticket classification and short reply drafting is a well-bounded,
low-ambiguity task — it doesn't need a frontier model's reasoning depth.
Haiku 4.5 is priced at $1/$5 per million input/output tokens versus $5/$25
for Opus-tier models; picking the cheapest model that reliably does the
job is itself a signal of engineering judgment, not a corner cut.

### 5. What's simplified here

- No retry/backoff around transient Claude API errors (rate limits,
  5xx) — `ClaudeGatewayException` surfaces as a 502 today. A production
  version would add exponential backoff on `RateLimitException` and
  `InternalServerException` specifically.
- No persistence — ticket triage results and batch IDs aren't stored
  anywhere; a real service would persist both so batch results survive
  past Anthropic's 29-day retention window and so `/results` doesn't
  depend on the caller remembering the batch ID.
- No idempotency key on ticket submission — resubmitting the same ticket
  triggers a fresh (billed) Claude call.

## Running locally

Requires your own `ANTHROPIC_API_KEY` (this is the first project in the
portfolio that depends on a paid third-party API — unlike Redis/Postgres,
there's no local stand-in to spin up).

```bash
export ANTHROPIC_API_KEY=sk-ant-...
mvn spring-boot:run
```

Or via Docker Compose:
```bash
ANTHROPIC_API_KEY=sk-ant-... docker compose up --build
```

## API

**Triage a single ticket**
```bash
curl -X POST http://localhost:8080/api/v1/tickets/triage \
  -H "Content-Type: application/json" \
  -d '{"ticketId":"t1","subject":"Overcharged","body":"You billed me twice this month, please fix it."}'
```
```json
{
  "category": "billing",
  "priority": "high",
  "sentiment": "frustrated",
  "suggestedReply": "I'm sorry about the duplicate charge — I've flagged this for an immediate refund..."
}
```

**Submit a backlog for bulk processing**
```bash
curl -X POST http://localhost:8080/api/v1/tickets/batch \
  -H "Content-Type: application/json" \
  -d '{"tickets":[
        {"ticketId":"t1","subject":"Overcharged","body":"Billed twice this month"},
        {"ticketId":"t2","subject":"App crash","body":"Crashes every time I log in"}
      ]}'
# => {"batchId":"msgbatch_...","ticketCount":2}
```

**Poll batch status / fetch results**
```bash
curl http://localhost:8080/api/v1/tickets/batch/msgbatch_.../status
curl http://localhost:8080/api/v1/tickets/batch/msgbatch_.../results
```

## Testing

```bash
mvn clean test   # 12 tests, no network calls, no API key required
```
- `ClaudeTriageServiceTest`: mocks `ClaudeGateway` to verify schema
  construction, ticket-to-batch-request mapping (correct `customId` per
  ticket), status mapping, and succeeded/errored result parsing —
  including a case that proves `getBatchResultsIfReady` never calls
  `getBatchResults` while the batch is still in progress.
- `TriageControllerTest`: `@WebMvcTest` with a mocked `ClaudeTriageService`,
  covering request validation and the gateway-failure → 502 mapping.

`AnthropicClaudeGateway` itself has no unit tests — it's a thin adapter
over the SDK with no branching logic of its own beyond mapping between
domain types and SDK types (verified by compiling against the real SDK
during development, following the project's own boundary: business logic
is unit-tested, adapters are integration-verified).

## Roadmap / possible extensions
- [ ] Persist triage results and batch IDs (Postgres) so `/results` survives restarts
- [ ] Retry with backoff on `RateLimitException`/`InternalServerException`
- [ ] Prompt caching on the system prompt across batch requests sharing it
- [ ] Webhook callback on batch completion instead of polling
