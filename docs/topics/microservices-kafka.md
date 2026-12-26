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

## Architecture questions

### What are the benefits and costs of microservices?

Benefits: teams release alone, each part scales alone, and a fault stays contained. Costs: network failures, data spread over databases, harder testing and tracing, and more to run. For a small team, a well-structured monolith is usually better.

### Cohesion vs coupling?

Cohesion: things in one service belong together. Coupling: how much one service depends on another. Aim for high cohesion and low coupling. If two services must always be released together, they should be one.

### What is domain-driven design?

Building the software around the business and its language. A **bounded context** often becomes a service. An **aggregate** is a group of objects changed together in one transaction, such as an order with its lines.

### Can two services share a database?

Avoid it. A table change then breaks both, and nobody owns the data. Each service keeps its own data and shares it through an API or events.

### How do you join data that lives in two services?

Call both and combine the results (API composition), or keep a local copy that is updated by events. The copy is faster and works when the other service is down, but lags a little.

### What is a distributed monolith?

Services that must be deployed together, share a database, or call each other in long chains. You pay for microservices without the benefits.

### What are the twelve factors?

Rules for cloud apps. The ones asked most: settings in the environment, no state in the process, logs to standard output, fast start and clean stop, and the same setup in test and production.

### What is an idempotent service, and why does it matter?

Doing the same request twice has the same effect as once. Networks and queues deliver twice sooner or later. Store the ids you have handled, or use a unique key.

### What is a client certificate?

A certificate the caller shows, so that the server knows which service is calling. In mutual TLS both sides show one. A service mesh can manage this for you.

### What is a service mesh?

A small proxy next to each service that handles encryption, retries, timeouts and metrics, without code changes. Istio and Linkerd are examples. It is worth it for many services, not for five.

### API gateway vs load balancer vs service mesh?

A load balancer spreads traffic over copies. A gateway is the front door: login, rate limits, routing. A mesh handles traffic between services inside.

### What does Spring Cloud offer?

Config Server, Gateway, OpenFeign, LoadBalancer, Circuit Breaker (with Resilience4j), Stream and Contract. On Kubernetes, the platform already covers discovery, settings and load balancing.

!!! info "Correction"

    Older courses use Netflix Zuul, Ribbon and Hystrix. They were replaced by Spring Cloud Gateway, Spring Cloud LoadBalancer and Resilience4j.

### Retry, bulkhead, rate limiter, time limiter?

Retry tries again. A bulkhead limits calls at the same time, so that one slow service cannot use every thread. A rate limiter limits calls per second. A time limiter gives up after a while.

### What is the strangler fig pattern?

Replace a monolith piece by piece. A gateway sends one function after another to new services, until the old system can be switched off.

### What are the levels of the test pyramid?

Many fast unit tests, fewer service tests, very few end-to-end tests. The higher you go, the slower and less reliable they are.

### What is synthetic (semantic) monitoring?

A robot user runs a real action in production, such as placing a test order every minute. It finds problems that "the server is up" does not.

### What is eventual consistency?

Copies agree after a short time, not at once. Fine for a product description, not for a bank balance you are about to spend. Tell the user: "Your order is being processed."

### What does "design for failure" mean?

Expect every call to fail: set timeouts, have a fallback, keep working with less, and test it by switching things off on purpose.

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

### How does Kafka store messages?

Each partition is a log on disk that only grows at the end. Messages stay for a set time (7 days by default) whether read or not, so you can read them again.

### What do replicas and ISR mean?

Each partition has one leader and some followers. The in-sync replicas (ISR) are those that have caught up. If the leader fails, one of them takes over. A common setup: three replicas, `min.insync.replicas=2` and `acks=all`.

### How do you choose a key?

Messages with the same key go to the same partition and keep their order. Use the customer or order id. A key with few values, such as country, overloads one partition.

!!! warning "Trap"

    Adding partitions later changes which partition a key goes to, so the order across the change is lost.

### How do you handle a message that always fails?

Retry a few times, then send it to a dead-letter topic with the error, and set an alert. Otherwise it blocks its partition.

### What is consumer lag?

How far a consumer is behind the newest message. A steady rise means it is too slow: make processing faster, or add partitions and consumers.

### What is a schema registry for?

It stores the Avro, Protobuf or JSON schema of each topic and rejects changes that would break readers.

### Kafka vs RabbitMQ?

Kafka keeps a log that many can read and replay; it suits events and high volume. RabbitMQ delivers each message to a worker and forgets it; it suits tasks and flexible routing.

### What is log compaction?

Kafka keeps only the newest message for each key. The topic then works like a table of current values.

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

## Monitoring

### How do you collect logs from many services?

Write JSON logs to standard output, collect them with Fluent Bit or a similar agent, and store them in Elasticsearch, Loki or CloudWatch. Put the trace id in every line, so one search shows the whole request.

### What do Prometheus and Grafana do?

Prometheus collects numbers from `/actuator/prometheus` and raises alerts. Grafana draws the dashboards. Micrometer in Spring Boot produces the numbers.

### Metrics, logs and traces: which for what?

Metrics tell you that something is wrong, traces show where, and logs explain why. OpenTelemetry is the common standard for all three.

### SOA vs microservices?

SOA shares services across a company, often through a central bus and shared databases. Microservices are smaller, own their data, and avoid a clever centre.

### Payment and product service: how do you keep them consistent?

No shared transaction. Reserve the stock, take the payment, then confirm; if payment fails, release the stock. That is a saga, with an outbox for sending events safely.
