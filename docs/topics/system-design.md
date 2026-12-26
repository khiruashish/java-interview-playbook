# System design

The six-step method is in [Microservices, Kafka and system design](microservices-kafka.md#system-design). This page adds the building blocks and eight worked examples.

## Building blocks

| Need | Tool | Watch out for |
|---|---|---|
| More traffic | Several stateless servers behind a load balancer | Sessions must live in a cache or token |
| More reads | Cache, read replicas, CDN | Stale data |
| More writes or data | Sharding | Joins across shards, uneven shards, moving data later |
| Slow work | Queue and workers | Duplicates, so make workers idempotent |
| Survive failure | Copies in several zones | Spare capacity costs money |

### Vertical vs horizontal scaling?

Bigger machine vs more machines. Bigger is simpler and often enough, but has a limit and one point of failure. Choose the simplest design that meets the requirement.

### Cold, warm and hot standby?

Cold: restore from backup, hours of downtime. Warm: a replica ready to take over. Hot: all copies serve traffic.

### What does the CAP theorem really say?

When the network splits, a distributed system must choose: refuse some requests (consistency) or answer with possibly old data (availability). It is not "pick any two", because you cannot opt out of network failures.

### How do you choose a shard key?

Many different values, evenly used, and present in most queries. Consistent hashing means that adding a node moves only a small part of the keys.

### Normalise or denormalise?

Normalise first: one copy, easy updates. Denormalise when a measured read is too slow, and accept that updates touch several places.

### Cache eviction?

LRU drops the least recently used, LFU the least often used. An LRU cache is a hash map plus a doubly linked list. See [DataStructures.java](../practice/data-structures.md).

### What do the nines mean?

| Availability | Downtime per year |
|---|---|
| 99% | 3.65 days |
| 99.9% | 8.8 hours |
| 99.99% | 53 minutes |
| 99.999% | 5 minutes |

!!! warning "Trap"

    Two services in a row at 99.9% give about 99.8%.

### Why p99 instead of the average?

An average hides slow requests. p99 = 800 ms means 1 request in 100 takes longer than that.

**Quick numbers for estimates**
A day has about 100,000 seconds (86,400), so 1 million requests a day is about 12 per second. Assume a peak of 3 to 10 times that.

## Worked examples

### URL shortener

**Ask:** how many links, how short, custom names, expiry, statistics?
**API:** `POST /links` returns the code; `GET /{code}` redirects.
**Code:** encode a unique number in base 62. Seven characters give about 3.5 trillion codes. Random codes also work if you check for collisions.
**Store:** key-value fits, because every read is by code. Cache popular links.

!!! warning "Trap"

    301 is cached by browsers, so you lose click counts. Use 302 if you need statistics. Also block malicious targets.

### E-commerce checkout

**Services:** catalogue, cart, order, payment, inventory, shipping, notification.
**Hard part 1, overselling:** `UPDATE stock SET qty = qty - 1 WHERE id = ? AND qty >= 1`. If no row changes, it is sold out. Hold stock with an expiry while the customer pays.
**Hard part 2, paying twice:** send an idempotency key with each payment, and save it with the result.
**Hard part 3, failure in the middle:** a [saga](microservices-kafka.md): order created, stock reserved, payment taken. If payment fails, release the stock and cancel the order.
**Reads:** search index for products, cache and CDN for pages and images.
**Never store** card numbers yourself. Use the payment provider's token.

### Restaurant or ticket booking

**Hard part:** two people want the same slot. A unique constraint on (table, time slot) lets the database decide, or use a version column. Show 409 and other times to the loser.
**Remember** the second customer: the restaurant needs reports, table set-up and walk-in space.

### Top sellers

**Ask:** per category, how fresh, over what period?
**Design:** purchases go to a stream or files. A scheduled job counts them, giving recent sales more weight, and writes the top N per category to a key-value store with a cache in front. Hourly is usually fresh enough, so you do not need live counting.

### Video sharing

**Upload:** the browser sends the file straight to object storage; an event starts workers that convert it to several sizes; metadata goes to a database.
**Playback:** the service returns metadata and a CDN address, and the player picks a quality. The CDN is the main cost, so serve rarely watched videos from storage.

### Web crawler

**Design:** URL queue, downloader, link extractor, back to the queue. It is breadth-first search on a huge graph.
**Details:** normalise URLs, skip those already seen, detect copies by content hash, obey `robots.txt`, limit requests per site, and cap depth to avoid endless calendars.

### Search

**Design:** an inverted index maps each word to the documents that contain it. Rank by relevance (term frequency against how rare the word is), links and freshness. In practice use Elasticsearch or OpenSearch, and update it from database events.

### Rate limiter

**Design:** token bucket per user in Redis, updated in one atomic script, at the gateway. Return 429 with `Retry-After`. Decide what happens if Redis is down: usually let requests through.

## In the interview

- Restate the problem and agree what is out of scope before drawing.
- Start from what the customer needs, then work back to the components.
- Think aloud, and state each trade-off: "I chose X because…, the cost is…".
- When the interviewer questions something, treat it as a hint.
- Say when you do not know something, then reason from what you do know.
- Finish with bottlenecks, monitoring and what you would improve next.
