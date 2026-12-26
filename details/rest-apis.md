### What makes an API RESTful?
```http
POST /orders HTTP/1.1            → 201 Created, Location: /orders/42
GET /orders/42                   → 200 {"id":42,"status":"NEW"}
PATCH /orders/42 {"status":"CANCELLED"}   → 200
DELETE /orders/42                → 204
```
The URL says **what**, the method says **what to do with it**, and the code says how it went. Compare that with `POST /cancelOrder?id=42`, which hides all three. "Stateless" means that any server can answer any request, because the token and the data travel with it. That is what makes adding servers easy.

### SOAP vs REST?
```xml
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
  <soap:Body><getOrder xmlns="urn:shop"><id>42</id></getOrder></soap:Body>
</soap:Envelope>
```
The same question in REST is `GET /orders/42`. SOAP sends everything as a POST, so a normal HTTP cache cannot help, and errors come as a "fault" inside the body. Its strength is the WSDL: both sides generate code from it and cannot misunderstand each other. OpenAPI now gives REST much of that. In Spring, you call SOAP with Spring-WS or Apache CXF.

### How should you name URLs?
```http
GET  /customers/42/orders?status=PAID&sort=-created     good
GET  /getOrdersByCustomer?id=42                         verb in the URL
POST /orders/42/cancellation                            an action, written as a thing
GET  /customers/42/orders/7/lines/3/product             too deep: use /products/9
```
For actions that do not fit create, read, update or delete, invent a noun, such as a cancellation or a payment. Stop nesting after two levels. More important than any rule: be the same everywhere, and never put personal data in a URL, because URLs end up in logs.

### Richardson maturity model?
```http
Level 0   POST /api         {"action":"getOrder","id":42}
Level 1   POST /orders/42   {"action":"get"}
Level 2   GET  /orders/42   → 200 or 404
Level 3   GET  /orders/42   → 200 {"id":42,"_links":{"cancel":{"href":"/orders/42/cancellation"}}}
```
Level 2 gives the greatest benefit: caches, monitoring and retries understand the methods and codes without knowing your API. If asked for your own level, "level 2, on purpose" is an honest and good answer.

### What is HATEOAS?
```java
record Order(int id, String status) {
    Map<String, Object> view() {
        var links = new TreeMap<String, String>(Map.of("self", "/orders/" + id));
        if (status.equals("NEW")) links.put("cancel", "/orders/" + id + "/cancellation");
        return Map.of("links", links);
    }
}
void main() {
    System.out.println(new Order(1, "NEW").view());      // prints {links={cancel=/orders/1/cancellation, self=/orders/1}}
    System.out.println(new Order(2, "SHIPPED").view());  // prints {links={self=/orders/2}}
}
```
The client shows the cancel button only if the link is there, so the rule about when an order can be cancelled lives in one place, on the server. Many teams use just this idea, a list of allowed actions, without the full standard. Spring HATEOAS has ready-made classes for it.

### How do you version an API?
```java
@RestController static class Api {
    record V1(String name) { }
    record V2(String first, String last) { }
    @GetMapping("/v1/users/7") V1 v1() { return new V1("Asha Rao"); }
    @GetMapping("/v2/users/7") V2 v2() { return new V2("Asha", "Rao"); }
}
void main() throws Exception {
    System.out.println(call(mvc(new Api()), get("/v1/users/7")));  // prints 200 {"name":"Asha Rao"}
    System.out.println(call(mvc(new Api()), get("/v2/users/7")));  // prints 200 {"first":"Asha","last":"Rao"}
}
```
Both versions use the same service; only the DTO differs. Avoid needing a second version: add fields, do not rename them, and tell clients to ignore fields they do not know. When you retire one, announce a date, send a `Sunset` header, and watch the logs until nobody calls it.

### Offset vs cursor pagination?
```java
void main() {
    var db = JdbcClient.create(new DriverManagerDataSource(url()));
    db.sql("create table item(id int primary key)").update();
    for (int i = 1; i <= 100; i++) db.sql("insert into item values(?)").param(i).update();
    var page1 = db.sql("select id from item order by id limit 3").query(Integer.class).list();
    db.sql("delete from item where id = 1").update();                                                             // meanwhile …
    System.out.println(db.sql("select id from item order by id limit 3 offset 3").query(Integer.class).list());   // prints [5, 6, 7]
    System.out.println(db.sql("select id from item where id > ? order by id limit 3").param(page1.getLast()).query(Integer.class).list()); // prints [4, 5, 6]
}
```
One deleted row, and the offset version skipped number 4: nobody ever saw it. The cursor version is right. It is also fast at any depth, because the index jumps to the place, while an offset of 100,000 reads and throws away 100,000 rows. If you sort by date, add the id as a tie-breaker: `(created, id)`.

### How do you make a POST safe to repeat?
```java
@RestController static class Payments {
    private final Map<String, String> done = new ConcurrentHashMap<>();
    private int charged;
    @PostMapping("/payments") String pay(@RequestHeader("Idempotency-Key") String key) {
        return done.computeIfAbsent(key, k -> "payment " + ++charged);
    }
}
void main() throws Exception {
    var mvc = mvc(new Payments());
    System.out.println(call(mvc, post("/payments").header("Idempotency-Key", "abc")));  // prints 200 payment 1
    System.out.println(call(mvc, post("/payments").header("Idempotency-Key", "abc")));  // prints 200 payment 1
    System.out.println(call(mvc, post("/payments").header("Idempotency-Key", "xyz")));  // prints 200 payment 2
}
```
The client got no answer the first time and tried again; it was charged once. In reality the key goes into a database table with a unique constraint, in the same transaction as the payment, because a map is lost at restart and not shared between servers. The client must create the key **before** the first try and keep it for the retry.

### What is content negotiation?
```java
@RestController static class Api {
    @GetMapping(value = "/u", produces = "application/json") Map<String, String> json() { return Map.of("name", "Asha"); }
    @GetMapping(value = "/u", produces = "text/csv") String csv() { return "name\nAsha"; }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, get("/u").accept("application/json")));            // prints 200 {"name":"Asha"}
    System.out.println(call(mvc, get("/u").accept("text/csv")).replace("\n", "|")); // prints 200 name|Asha
    System.out.println(call(mvc, get("/u").accept("image/png")));                   // prints 406
}
```
One URL, two forms of the same thing. When a cache sits in front, send `Vary: Accept`, or somebody who wants JSON may get the stored CSV. Language works in the same way with `Accept-Language`.

### How do you handle a job that takes minutes?
```java
@RestController static class Reports {
    private final Map<Integer, String> jobs = new ConcurrentHashMap<>();
    @PostMapping("/reports") ResponseEntity<Void> start() {
        int id = jobs.size() + 1; jobs.put(id, "RUNNING");               // here: hand the work to a queue
        return ResponseEntity.accepted().location(java.net.URI.create("/reports/" + id)).build();
    }
    @GetMapping("/reports/{id}") String status(@PathVariable("id") int id) { return jobs.get(id); }
}
void main() throws Exception {
    var mvc = mvc(new Reports());
    var r = mvc.perform(post("/reports")).andReturn().getResponse();
    System.out.println(r.getStatus() + " " + r.getHeader("Location"));   // prints 202 /reports/1
    System.out.println(call(mvc, get("/reports/1")));                    // prints 200 RUNNING
}
```
If the client simply waited, a proxy in between would close the connection after about a minute, the client would try again, and two reports would run. Keep the status in the database, so any server can answer. When the job is done, the status contains a link to the result. A webhook saves the polling, but needs a signature so the receiver can check who sent it.

### How do you document an API?
```java
// not run: springdoc-openapi-starter-webmvc-ui on the classpath
@Operation(summary = "Find an order", description = "Returns only orders of the logged-in customer")
@ApiResponse(responseCode = "200", description = "Found")
@ApiResponse(responseCode = "404", description = "No such order")
@GetMapping("/orders/{id}") OrderDto one(@Parameter(example = "42") @PathVariable long id) { … }
```
The result is at `/v3/api-docs` as JSON and at `/swagger-ui.html` as a page to try calls. Types, required fields and limits come from your DTOs and validation rules, so they need no extra text. Write down what the code cannot say: who may call it, what the errors mean, and examples. In production, protect the page or switch it off.

### API-first vs code-first?
```yaml
openapi: 3.0.3
info: { title: Orders, version: "1.0" }
paths:
  /orders/{id}:
    get:
      operationId: getOrder
      parameters: [{ name: id, in: path, required: true, schema: { type: integer } }]
      responses:
        "200": { description: Found, content: { application/json: { schema: { $ref: "#/components/schemas/Order" } } } }
components:
  schemas:
    Order: { type: object, required: [id], properties: { id: { type: integer }, status: { type: string } } }
```
The front-end team can build against a mock made from this file while the back end is still being written. The `openapi-generator` plugin creates a Java interface, and your controller implements it, so the code cannot drift away from the contract. For a small team that owns both sides, code-first is quicker.

### What does the DispatcherServlet do?
```java
@RestController static class Api { @GetMapping("/sum/{a}") int sum(@PathVariable("a") int a, @RequestParam("b") int b) { return a + b; } }
void main() throws Exception {
    var result = mvc(new Api()).perform(get("/sum/2?b=3")).andReturn();
    System.out.println(((org.springframework.web.method.HandlerMethod) result.getHandler()).getMethod().getName()); // prints sum
    System.out.println(result.getResponse().getContentAsString());                                                 // prints 5
}
```
Helpers do the steps: a `HandlerMapping` finds the method, `HandlerAdapter` and argument resolvers turn the text `"2"` into the number 2, an `HttpMessageConverter` writes the result, and a `HandlerExceptionResolver` takes over when something throws. It is one single servlet for the whole application, the "front controller" pattern.

### `@RequestBody` vs `@ModelAttribute`?
```java
record Search(String text, Integer page) { }
@RestController static class Api {
    @PostMapping("/json") String json(@RequestBody Search s) { return "json " + s; }
    @GetMapping("/form") String form(@ModelAttribute Search s) { return "form " + s; }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, post("/json").contentType("application/json").content("{\"text\":\"pen\",\"page\":2}"))); // prints 200 json Search[text=pen, page=2]
    System.out.println(call(mvc, get("/form?text=pen")));                                                               // prints 200 form Search[text=pen, page=null]
}
```
`@ModelAttribute` is handy for a search with many optional filters: one object in place of ten `@RequestParam`. A GET should have no body. The body can be read only once, so two `@RequestBody` parameters in one method do not work.

### How do you validate input?
```java
record Address(@NotBlank String city) { }
record NewUser(@NotBlank String name, @Email String email, @Min(18) int age, @NotNull @Valid Address address) { }
@RestController static class Api { @PostMapping("/users") String create(@Valid @RequestBody NewUser u) { return "ok"; } }
@RestControllerAdvice static class Errors {
    @ExceptionHandler @ResponseStatus(HttpStatus.BAD_REQUEST) Object invalid(org.springframework.web.bind.MethodArgumentNotValidException e) {
        return new TreeSet<>(e.getFieldErrors().stream().map(f -> f.getField()).toList());
    }
}
void main() throws Exception {
    String body = "{\"name\":\" \",\"email\":\"x\",\"age\":20,\"address\":{\"city\":\"\"}}";
    System.out.println(call(mvc(new Api(), new Errors()), post("/users").contentType("application/json").content(body))); // prints 400 ["address.city","email","name"]
}
```
All mistakes come back at once, so the user does not fix them one by one. The `@Valid` on `address` is easy to forget; without it the inner object is not checked. `@Email` accepts null, so add `@NotBlank` if it is required. These rules check the form of the data. "Is this email already taken?" belongs in the service.

### How do you write your own validation rule?
```java
@Retention(RetentionPolicy.RUNTIME)
@jakarta.validation.Constraint(validatedBy = PeriodCheck.class)
@interface ValidPeriod {
    String message() default "end is before start"; Class<?>[] groups() default {}; Class<? extends jakarta.validation.Payload>[] payload() default {};
}
@ValidPeriod record Booking(LocalDate start, LocalDate end) { }
public static class PeriodCheck implements jakarta.validation.ConstraintValidator<ValidPeriod, Booking> {
    public boolean isValid(Booking b, jakarta.validation.ConstraintValidatorContext c) {
        return b.start() == null || b.end() == null || !b.end().isBefore(b.start());      // null is the job of @NotNull
    }
}
void main() {
    var validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
    var bad = new Booking(LocalDate.of(2026, 5, 2), LocalDate.of(2026, 5, 1));
    System.out.println(validator.validate(bad).iterator().next().getMessage()); // prints end is before start
}
```
The three members `message`, `groups` and `payload` are compulsory. Accepting null is the usual style, so that each rule reports one thing. In Spring, a validator can have other beans injected. A short alternative inside the record is a method with `@AssertTrue`.

### What should an error reply look like?
```java
@RestController static class Api { @GetMapping("/o") String o() { throw new IllegalStateException("Order 42 is already shipped"); } }
@RestControllerAdvice static class Errors {
    @ExceptionHandler ProblemDetail conflict(IllegalStateException e) {
        var p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        p.setType(java.net.URI.create("https://api.example.com/problems/already-shipped"));
        p.setProperty("code", "ALREADY_SHIPPED");
        return p;
    }
}
void main() throws Exception {
    var r = mvc(new Api(), new Errors()).perform(get("/o")).andReturn().getResponse();
    System.out.println(r.getStatus() + " " + r.getContentType());                             // prints 409 application/problem+json
    System.out.println(r.getContentAsString().contains("\"code\":\"ALREADY_SHIPPED\""));      // prints true
}
```
People read `detail`, programs read `code`. Never let clients compare the text, or you can no longer correct a spelling mistake. In Boot, `spring.mvc.problemdetails.enabled=true` puts Spring's own errors, such as 405, into the same format.

### Why use a DTO instead of the entity?
```java
static class User { long id = 1; String name = "Asha"; String passwordHash = "$2a$…"; boolean admin; }   // entity
record UserView(long id, String name) { static UserView of(User u) { return new UserView(u.id, u.name); } }
record UserUpdate(@NotBlank String name) { }                                                              // no "admin" here
void main() { System.out.println(UserView.of(new User())); } // prints UserView[id=1, name=Asha]
```
Two security reasons: the hash never leaves the server, and a client cannot send `"admin": true` and have it saved, a real attack called mass assignment. Use separate types for reading and writing. MapStruct writes the copying code at compile time if there are many.

### How do you leave fields out of JSON?
```java
import com.fasterxml.jackson.annotation.*;
record Login(String user, @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) { }
@JsonInclude(JsonInclude.Include.NON_NULL) record View(String name, String phone, @JsonIgnore String note) { }
void main() {
    var json = new tools.jackson.databind.json.JsonMapper();
    System.out.println(json.readValue("{\"user\":\"asha\",\"password\":\"pw\"}", Login.class).password()); // prints pw
    System.out.println(json.writeValueAsString(new Login("asha", "pw")));                                  // prints {"user":"asha"}
    System.out.println(json.writeValueAsString(new View("Asha", null, "internal")));                       // prints {"name":"Asha"}
}
```
The danger of leaving fields out is that a new field is visible until someone remembers to hide it. A DTO works the other way round: nothing is visible until you add it. Boot 4 uses Jackson 3, whose packages begin with `tools.jackson`, while the annotations stayed in the old package.

### How do you support several languages?
```java
void main() {
    var messages = new org.springframework.context.support.StaticMessageSource();
    messages.addMessage("greeting", Locale.ENGLISH, "Hello {0}"); messages.addMessage("greeting", Locale.FRENCH, "Bonjour {0}");
    System.out.println(messages.getMessage("greeting", new Object[]{"Asha"}, Locale.FRENCH));  // prints Bonjour Asha
    System.out.println(messages.getMessage("greeting", new Object[]{"Asha"}, Locale.ENGLISH)); // prints Hello Asha
}
```
In Boot, the texts sit in `messages.properties`, `messages_fr.properties` and so on, and any controller can take a `Locale` parameter. A trap: in these files a single quote must be doubled when there are parameters, so `l''ordre`. For APIs, it is often better to return a code and let the front end translate.

### How do you accept a file?
```java
@RestController static class Upload {
    @PostMapping("/files") String save(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) throws IOException {
        byte[] head = file.getInputStream().readNBytes(4);
        if (!new String(head).equals("%PDF")) return "not a PDF";
        String name = UUID.randomUUID() + ".pdf";               // never file.getOriginalFilename()
        return "saved " + file.getSize() + " bytes";
    }
}
void main() throws Exception {
    var mvc = mvc(new Upload());
    System.out.println(call(mvc, multipart("/files").file(new MockMultipartFile("file", "../../x.pdf", "application/pdf", "%PDF-1.7".getBytes())))); // prints 200 saved 8 bytes
    System.out.println(call(mvc, multipart("/files").file(new MockMultipartFile("file", "a.pdf", "application/pdf", "<script>".getBytes()))));       // prints 200 not a PDF
}
```
The file name and the content type come from the client, and both can lie, so look at the first bytes. Boot allows 1 MB for each file by default; raise `spring.servlet.multipart.max-file-size` on purpose. Large files should go directly to S3 with a pre-signed URL, so your servers do not carry them.

### Spring MVC vs WebFlux?
```java
void main() throws Exception {
    long start = System.nanoTime();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int i = 0; i < 1000; i++) pool.submit(() -> { Thread.sleep(100); return "row"; });    // simple blocking code
    }
    System.out.println((System.nanoTime() - start) / 1_000_000 < 3000);                            // prints true
}
// WebFlux, the same idea:  Mono<User> user = client.get().uri("/u").retrieve().bodyToMono(User.class).timeout(ofSeconds(2));
```
A thousand waiting requests with ordinary code: that used to be the main argument for WebFlux. What is left for it: streams with back-pressure, server-sent events, and gateways. The price is code that is harder to read and debug, and every library in the chain must be non-blocking, including the database driver (R2DBC).

### How do you compress or cache responses?
```java
@RestController static class Api {
    @GetMapping("/price") ResponseEntity<String> price() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS)).eTag("v7").body("42");
    }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    var first = mvc.perform(get("/price")).andReturn().getResponse();
    System.out.println(first.getHeader("Cache-Control") + " " + first.getHeader("ETag"));   // prints max-age=60 "v7"
    System.out.println(call(mvc, get("/price").header("If-None-Match", "\"v7\"")));         // prints 304
}
```
For one minute, the client does not ask at all. After that it asks "do you have anything newer than v7?", and gets a 304 without a body. Use the entity's version number as the ETag. With `If-Match`, the same tag protects an update from overwriting someone else's change (412). Mark personal data `private` or `no-store`, or a shared proxy may keep it.

### What is Feign, and what is its modern form?
```java
interface PriceApi { @org.springframework.web.service.annotation.GetExchange("/prices/{item}") String price(@PathVariable("item") String item); }
void main() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/prices/", x -> { byte[] b = ("price of " + x.getRequestURI().getPath().substring(8)).getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    server.start();
    var client = org.springframework.web.client.RestClient.create("http://127.0.0.1:" + server.getAddress().getPort());
    var api = org.springframework.web.service.invoker.HttpServiceProxyFactory
            .builderFor(org.springframework.web.client.support.RestClientAdapter.create(client)).build().createClient(PriceApi.class);
    System.out.println(api.price("pen")); // prints price of pen
    server.stop(0);
}
```
You wrote an interface; Spring made the class. In the service you use `PriceApi` like any other bean, and in a test you replace it with a lambda. Set timeouts on the `RestClient` beneath it. The danger of such clients: a call over the network looks like a local method, so people put it into a loop.

### Which settings does every client need?
```java
void main() throws Exception {
    try (var silent = new java.net.ServerSocket(0)) {                       // accepts, but never answers
        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(
                java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(1)).build());
        factory.setReadTimeout(java.time.Duration.ofMillis(200));
        var client = org.springframework.web.client.RestClient.builder().requestFactory(factory).build();
        try { client.get().uri("http://127.0.0.1:" + silent.getLocalPort()).retrieve().body(String.class); }
        catch (org.springframework.web.client.ResourceAccessException e) { System.out.println("gave up after 200 ms"); } // prints gave up after 200 ms
    }
}
```
Without the read timeout, this program would wait for ever. In a server, each such call holds a thread, and soon all 200 of them wait for one broken partner, although nothing is wrong with your own service. Choose the timeout from real numbers, a little above the partner's slowest 1%, and shorter than your own caller's timeout.

### How should retries work?
```java
static <T> T retry(int times, Callable<T> call) throws Exception {
    for (int i = 0; ; i++) {
        try { return call.call(); }
        catch (IOException e) {                                             // only problems that may pass
            if (i == times - 1) throw e;
            long wait = 10L << i;                                           // 10, 20, 40 …
            Thread.sleep(ThreadLocalRandom.current().nextLong(wait + 1));   // random, so that not everybody returns together
        }
    }
}
void main() throws Exception {
    var calls = new java.util.concurrent.atomic.AtomicInteger();
    System.out.println(retry(4, () -> { if (calls.incrementAndGet() < 3) throw new IOException("busy"); return "ok"; }) + " after " + calls); // prints ok after 3
}
```
Retry on connection errors, 429 and 503, and respect a `Retry-After` header. A POST needs an idempotency key first. Retry in **one** layer only: three layers with three tries each make 27 calls to a system that is already struggling. Spring 7 has this built in with `@Retryable`, and Resilience4j offers it with a circuit breaker.

### How do you pass the user's token to the next service?
```java
// not run
@Bean RestClient orders(RestClient.Builder builder) {
    return builder.baseUrl("http://orders").requestInterceptor((request, body, next) -> {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken t)
            request.getHeaders().setBearerAuth(t.getToken().getTokenValue());
        return next.execute(request, body);
    }).build();
}
```
The second service then checks the token itself and knows the real user. Send it only to your own services: with a general client, a call to an outside address would hand over the user's token. A background job has no user, so it uses client credentials and acts as "service X". Remember that `@Async` loses the security context, and with it the token.

### How do you test a controller?
```java
interface Users { Optional<String> name(int id); }
@RestController static class Api {
    private final Users users; Api(Users u) { users = u; }
    @GetMapping("/users/{id}") ResponseEntity<String> one(@PathVariable("id") int id) { return ResponseEntity.of(users.name(id)); }
}
void main() throws Exception {
    var mvc = mvc(new Api(id -> id == 1 ? Optional.of("Asha") : Optional.empty()));
    mvc.perform(get("/users/1"))
       .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
       .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("Asha"));
    System.out.println(call(mvc, get("/users/2"))); // prints 404
}
```
Calling `api.one(1)` directly would not notice a wrong URL, a missing `@PathVariable` or a wrong status. Test what only this layer does: mapping, validation, status codes, JSON names and security. The business logic has its own unit tests. `@WebMvcTest` does the same with your real security and Jackson settings.

### How do you test calls to another API?
```java
// not run: WireMock with JUnit 5
@RegisterExtension static WireMockExtension api = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

@Test void givesUpWhenTheServiceIsSlow() {
    api.stubFor(get("/prices/pen").willReturn(ok("42").withFixedDelay(3000)));
    assertThrows(PriceUnavailable.class, () -> new PriceClient(api.baseUrl()).price("pen"));
}
```
A mock of the client class would test nothing about timeouts, wrong JSON or a 500. A fake server tests all of it, over a real connection. The cases to write: success, 404, 500, too slow, and an empty or strange body. Still, the fake says what **you** believe about the other API; contract tests with Pact or Spring Cloud Contract check that belief on their side.

### `@RequestMapping` vs `@GetMapping`?
```java
@RestController @RequestMapping("/orders") static class Api {
    @GetMapping String all() { return "all"; }                    // GET /orders
    @GetMapping("/{id}") String one(@PathVariable("id") int id) { return "one " + id; }
    @RequestMapping("/any") String any() { return "any method"; } // GET, POST, DELETE …
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, get("/orders")));          // prints 200 all
    System.out.println(call(mvc, get("/orders/5")));        // prints 200 one 5
    System.out.println(call(mvc, delete("/orders/any")));   // prints 200 any method
}
```
The last line is why you should not use `@RequestMapping` without a method: a link or a crawler could trigger something meant for POST only. Note as well that `/orders/any` matched `any` and not `{id}`, because a fixed text beats a variable.
