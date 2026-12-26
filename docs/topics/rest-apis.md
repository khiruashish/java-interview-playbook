# REST APIs with Spring

Building and designing web APIs. Status codes, PUT vs PATCH, and `@PathVariable` are in [Spring and Spring Boot](spring.md#web-and-rest).

The examples run on Java 25, Spring Boot 4.2 (Spring 7.1), Jakarta Persistence 3.2 and Hibernate 7.4 with an H2 database, unless they start with "not run". Common imports are left out. `mvc(…)`, `call(…)`, `db(…)`, `statements(…)`, `connect(…)` and `url()` are short set-up methods from [Helper.java](https://github.com/khiruashish/java-interview-playbook/blob/main/tools/libs/helper/playbook/Helper.java).

## Design

### What makes an API RESTful?

Resources with URLs, standard HTTP methods and status codes, and no client state kept on the server. Each request carries everything the server needs.

### SOAP vs REST?

SOAP is a protocol: XML only, a strict contract in WSDL, and its own security and transaction standards. REST is a style over HTTP, usually with JSON. SOAP lives on in banks and government systems.

### How should you name URLs?

Plural nouns, not verbs: `GET /customers/42/orders`. Use lower case with hyphens. Put filters, sorting and paging in the query: `/orders?status=PAID&page=2`.

### Richardson maturity model?

Level 0: one URL for everything. Level 1: resources. Level 2: HTTP methods and status codes. Level 3: links in the replies. Most real APIs are level 2.

### What is HATEOAS?

Replies include links to what the client can do next. In theory the client needs no fixed URLs; in practice few teams use it.

### How do you version an API?

In the path (`/v1/orders`), a header, or the media type. The path is the easiest to see and test. Spring Framework 7 has built-in support for versions.

!!! tip "Tip"

    Adding an optional field does not need a new version. Removing or renaming one does.

### Offset vs cursor pagination?

`page=5&size=20` is simple, but slow for high pages, and rows shift when data changes. A cursor ("after id 1200") stays fast and stable, but you cannot jump to a page.

### How do you make a POST safe to repeat?

The client sends an `Idempotency-Key` header. The server saves the key with the result, and returns the saved result if the key comes again.

### What is content negotiation?

The client asks for a format with `Accept`, and says what it sends with `Content-Type`. A format the server cannot produce gives 406; one it cannot read gives 415.

### How do you handle a job that takes minutes?

Return 202 with a URL for the status, do the work in the background, and let the client poll or send it a webhook.

### How do you document an API?

With OpenAPI. In Spring, `springdoc-openapi` builds it from the code and shows Swagger UI. Springfox, used in older courses, is no longer maintained.

### API-first vs code-first?

API-first writes the OpenAPI file, agrees it with other teams, then generates code. Code-first writes the controllers and generates the document. API-first is better when several teams work at once.

## Spring MVC

### What does the DispatcherServlet do?

It receives every request, finds the controller method, turns the input into arguments, calls the method, and turns the result into JSON or a page.

### `@RequestBody` vs `@ModelAttribute`?

`@RequestBody` reads JSON from the body. `@ModelAttribute` fills an object from form fields or query parameters.

### How do you validate input?

Put rules on the DTO and `@Valid` on the parameter. A failure gives 400.

```java
record NewUser(@NotBlank String name, @Email String email, @Min(18) int age) {}

@PostMapping("/users")
ResponseEntity<User> create(@Valid @RequestBody NewUser body) {
    User saved = service.create(body);
    return ResponseEntity.created(URI.create("/users/" + saved.id())).body(saved);
}
```

!!! warning "Trap"

    `@NotNull` allows an empty string, `@NotEmpty` allows spaces, and `@NotBlank` allows neither.

### How do you write your own validation rule?

An annotation marked `@Constraint`, plus a class that implements `ConstraintValidator`. For a rule over two fields, put the annotation on the class.

### What should an error reply look like?

The same shape everywhere. Spring supports the standard "problem details" format (RFC 9457) with `ProblemDetail`: type, title, status, detail. Never return a stack trace.

### Why use a DTO instead of the entity?

You choose what is visible, avoid lazy-loading errors and endless loops in JSON, and can change the table without breaking clients.

### How do you leave fields out of JSON?

`@JsonIgnore` for always, `@JsonView` for different views, or a separate DTO, which is clearest. `@JsonProperty(access = WRITE_ONLY)` accepts a password but never returns it.

### How do you support several languages?

Put texts in `messages_fr.properties` and similar files, read them through a `MessageSource`, and pick the language from the `Accept-Language` header.

### How do you accept a file?

`@RequestParam MultipartFile file`. Limit the size, check the real type, make your own file name, and store it outside the web folder. For large files, use a pre-signed URL.

### Spring MVC vs WebFlux?

MVC uses one thread per request and is easy to read. WebFlux uses few threads and never blocks, which suits streaming and very many open connections. Virtual threads now give MVC much of that benefit.

!!! warning "Trap"

    One blocking JDBC call inside WebFlux holds up a thread that serves many users.

### How do you compress or cache responses?

`server.compression.enabled=true` for compression. For caching, send `Cache-Control` and an `ETag`; the client asks again with `If-None-Match` and gets an empty 304 if nothing changed.

## Calling other services

### What is Feign, and what is its modern form?

You write an interface, and the client is generated. Spring now has this built in: `@HttpExchange` interfaces over `RestClient`. Spring Cloud OpenFeign still works but gets no new features.

### Which settings does every client need?

A connect timeout, a read timeout, a limit on connections, retries only for calls that are safe to repeat, and a circuit breaker for important ones.

### How should retries work?

A few tries with growing waits and a random part, so that clients do not all come back together. Never retry a 400: it will fail again.

### How do you pass the user's token to the next service?

Forward the bearer token if both trust the same issuer, or exchange it for one meant for that service. For calls with no user, use the client credentials flow.

## Testing

### How do you test a controller?

`@WebMvcTest(UserController.class)` with `MockMvc`: only the web layer, with services replaced by `@MockitoBean`. That annotation replaced `@MockBean`.

### How do you test calls to another API?

WireMock runs a fake server, so you can test slow and broken replies too. Contract tests then check that the fake matches the real one.

### `@RequestMapping` vs `@GetMapping`?

`@RequestMapping` can match any method and is mostly used on the class for the common path. `@GetMapping`, `@PostMapping` and the others are short forms for one method.
