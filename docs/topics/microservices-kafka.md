# Microservices, Kafka and system design

## Microservices

### Monolith vs microservices?

A monolith is one deployable: simple calls and one transaction, but it scales and releases as a whole. Microservices deploy and scale separately and each owns its data; the price is network failure, eventual consistency and more operations work. Start with a modular monolith unless team size or scaling needs say otherwise.

### How do services communicate?

Synchronous (REST, gRPC) when the caller needs the answer now. Asynchronous (Kafka, RabbitMQ) when it does not: this decouples them and absorbs spikes.

### Service A calls B and C, and B is down. What happens, and what do you do?

Without protection, A's threads wait on B until A fails as well. In order: **timeout**, then **retry** with backoff and jitter (idempotent calls only), then **circuit breaker**, **bulkhead** (limit concurrent calls to B) and a **fallback** such as cached data or a partial response.

### What are the circuit breaker states?

Closed (calls pass, failures counted), Open (calls fail at once), Half-open (a few trial calls decide). Use Resilience4j; Hystrix is no longer developed.

```yaml
resilience4j.circuitbreaker.instances.payment:
  slidingWindowSize: 20
  failureRateThreshold: 50
  waitDurationInOpenState: 10s
  permittedNumberOfCallsInHalfOpenState: 3
```

### What is the Saga pattern? Payment fails after stock was reserved: what now?

A saga is a series of local transactions, each with a **compensating** action. Order created, stock reserved, payment fails: release the stock, cancel the order. *Choreography*: services react to each other's events; good for a few steps. *Orchestration*: a coordinator directs the steps; easier to follow when there are many. Every step and compensation must be idempotent.

### How do you save to the database and publish an event reliably?

Not one after the other: a crash in between loses one of them. Use the **transactional outbox**: write the event to an outbox table in the same transaction, then a relay (Debezium or a poller) publishes it. Delivery is at least once, so consumers must tolerate duplicates.

### What does an API gateway do?

One entry point for routing, TLS, token checks, rate limiting and request ids. Keep business logic out of it. Stop callers bypassing it with private networking plus network policies or mTLS, and still **validate the token in every service**.

### What is service discovery?

Services register and callers look them up by name. Eureka is the Spring Cloud option; on Kubernetes a `Service` and DNS do the job, so Eureka is usually unnecessary.

### How do you trace one request across services?

Pass a trace id in the W3C `traceparent` header. In Boot 3+ use Micrometer Tracing with OpenTelemetry (it replaced Spring Cloud Sleuth), and put the trace id in every log line. Logs go to ELK or Splunk, metrics to Prometheus and Grafana, traces to Tempo, Jaeger or Zipkin.

### How do you change config without a restart?

Spring Cloud Config with `@RefreshScope` and a call to `/actuator/refresh`, or Spring Cloud Bus to refresh every instance.

### How do you split a monolith?

Strangler fig: put a gateway in front, move one business capability at a time with its data, and keep both running until the old path is unused. Start with a part that has few dependencies.

### Which patterns should you be able to name?

API gateway, circuit breaker, saga, outbox, CQRS, event sourcing, database per service, strangler fig, sidecar, bulkhead, backend for frontend.

### Choreography vs orchestration in a saga?

Choreography: each service reacts to events. Simple for two or three steps, hard to follow with more. Orchestration: one service tells the others what to do, so the flow is in one place.

### What is CQRS?

Separate models for writing and reading, sometimes in separate databases. It helps when reads far outnumber writes or need a different shape. The read side lags a little, and there is more to maintain, so do not use it by default.

### What is event sourcing?

Store every change as an event, and rebuild the current state by replaying them. You get a full history. The cost: snapshots, changing event formats, and harder queries. It is separate from CQRS, though often used with it.

### What is a bounded context?

The area in which a word has one meaning. "Customer" in billing is not "Customer" in support. It is a good guide to where one service ends.

### How do you test microservices?

Many unit tests, fewer integration tests (Testcontainers), few end-to-end tests. **Contract tests** (Pact, Spring Cloud Contract) check that a provider still sends what its consumers expect, without starting every service.

!!! warning "Trap"

    CDC can mean consumer-driven contract or change data capture. Ask which.

### What should you log and monitor?

Log errors, key business events and a trace id. Monitor request rate, error rate, response time and how full resources are. Never log passwords, tokens or card data. Older notes suggest logging every request and response body: costly and risky.

### Which common claims about microservices are wrong or dated?

| Notes | Better |
|---|---|
| Services may never call each other directly | Synchronous calls are normal when you need the answer now. Use events for the rest |
| OAuth is for authentication | OAuth is authorization. OpenID Connect adds login |
| A JWT can carry sensitive information | It is signed, not encrypted. Anyone can read it |
| Passwords are encrypted with a salt | They are **hashed**, with bcrypt or Argon2, which add the salt |
| An enterprise service bus is a main part | Microservices avoid it: smart services, simple pipes |
| Hystrix; Eureka as the best discovery | Resilience4j; on Kubernetes, its built-in DNS |

## Kafka

### The main parts?

| Term | Meaning |
|---|---|
| Producer / consumer | Writes / reads records |
| Broker | Server that stores partitions and serves clients |
| Topic | Named stream of records |
| Partition | Ordered, append-only log; the unit of parallelism |
| Offset | A record's position in its partition |
| Consumer group | Consumers sharing the work; each partition goes to one member |
| Replica / ISR | Copies of a partition / the copies currently in sync with the leader |
| Controller (KRaft) | Manages cluster metadata. Kafka 4.0 removed ZooKeeper completely |

### Is order guaranteed?

Only within a partition. Use a key (such as order id) so related records go to the same one. Adding partitions later changes where keys go.

### More consumers than partitions?

The extra ones sit idle. The partition count is the limit on parallelism within a group.

### How do you avoid losing messages?

Producer `acks=all`, replication factor 3, `min.insync.replicas=2`; consumer commits the offset **after** processing.

### At-most-once, at-least-once, exactly-once?

Commit before processing: may lose. Commit after: may repeat. This is the normal choice, with an idempotent consumer (a unique event id in the database). Kafka's exactly-once covers Kafka-to-Kafka flows through transactions, not your external database or email.

### Does retry still work if my listener catches the exception?

No. If you swallow it, Spring Kafka treats the record as handled. Rethrow, and let `DefaultErrorHandler` retry and then send the record to a dead-letter topic.

### What is a rebalance?

Partitions are reassigned when a consumer joins, leaves or looks dead. If processing takes longer than `max.poll.interval.ms`, the consumer is removed and the work repeats. Reduce `max.poll.records` or process faster.

### Is consumption synchronous?

A consumer *pulls* in a poll loop, one thread per consumer. It is asynchronous from the producer's point of view.

**Cricket scores must reach mobile, tablet and TV. Design it.**
Topic `score-updates`, key = match id, so each match stays in order. Three consumer **groups** (mobile, tablet, TV), so each gets every update; scale inside a group by adding consumers, up to the partition count. Push to devices over WebSocket or SSE, and keep the latest score in Redis for people who join late.

Minimal Spring consumer settings:

```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
    consumer:
      group-id: demo-group
      auto-offset-reset: earliest     # only used when the group has no committed offset
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.apache.kafka.common.serialization.StringDeserializer
```

## System design

Worked examples are in [System design](system-design.md).

**A structure that works for any design question**

1. **Clarify**: who uses it, main features, what is out of scope.
2. **Estimate**: requests per second, data size, read/write ratio.
3. **API and data model**: main endpoints and tables.
4. **High-level diagram**: client, load balancer, service, cache, database, queue.
5. **Go deep** on the hardest part.
6. **Failures and trade-offs**: what breaks, how you would notice, what you chose not to do.

### An API is slow. How do you improve it?

Measure first: a trace shows where the time goes. Then, in the usual order of payoff: fix queries and indexes, remove N+1, paginate, make independent calls in parallel, cache, move slow work to a queue (return 202), and only then add instances.

### Caching: what are the risks?

Stale data (set a TTL, evict on write) and a stampede when a popular key expires (lock, or refresh early). Cache-aside is the common default: read the cache, on a miss read the database and fill it.

### Sending a large file to the UI?

Stream it (`StreamingResponseBody`), support range requests, or better, return a short-lived pre-signed S3 URL so your server is not in the path. Never load the whole file into memory.

### Updating the UI without a page refresh?

Polling (simple), Server-Sent Events (server to client, reconnects itself) or WebSocket (both ways). For a status field, SSE is often enough.
