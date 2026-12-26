### IoC vs DI?
```java
@Service static class Mailer { String send(String t) { return "sent " + t; } }
@Service static class Orders {
    private final Mailer mailer;
    Orders(Mailer mailer) { this.mailer = mailer; }        // injected
    String place() { return mailer.send("order"); }
}
void main() {
    try (var context = new AnnotationConfigApplicationContext(Mailer.class, Orders.class)) {   // the container
        System.out.println(context.getBean(Orders.class).place()); // prints sent order
    }
}
```
Without Spring, `Orders` would write `new Mailer()` and be tied to that class. Here the control is turned round: `Orders` only says what it needs. The container is the "inversion"; handing in the `Mailer` through the constructor is the "injection". A test can pass a fake one with plain `new Orders(fake)`.

### Constructor vs setter vs field injection?
```java
interface Clock2 { int hour(); }
static class Greeter {
    private final Clock2 clock;                       // final: never null, never replaced
    Greeter(Clock2 clock) { this.clock = clock; }
    String greet() { return clock.hour() < 12 ? "Good morning" : "Hello"; }
}
void main() { System.out.println(new Greeter(() -> 9).greet()); } // prints Good morning
```
This is a complete unit test set-up in one line, without Spring and without mocks. With `@Autowired private Clock2 clock;`, you would need reflection or `@InjectMocks`, and forgetting one gives a `NullPointerException` later. The constructor also shows honestly when a class has nine dependencies and should be split.

### BeanFactory vs ApplicationContext?
```java
@Component static class Heavy { Heavy() { System.out.println("Heavy created"); } }
@Component @Lazy static class Rare { Rare() { System.out.println("Rare created"); } }
void main() {
    try (var context = new AnnotationConfigApplicationContext(Heavy.class, Rare.class)) {
        System.out.println("started");
        context.getBean(Rare.class);
    }
}
// prints Heavy created
// prints started
// prints Rare created
```
An ApplicationContext creates singletons at start-up, so a wrong setting stops the application at once and not at the first customer. A bare BeanFactory would create `Heavy` only when asked. `@Lazy` gives you that behaviour for a single bean.

### Bean scopes?
```java
@Component static class One { }
@Component @Scope("prototype") static class Many { }
void main() {
    try (var c = new AnnotationConfigApplicationContext(One.class, Many.class)) {
        System.out.println(c.getBean(One.class) == c.getBean(One.class));     // prints true
        System.out.println(c.getBean(Many.class) == c.getBean(Many.class));   // prints false
    }
}
```
Use singleton for services, which have no state of their own. Prototype suits an object that collects state during one task, such as a report builder, though a plain `new` is often simpler. "One per container" also means: two servers have two instances, so a counter in a singleton is not a total.

### Bean life cycle?
```java
@Component static class Pool implements BeanNameAware, InitializingBean {
    @Autowired Environment env;
    Pool() { System.out.println("1 constructor, env is " + env); }
    public void setBeanName(String name) { System.out.println("2 name " + name); }
    @PostConstruct void init() { System.out.println("3 post construct, env set: " + (env != null)); }
    public void afterPropertiesSet() { System.out.println("4 after properties"); }
    @PreDestroy void close() { System.out.println("5 destroy"); }
}
void main() { new AnnotationConfigApplicationContext(Pool.class).close(); }
// prints 1 constructor, env is null
// prints 2 name example.Pool
// prints 3 post construct, env set: true
// prints 4 after properties
// prints 5 destroy
```
The first line explains a common error: in the constructor, fields marked `@Autowired` are not set yet, so work that needs them belongs in `@PostConstruct`. After step 4 the proxies are made, so `@Transactional` does not work inside `@PostConstruct` on the bean itself.

### `@Bean` vs `@Component`?
```java
@Configuration static class Config {
    @Bean java.time.Clock clock() { return java.time.Clock.fixed(Instant.EPOCH, ZoneOffset.UTC); }  // not our class
}
@Component static class Audit {                                                                    // our class
    final java.time.Clock clock; Audit(java.time.Clock clock) { this.clock = clock; }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(Config.class, Audit.class)) {
        System.out.println(c.getBean(Audit.class).clock.instant()); // prints 1970-01-01T00:00:00Z
    }
}
```
You cannot write `@Component` on `java.time.Clock`, so a `@Bean` method makes it. The method also gives room for logic: read a setting, choose an implementation, set a timeout. The bean gets the name of the method.

### `@Component`, `@Service`, `@Repository`, `@Controller`?
```java
@Repository static class Users {
    void save() { throw new IllegalArgumentException("wrong query"); }
}
@Service static class Billing { }
void main() {
    System.out.println(org.springframework.core.annotation.AnnotatedElementUtils.hasAnnotation(Billing.class, Component.class));    // prints true
    System.out.println(org.springframework.core.annotation.AnnotatedElementUtils.hasAnnotation(Users.class, Component.class));      // prints true
}
```
Each one carries `@Component` inside, and that is all scanning looks for. `@Service` instead of `@Component` therefore changes nothing for the machine, but it helps readers, and rules such as "controllers must not call repositories" can be tested with ArchUnit.

### `@Primary` vs `@Qualifier`?
```java
interface Gateway { String name(); }
@Component("card") @Primary static class Card implements Gateway { public String name() { return "card"; } }
@Component("bank") static class Bank implements Gateway { public String name() { return "bank"; } }
@Component static class Checkout {
    Checkout(Gateway usual, @Qualifier("bank") Gateway special, Map<String, Gateway> all) {
        System.out.println(usual.name() + " " + special.name() + " " + new TreeSet<>(all.keySet()));
    }
}
void main() { new AnnotationConfigApplicationContext(Card.class, Bank.class, Checkout.class).close(); } // prints card bank [bank, card]
```
Without `@Primary`, the first parameter would stop the start-up with `NoUniqueBeanDefinitionException`. The map is the most useful form when the choice depends on the request: `all.get(order.paymentType())`.

### What about a circular dependency?
```java
@Component static class A { A(B b) { } }
@Component static class B { B(A a) { } }
void main() {
    try { new AnnotationConfigApplicationContext(A.class, B.class).close(); }
    catch (UnsatisfiedDependencyException e) { System.out.println(e.getMostSpecificCause().getClass().getSimpleName()); } // prints BeanCurrentlyInCreationException
}
```
Neither constructor can go first. With field injection the framework could hand out a half-finished bean, and that is why the problem used to stay hidden. A real case: `OrderService` and `CustomerService` call each other. Usually one method is in the wrong class; move it to a third one, or let `OrderService` publish an event.

### What is AOP, and what is its proxy trap?
```java
@Aspect @Component static class Log {
    @Around("execution(* save*(..))") Object log(ProceedingJoinPoint p) throws Throwable {
        System.out.println("before " + p.getSignature().getName());
        return p.proceed();
    }
}
@Service static class Orders {
    public void saveAll() { saveOne(); }      // same as this.saveOne()
    public void saveOne() { }
}
@Configuration @EnableAspectJAutoProxy @Import({Log.class, Orders.class}) static class App { }
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        c.getBean(Orders.class).saveOne();    // prints before saveOne
        c.getBean(Orders.class).saveAll();    // prints before saveAll
    }
}
```
The second call should have logged two methods, but logged only `saveAll`. The proxy stands in front of the object; once inside, `this.saveOne()` does not pass it again. The same is true for `@Transactional`, `@Async` and `@Cacheable`. The fix is to move `saveOne` into another bean.

### Spring vs Spring Boot?
```java
@org.springframework.boot.autoconfigure.EnableAutoConfiguration @Configuration static class App { }
void main() {
    try (var c = org.springframework.boot.SpringApplication.run(App.class, "--spring.main.web-application-type=none", "--spring.datasource.url=" + url())) {
        System.out.println(c.getBean(DataSource.class).getClass().getSimpleName());                              // prints HikariDataSource
        System.out.println(c.getBean(JdbcTemplate.class).queryForObject("select 40 + 2", Integer.class));        // prints 42
    }
}
```
We wrote no bean at all. Boot saw H2 and the JDBC classes on the classpath and created a connection pool, a transaction manager and a `JdbcTemplate`. In plain Spring, each of these is a `@Bean` method you write, plus a server you install.

### What does `@SpringBootApplication` do?
```java
void main() {
    var parts = new TreeSet<String>();
    for (var a : org.springframework.boot.autoconfigure.SpringBootApplication.class.getAnnotations())
        if (a.annotationType().getName().contains("springframework")) parts.add(a.annotationType().getSimpleName());
    System.out.println(parts); // prints [ComponentScan, EnableAutoConfiguration, SpringBootConfiguration]
}
```
Put the class in the top package, for example `com.shop`. Then `com.shop.orders` is scanned, while `com.payments` is not. "No qualifying bean" for a class that clearly has `@Service` is very often this. Fix it by moving the class, or with `scanBasePackages`.

### How does auto-configuration work?
```java
@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "sms.enabled", havingValue = "true")
static class SmsConfig { @Bean String sms() { return "real sms"; } }
@Configuration static class Fallback {
    @Bean @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean(String.class) String none() { return "no sms"; }
}
static String start(String... args) {
    var app = new org.springframework.boot.SpringApplication(SmsConfig.class, Fallback.class);
    app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);
    try (var c = app.run(args)) { return c.getBean(String.class); }
}
void main() {
    System.out.println(start());                        // prints no sms
    System.out.println(start("--sms.enabled=true"));    // prints real sms
}
```
Boot's own classes work in the same way: "if the class `DataSource` exists, and the user has no `DataSource` bean, create one". So your own bean always wins. Order matters for `@ConditionalOnMissingBean`, so use it only in auto-configuration, which runs after your classes.

### `application.properties` and `application-dev.properties` both exist. Which loads?
```yaml
# application.yml
app: { name: shop, url: https://prod.example.com }
---
spring.config.activate.on-profile: dev
app.url: http://localhost:9000
```
With `dev` active, `app.name` is `shop` and `app.url` is the local address: files are merged key by key, not replaced as a whole. So keep shared values in the main file and only differences in the profile. Do not make production depend on an active profile: if somebody forgets to set it, the safe values should apply.

### `@Value` key is missing: does the app start?
```java
@Component static class Client { @Value("${timeout:30}") int timeout; }
@Component static class Strict { @Value("${api.key}") String key; }
@Configuration static class Config { @Bean static org.springframework.context.support.PropertySourcesPlaceholderConfigurer p() { return new org.springframework.context.support.PropertySourcesPlaceholderConfigurer(); } }
void main() {
    try (var c = new AnnotationConfigApplicationContext(Config.class, Client.class)) { System.out.println(c.getBean(Client.class).timeout); } // prints 30
    try { new AnnotationConfigApplicationContext(Config.class, Strict.class).close(); }
    catch (BeanCreationException e) { System.out.println(e.getMostSpecificCause().getMessage().contains("api.key")); }                        // prints true
}
```
Failing at start-up is good: a missing API key is found during deployment, not at night. So give a default only when it is really safe. Another trap is `@Value` on a `static` field, which stays null without any message. (Boot adds the placeholder bean for you.)

### One bean in DEV, another in UAT?
```java
interface Storage { String where(); }
@Configuration static class Config {
    @Bean @Profile("dev")  Storage local() { return () -> "folder"; }
    @Bean @Profile("!dev") Storage cloud() { return () -> "S3"; }
}
static String start(String profile) {
    var c = new AnnotationConfigApplicationContext();
    c.getEnvironment().setActiveProfiles(profile); c.register(Config.class); c.refresh();
    try (c) { return c.getBean(Storage.class).where(); }
}
void main() { System.out.println(start("dev") + " " + start("uat")); } // prints folder S3
```
`!dev` covers every other environment, so a new one cannot end up without a bean. For a feature that may be on or off in any environment, `@ConditionalOnProperty` is clearer than a profile.

### What is Actuator?
```yaml
management:
  endpoints.web.exposure.include: health,info,prometheus
  endpoint.health:
    probes.enabled: true          # /actuator/health/liveness and /readiness
    show-details: when_authorized
  server.port: 9090               # not reachable from outside
```
Liveness asks "must I be restarted?", readiness asks "can I take requests?". Do not put the database into liveness: if it goes down, Kubernetes would restart all your healthy pods in a loop. A handy one in production is `/actuator/loggers`: it changes a log level without a restart, so protect it.

### How do you connect two databases?
```java
@Configuration @EnableTransactionManagement static class Config {
    @Bean @Primary DataSource orders()   { return new DriverManagerDataSource(url()); }
    @Bean DataSource reports()           { return new DriverManagerDataSource(url()); }
    @Bean @Primary JdbcTemplate ordersDb(DataSource ds)                          { return new JdbcTemplate(ds); }
    @Bean JdbcTemplate reportsDb(@Qualifier("reports") DataSource ds)            { return new JdbcTemplate(ds); }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(Config.class)) {
        c.getBean("ordersDb", JdbcTemplate.class).execute("create table t(id int)");
        try { c.getBean("reportsDb", JdbcTemplate.class).queryForList("select * from t"); }
        catch (BadSqlGrammarException e) { System.out.println("the other database has no such table"); } // prints the other database has no such table
    }
}
```
With JPA you also need two `EntityManagerFactory` beans and two `@EnableJpaRepositories`, each with its own package. Then name the manager where it matters: `@Transactional("reportsTx")`. Forgetting that is the classic bug: the method runs in a transaction, but on the wrong database.

### `@Controller` vs `@RestController`?
```java
record User(String name) {}
@RestController static class Api { @GetMapping("/api") User user() { return new User("Asha"); } }
@Controller static class Page   { @GetMapping("/page") String page() { return "user-view"; } }
void main() throws Exception {
    System.out.println(call(mvc(new Api()), get("/api")));                                                  // prints 200 {"name":"Asha"}
    System.out.println(mvc(new Page()).perform(get("/page")).andReturn().getModelAndView().getViewName());  // prints user-view
}
```
The first return value became JSON. The second is the name of a template, which Thymeleaf would turn into HTML. If a `@Controller` should return JSON for one method, add `@ResponseBody` to it. Forgetting it gives an odd "template not found" or 404.

### `@PathVariable` vs `@RequestParam`?
```java
@RestController static class Api {
    @GetMapping("/orders/{id}") String one(@PathVariable("id") long id) { return "order " + id; }
    @GetMapping("/orders") String list(@RequestParam("status") Optional<String> status, @RequestParam(name = "page", defaultValue = "0") int page) {
        return status.orElse("all") + " page " + page;
    }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, get("/orders/42")));               // prints 200 order 42
    System.out.println(call(mvc, get("/orders?status=open")));      // prints 200 open page 0
    System.out.println(call(mvc, get("/orders/abc")));              // prints 400
}
```
A test to decide: if leaving the value out makes the URL meaningless, it belongs in the path. `abc` is not a number, so Spring answers 400 before your method runs. A required `@RequestParam` that is missing gives 400 as well.

### PUT vs PATCH vs POST? Which are idempotent?
```java
static Map<String, Object> user = new TreeMap<>(Map.of("name", "Asha", "city", "Pune"));
static void put(Map<String, Object> body)   { user = new TreeMap<>(body); }      // replace everything
static void patch(Map<String, Object> body) { user.putAll(body); }               // change some fields
void main() {
    patch(Map.of("city", "Delhi")); System.out.println(user);   // prints {city=Delhi, name=Asha}
    put(Map.of("city", "Goa"));     System.out.println(user);   // prints {city=Goa}
    put(Map.of("city", "Goa"));     System.out.println(user);   // prints {city=Goa}
}
```
PUT without a name deleted the name: that is what "replace" means, and clients often get it wrong. The repeated PUT changed nothing, so it is idempotent, and a client may safely retry it after a timeout. Two identical POSTs would create two orders. A PATCH such as "add 5" is not idempotent, while "set to 5" is.

### Which status codes should you know?
```java
@RestController static class Api {
    @PostMapping("/users") ResponseEntity<String> create() { return ResponseEntity.created(java.net.URI.create("/users/7")).body("saved"); }
    @DeleteMapping("/users/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@PathVariable("id") int id) { }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, post("/users")));       // prints 201 saved
    System.out.println(call(mvc, delete("/users/7")));   // prints 204
    System.out.println(call(mvc, get("/users/7")));      // prints 405
    System.out.println(call(mvc, get("/nothing")));      // prints 404
}
```
The simple rule: 4xx means the client must change something, 5xx means the server has to. It matters to monitoring and to retries: a client should repeat a 503, but never a 400. Do not return 200 with `{"error": …}` inside; tools would count it as a success.

### How do you handle exceptions globally?
```java
static class NotFound extends RuntimeException { NotFound(String m) { super(m); } }
@RestController static class Api {
    @GetMapping("/a") String a() { throw new NotFound("No order 5"); }
    @GetMapping("/b") String b() { throw new IllegalStateException("password=secret"); }
}
@RestControllerAdvice static class Errors {
    @ExceptionHandler ProblemDetail notFound(NotFound e) { return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage()); }
    @ExceptionHandler ProblemDetail other(Exception e)   { return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error"); }
}
void main() throws Exception {
    var mvc = mvc(new Api(), new Errors());
    System.out.println(call(mvc, get("/a")).contains("No order 5")); // prints true
    System.out.println(call(mvc, get("/b")).contains("secret"));     // prints false
}
```
Spring picks the handler with the closest type, so `NotFound` never lands in the general one. The general handler must log the exception, since the client no longer sees it. Add a trace id to the answer, and support can find the log line.

### Filter vs Interceptor vs AOP?
```java
static class Trace implements org.springframework.web.servlet.HandlerInterceptor {
    public boolean preHandle(HttpServletRequest r, HttpServletResponse s, Object handler) {
        System.out.println("interceptor: " + ((org.springframework.web.method.HandlerMethod) handler).getMethod().getName()); return true;
    }
}
@RestController static class Api { @GetMapping("/x") String hello() { System.out.println("controller"); return "ok"; } }
void main() throws Exception {
    Filter filter = (req, res, chain) -> { System.out.println("filter in"); chain.doFilter(req, res); System.out.println("filter out"); };
    var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new Api()).addFilters(filter).addInterceptors(new Trace()).build();
    call(mvc, get("/x"));
}
// prints filter in
// prints interceptor: hello
// prints controller
// prints filter out
```
The filter does not know which method will run; the interceptor does. Choose by need: every request, including static files and errors → filter. Something about controllers, such as an annotation on the method → interceptor. Service methods that have nothing to do with HTTP → AOP.

### RestTemplate vs RestClient vs WebClient?
```java
void main() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/price", x -> { x.sendResponseHeaders(200, 2); x.getResponseBody().write("42".getBytes()); x.close(); });
    server.createContext("/none", x -> { x.sendResponseHeaders(404, -1); x.close(); });
    server.start();
    var client = org.springframework.web.client.RestClient.create("http://127.0.0.1:" + server.getAddress().getPort());
    System.out.println(client.get().uri("/price").retrieve().body(String.class));                    // prints 42
    try { client.get().uri("/none").retrieve().body(String.class); }
    catch (org.springframework.web.client.HttpClientErrorException.NotFound e) { System.out.println("404"); } // prints 404
    server.stop(0);
}
```
`RestClient` reads like `WebClient` but simply waits for the answer. A 4xx or 5xx throws, so handle it or use `onStatus`. The defaults have no useful time limit, so set timeouts through the request factory, or in Boot with `spring.http.client.connect-timeout` and `read-timeout` (check the exact names for your version).

### What is CORS?
```java
@RestController @CrossOrigin(origins = "https://shop.example.com") static class Api { @GetMapping("/p") String p() { return "ok"; } }
void main() throws Exception {
    var good = mvc(new Api()).perform(get("/p").header("Origin", "https://shop.example.com")).andReturn().getResponse();
    System.out.println(good.getStatus() + " " + good.getHeader("Access-Control-Allow-Origin"));     // prints 200 https://shop.example.com
    System.out.println(call(mvc(new Api()), get("/p").header("Origin", "https://evil.example")));   // prints 403 Invalid CORS request
    System.out.println(call(mvc(new Api()), get("/p")));                                            // prints 200 ok
}
```
The third call, without an `Origin` header, is what `curl` or Postman sends, and it works. That is why "it works in Postman but not in the browser" points to CORS. For PUT or JSON requests the browser first asks with an `OPTIONS` request, which must not need a login. With Spring Security, also call `http.cors(...)`.

### Authentication vs authorization?
```java
import org.springframework.security.authentication.*;
import org.springframework.security.core.authority.AuthorityUtils;
void main() {
    var anna = UsernamePasswordAuthenticationToken.authenticated("anna", null, AuthorityUtils.createAuthorityList("ROLE_USER"));
    System.out.println(anna.isAuthenticated());                                                             // prints true
    System.out.println(anna.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))); // prints false
}
```
A hotel is a good picture: showing your passport at the desk is authentication; the key card that opens only your room is authorization. The first answers with 401 when it fails, the second with 403. A frequent gap is checking the role but not the owner: may user 5 read the invoice of user 6?

### OAuth 2.0 vs OpenID Connect vs JWT?
```java
void main() {
    String payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"anna\",\"scope\":\"orders:read\"}".getBytes());
    String jwt = "header." + payload + ".signature";
    System.out.println(new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]))); // prints {"sub":"anna","scope":"orders:read"}
}
```
Anybody can read a JWT; the signature only prevents changes. The usual flow for a web app: the browser goes to the login page of the provider, comes back with a short code, and the server exchanges the code for tokens (authorization code flow with PKCE). The access token is for the API; the ID token tells the app who logged in.

### How do you secure an API with JWT in Boot?
```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://login.example.com/realms/shop
          audiences: shop-api
```
At start-up or at the first request, Spring loads the public keys from the issuer. For each call it checks signature, expiry, issuer and audience, and turns `scope` into authorities such as `SCOPE_products:read`. Without the audience check, a token meant for another service of the same company would be accepted too. Because a JWT stays valid until it expires, keep it to 5 to 15 minutes.

### What is `@PreAuthorize`?
```java
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
@Service static class Invoices {
    @PreAuthorize("hasRole('ADMIN') or #p0 == authentication.name") public String read(String owner) { return "invoice of " + owner; }
}
@Configuration @org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity @Import(Invoices.class) static class App { }
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("anna", null, List.of()));
        System.out.println(c.getBean(Invoices.class).read("anna"));                      // prints invoice of anna
        try { c.getBean(Invoices.class).read("ben"); }
        catch (org.springframework.security.access.AccessDeniedException e) { System.out.println("denied"); } // prints denied
    }
}
```
Rules on URLs cannot say "only your own invoice", but this can. `#p0` is the first parameter; with `-parameters` you can write `#owner`. It works through a proxy, so a call from inside the class skips the check. In security, that is a hole and not just a surprise.

### Someone forged a JWT with another username. How do you know?
```java
static String sign(String text, java.security.PrivateKey key) throws Exception {
    var s = java.security.Signature.getInstance("SHA256withRSA"); s.initSign(key); s.update(text.getBytes());
    return Base64.getUrlEncoder().encodeToString(s.sign());
}
static boolean valid(String text, String signature, java.security.PublicKey key) throws Exception {
    var s = java.security.Signature.getInstance("SHA256withRSA"); s.initVerify(key); s.update(text.getBytes());
    return s.verify(Base64.getUrlDecoder().decode(signature));
}
void main() throws Exception {
    var keys = java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair();
    String signature = sign("user=anna", keys.getPrivate());
    System.out.println(valid("user=anna", signature, keys.getPublic()));    // prints true
    System.out.println(valid("user=admin", signature, keys.getPublic()));   // prints false
}
```
Only the login server has the private key, so nobody else can sign a changed text. Two known attacks to name: a token with `"alg":"none"`, and one that switches to HMAC and uses the public key as the secret. Both fail if the server fixes the algorithm. In real code use the library, never your own check.

### How do you store passwords? And secrets?
```java
void main() {
    var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(10);
    String a = encoder.encode("sunshine"), b = encoder.encode("sunshine");
    System.out.println(a.equals(b));                       // prints false
    System.out.println(encoder.matches("sunshine", a));    // prints true
    System.out.println(a.substring(0, 7));                 // prints $2a$10$
}
```
The same password gives two hashes, because each has its own random salt, so an attacker cannot use a ready-made table. `10` is the cost: each step up doubles the time. Fast hashes such as SHA-256 are wrong here, because a graphics card tries billions per second. If a secret was ever committed to Git, deleting the line is not enough: replace the secret.

### How do you prevent SQL injection?
```java
void main() {
    var jdbc = new JdbcTemplate(new DriverManagerDataSource(url()));
    jdbc.execute("create table users(name varchar(50))"); jdbc.update("insert into users values('anna')"); jdbc.update("insert into users values('ben')");
    String input = "x' or '1'='1";
    System.out.println(jdbc.queryForList("select * from users where name = '" + input + "'").size());   // prints 2
    System.out.println(jdbc.queryForList("select * from users where name = ?", input).size());          // prints 0
    var allowed = Map.of("name", "name", "newest", "created_at");
    System.out.println("order by " + allowed.getOrDefault("name; drop table users", "name"));           // prints order by name
}
```
The first query returned everybody. In the second, the database got the text as a value and never as SQL. JPQL built by joining strings is just as open to this attack. The last line shows how to handle sort columns, which cannot be bound.

### Unit vs slice vs integration test?
```java
interface Rates { int percent(String country); }
static class Tax { final Rates rates; Tax(Rates r) { rates = r; } int of(int cents, String c) { return cents * rates.percent(c) / 100; } }
void main() {
    Rates rates = org.mockito.Mockito.mock(Rates.class);
    org.mockito.Mockito.when(rates.percent("DE")).thenReturn(19);
    System.out.println(new Tax(rates).of(1000, "DE"));            // prints 190
    org.mockito.Mockito.verify(rates).percent("DE");
}
```
This is a unit test: milliseconds, and it checks the calculation. It would not notice a wrong SQL column or a wrong JSON field; for those you need a slice or an integration test. Sensible mix: many unit tests, a slice test for each controller and each special query, and a few integration tests for the main paths. Use a real PostgreSQL or Oracle in Testcontainers, since H2 behaves differently.

### How do you test static methods?
```java
static class Offer {
    private final java.time.Clock clock; Offer(java.time.Clock c) { clock = c; }
    boolean open() { return LocalDate.now(clock).isBefore(LocalDate.of(2026, 1, 1)); }
}
static java.time.Clock at(String time) { return java.time.Clock.fixed(Instant.parse(time), ZoneOffset.UTC); }
void main() {
    System.out.println(new Offer(at("2025-12-31T23:59:59Z")).open());   // prints true
    System.out.println(new Offer(at("2026-01-01T00:00:00Z")).open());   // prints false
}
```
With `LocalDate.now()` inside, this test would work until New Year and then fail. The injected clock lets you test the very last second. `mockStatic` is for old code you cannot change yet; close it, or it affects other tests.

### What are the main parts of the Spring Framework?
```java
@Configuration static class App {
    @Bean DataSource dataSource() { return new DriverManagerDataSource(url()); }                                   // data access
    @Bean String answer(@Value("#{6 * 7}") int n) { return "expression language: " + n; }                          // SpEL
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {                                              // context
        System.out.println(c.getBean(String.class));                                                               // prints expression language: 42
        System.out.println(new JdbcTemplate(c.getBean(DataSource.class)).queryForObject("select 1", Integer.class)); // prints 1
    }
}
```
The core container is always there; you add the rest as you need it. Interviewers sometimes ask about "layers" or "modules": naming core, AOP, data, web and test, with one sentence for each, is enough. Boot, Data, Security, Cloud and Batch are separate projects with their own versions.

### Why use Spring at all?
```java
@Service static class Transfers {
    private final JdbcClient db; Transfers(JdbcClient db) { this.db = db; }
    @Transactional public void move(int from, int to, int amount) {
        db.sql("update account set balance = balance - ? where id = ?").params(amount, from).update();
        if (db.sql("update account set balance = balance + ? where id = ?").params(amount, to).update() == 0) throw new IllegalArgumentException("no such account");
    }
}
@Configuration @EnableTransactionManagement @Import(Transfers.class) static class App {
    @Bean DataSource ds() { return new DriverManagerDataSource(url()); }
    @Bean JdbcClient db(DataSource ds) { return JdbcClient.create(ds); }
    @Bean PlatformTransactionManager tx(DataSource ds) { return new DataSourceTransactionManager(ds); }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        var db = c.getBean(JdbcClient.class);
        db.sql("create table account(id int, balance int)").update(); db.sql("insert into account values(1, 100)").update();
        try { c.getBean(Transfers.class).move(1, 99, 50); } catch (IllegalArgumentException e) { }
        System.out.println(db.sql("select balance from account").query(Integer.class).single()); // prints 100
    }
}
```
The money was taken, the second step failed, and Spring put it back. The business method has no `commit`, no `rollback`, no `close`. In plain JDBC, it would be about 25 lines, and one forgotten `rollback` loses money. The other side, worth admitting: much happens behind the scenes, so you need to understand proxies to find mistakes.

### In what ways can you configure Spring?
```java
@Component static class ByScan { }
@Configuration static class ByJava { @Bean Object byJava() { return "java"; } }
void main() {
    var c = new org.springframework.context.support.GenericApplicationContext();
    c.registerBean("byCode", String.class, () -> "code");                                // functional style
    new AnnotatedBeanDefinitionReader(c).register(ByScan.class, ByJava.class);
    c.refresh();
    System.out.println(c.getBean("byCode") + " " + c.getBean("byJava") + " " + c.getBeanNamesForType(ByScan.class).length); // prints code java 1
    c.close();
}
```
In a normal project: annotations for your own classes, `@Bean` for libraries. You meet XML when you maintain older systems; `@ImportResource("old.xml")` lets you move away from it step by step.

### What is autowiring, and how does Spring choose the bean?
```java
interface Sender { }
@Component("mail") static class Mail implements Sender { }
@Component("sms") static class Sms implements Sender { }
@Component static class Needs { Needs(Sender sender) { } }
@Component static class Asks { Asks(ObjectProvider<Runnable> maybe) { System.out.println("optional: " + maybe.getIfAvailable()); } }
void main() {
    new AnnotationConfigApplicationContext(Asks.class).close();                                      // prints optional: null
    try { new AnnotationConfigApplicationContext(Mail.class, Sms.class, Needs.class).close(); }
    catch (UnsatisfiedDependencyException e) { System.out.println(e.getMostSpecificCause().getClass().getSimpleName()); } // prints NoUniqueBeanDefinitionException
}
```
Know the two errors apart. `NoSuchBeanDefinition`: no candidate, so look at scanning, profiles and conditions. `NoUniqueBeanDefinition`: too many, so add `@Primary` or `@Qualifier`. Choosing by parameter name works only when the code is compiled with `-parameters`, and breaks when someone renames the parameter.

### Can you inject all beans of one type?
```java
interface Check { String run(); }
@Component @Order(2) static class Stock implements Check { public String run() { return "stock"; } }
@Component @Order(1) static class Fraud implements Check { public String run() { return "fraud"; } }
@Component static class Orders { Orders(List<Check> checks) { System.out.println(checks.stream().map(Check::run).toList()); } }
void main() { new AnnotationConfigApplicationContext(Stock.class, Fraud.class, Orders.class).close(); } // prints [fraud, stock]
```
To add a check, you add a class, and `Orders` does not change: open/closed in practice. If no bean of the type exists, the injection fails, unless you use `ObjectProvider<Check>` or `Optional<List<Check>>`.

### `@Configuration` vs `@Component` for `@Bean` methods?
```java
static class Pool { }
@Configuration static class Full { @Bean Pool pool() { return new Pool(); } @Bean List<Pool> users() { return List.of(pool(), pool()); } }
@Component static class Lite     { @Bean Pool pool() { return new Pool(); } @Bean List<Pool> users() { return List.of(pool(), pool()); } }
static boolean same(Class<?> config) {
    try (var c = new AnnotationConfigApplicationContext(config)) { var l = (List<?>) c.getBean("users"); return l.get(0) == l.get(1); }
}
void main() { System.out.println(same(Full.class) + " " + same(Lite.class)); } // prints true false
```
In the second class, every call of `pool()` made another object. With a real connection pool, that means twice the connections and one pool nobody closes. The safe style works in both: take what you need as a parameter, `List<Pool> users(Pool pool)`.

### Is a singleton bean thread-safe?
```java
@Service static class Bad {
    private int total;                                        // shared by all requests!
    int sum(List<Integer> cart) { total = 0; for (int x : cart) { total += x; Thread.yield(); } return total; }
}
@Service static class Good {
    int sum(List<Integer> cart) { int total = 0; for (int x : cart) total += x; return total; }   // local variable
}
void main() {
    var good = new Good();
    System.out.println(IntStream.range(0, 1000).parallel().allMatch(i -> good.sum(List.of(1, 2, 3)) == 6)); // prints true
}
```
With `Bad`, two customers at the same moment mix up their totals. It never shows up in a test with one user. Allowed in a singleton: final references to other beans, and concurrent classes such as `ConcurrentHashMap` or `AtomicLong`.

### How do you use a prototype bean inside a singleton?
```java
@Component @Scope("prototype") static class Report { }
@Component static class Wrong { @Autowired Report report; Report next() { return report; } }
@Component static class Right { @Autowired ObjectProvider<Report> reports; Report next() { return reports.getObject(); } }
void main() {
    try (var c = new AnnotationConfigApplicationContext(Report.class, Wrong.class, Right.class)) {
        var w = c.getBean(Wrong.class); var r = c.getBean(Right.class);
        System.out.println((w.next() == w.next()) + " " + (r.next() == r.next())); // prints true false
    }
}
```
`Wrong` is built once, so its field is filled once. Before using this at all, ask whether the object needs to be a bean. If it has no dependencies, `new Report()` is clearer.

### `@PostConstruct` and `@PreDestroy`?
```java
@Component static class Cache {
    final Map<String, Integer> data = new HashMap<>();
    @PostConstruct void warmUp() { data.put("EUR", 1); System.out.println("loaded " + data.size()); }
    @PreDestroy void close() { data.clear(); System.out.println("closed"); }
}
void main() { try (var c = new AnnotationConfigApplicationContext(Cache.class)) { System.out.println("running"); } }
// prints loaded 1
// prints running
// prints closed
```
An exception in `@PostConstruct` stops the start-up, so do not call a weak partner system there. A long warm-up delays the start and may fail the Kubernetes probe; do it after `ApplicationReadyEvent` instead. In Boot 3 and later, import both from `jakarta.annotation`; the old `javax` ones are ignored silently.

### What is a BeanPostProcessor?
```java
interface Hello { String say(); }
@Component static class Simple implements Hello { public String say() { return "hi"; } }
@Component static class Shouting implements BeanPostProcessor {
    public Object postProcessAfterInitialization(Object bean, String name) {
        return bean instanceof Hello h ? (Hello) () -> h.say().toUpperCase() + "!" : bean;      // replace the bean
    }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(Shouting.class, Simple.class)) { System.out.println(c.getBean(Hello.class).say()); } // prints HI!
}
```
The context holds the replacement, not the original. This is precisely how a bean with `@Transactional` becomes a proxy. A `BeanFactoryPostProcessor` works earlier, on the definitions, before any object exists; resolving `${…}` is an example.

### How do you run code at start-up?
```java
@Configuration static class App {
    @Bean org.springframework.boot.ApplicationRunner seed() { return args -> System.out.println("runner, dry run: " + args.containsOption("dry-run")); }
    @EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class) public void ready() { System.out.println("ready"); }
}
void main() {
    var app = new org.springframework.boot.SpringApplication(App.class);
    app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);
    app.run("--dry-run").close();
}
// prints runner, dry run: true
// prints ready
```
The order: beans are created, the server starts, runners run, and then the application is ready. If a runner throws, the application stops. With several instances, each one runs it, so do not put a data migration here: use Flyway, which takes a lock.

### What are Spring events?
```java
record OrderPlaced(int id) { }
@Service static class Orders { @Autowired ApplicationEventPublisher events; void place(int id) { events.publishEvent(new OrderPlaced(id)); System.out.println("place returns"); } }
@Component static class Mail  { @EventListener public void on(OrderPlaced e) { System.out.println("mail for " + e.id()); } }
void main() { try (var c = new AnnotationConfigApplicationContext(Orders.class, Mail.class)) { c.getBean(Orders.class).place(7); } }
// prints mail for 7
// prints place returns
```
The mail went out before `place` returned: events are synchronous, and an exception in the listener reaches the publisher. `Orders` does not know `Mail`, which also breaks circular dependencies. Use `@TransactionalEventListener` so that no mail is sent for an order that is rolled back. If the process dies, the event is lost; for important ones use an outbox table.

### `@Value` vs `@ConfigurationProperties`?
```java
import org.springframework.boot.context.properties.*;
import org.springframework.boot.context.properties.bind.DefaultValue;
@ConfigurationProperties("mail") @Validated record Mail(@NotBlank String host, @DefaultValue("25") int port, java.time.Duration timeout) { }
void main() {
    var source = new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(Map.of("mail.host", "smtp.local", "mail.port", "587", "mail.timeout", "5s"));
    var mail = new org.springframework.boot.context.properties.bind.Binder(source).bind("mail", Mail.class).get();
    System.out.println(mail.host() + " " + mail.port() + " " + mail.timeout()); // prints smtp.local 587 PT5S
}
```
The group is one type: easy to pass on and easy to create in a test. Text such as `5s` or `10MB` is converted for you, and `MAIL_HOST`, `mail.host` and `mail.HOST` all match. In an application you add `@ConfigurationPropertiesScan` and inject `Mail`; the `Binder` here only shows what Boot does inside.

### In what order does Boot read settings?
```java
@Configuration static class App { }
void main() {
    System.setProperty("color", "from -D");
    var app = new org.springframework.boot.SpringApplication(App.class);
    app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);
    app.setDefaultProperties(Map.of("color", "default", "size", "default"));
    try (var c = app.run("--color=argument")) {
        System.out.println(c.getEnvironment().getProperty("color")); // prints argument
        System.out.println(c.getEnvironment().getProperty("size"));  // prints default
    }
}
```
The idea behind the order: the closer to the running process, the stronger. So one jar can go through all environments, and only the environment variables differ. To find where a value comes from, look at `/actuator/env`, which hides the values themselves by default.

### What is a starter?
```xml
<parent>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-parent</artifactId>
  <version>4.0.0</version>
</parent>
<dependencies>
  <dependency>                              <!-- no version: the parent knows the right one -->
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
  </dependency>
</dependencies>
```
This one entry brings Hibernate, Spring Data, HikariCP and transactions, in versions tested together. A starter holds almost no code; the auto-configuration is what creates beans. If you cannot use the parent, import `spring-boot-dependencies` as a BOM. In your own company, a starter is a good way to share logging or security set-up.

### How do you switch off one auto-configuration?
```java
@Configuration @org.springframework.boot.autoconfigure.EnableAutoConfiguration static class App { }
static int pools(String... args) {
    var app = new org.springframework.boot.SpringApplication(App.class);
    app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);
    try (var c = app.run(args)) { return c.getBeanNamesForType(DataSource.class).length; }
}
void main() {
    System.out.println(pools("--spring.datasource.url=" + url())); // prints 1
    System.out.println(pools("--spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")); // prints 0
}
```
A typical case is "Failed to configure a DataSource" at start-up: a library brought in JPA, but you have no database. The better fix is often to remove the dependency. The package names changed in Boot 4, so an exclusion copied from an older project may no longer compile.

### `@Async`: how does it work, and where does it fail?
```java
import org.springframework.scheduling.annotation.*;
@Service static class Mail {
    @Async public CompletableFuture<String> send() { return CompletableFuture.completedFuture(Thread.currentThread().getName()); }
    public CompletableFuture<String> sendInside() { return send(); }
}
@Configuration @EnableAsync @Import(Mail.class) static class App {
    @Bean org.springframework.core.task.TaskExecutor taskExecutor() {
        var e = new org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor(); e.setCorePoolSize(2); e.setQueueCapacity(100); e.setThreadNamePrefix("mail-"); return e;
    }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        System.out.println(c.getBean(Mail.class).send().join());         // prints mail-1
        System.out.println(c.getBean(Mail.class).sendInside().join());   // prints main
    }
}
```
The second call ran in `main`: the proxy was skipped, silently. Three more limits: a `void` method hides its exceptions unless you set an `AsyncUncaughtExceptionHandler`, the transaction does not come along, and neither does the logged-in user. Work waiting in the queue is lost when the process stops.

### How do you schedule a job?
```java
void main() {
    var cron = org.springframework.scheduling.support.CronExpression.parse("0 0 2 * * MON-FRI");
    var friday = LocalDateTime.of(2026, 1, 2, 12, 0);
    System.out.println(cron.next(friday)); // prints 2026-01-05T02:00
}
```
Spring's cron has six fields, starting with **seconds**; the Unix one has five. A pasted Unix line therefore fails or runs at the wrong time. Test an expression like this before trusting it. Set `zone = "Europe/Berlin"`, or it uses the server's time. All scheduled jobs share a single thread by default, so one long job delays the others: raise `spring.task.scheduling.pool.size`.

### How does `@Cacheable` work?
```java
import org.springframework.cache.annotation.*;
@Service static class Prices {
    @org.springframework.cache.annotation.Cacheable("prices") public int of(String item) { System.out.println("database"); return item.length(); }
    @CacheEvict("prices") public void changed(String item) { }
}
@Configuration @EnableCaching @Import(Prices.class) static class App {
    @Bean org.springframework.cache.CacheManager cacheManager() { return new org.springframework.cache.concurrent.ConcurrentMapCacheManager(); }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        var p = c.getBean(Prices.class);
        p.of("pen"); p.of("pen"); p.changed("pen"); p.of("pen");
    }
}
// prints database
// prints database
```
Three reads, two of them from the database: the second was a hit, and the third came after the entry was removed. The simple map cache used here never deletes anything, so in production use Caffeine or Redis with a size and a time limit. The key is made from the arguments; forgetting the customer id in it would show one customer another's data.

### What is Spring Batch for?
```java
// not run
@Bean Step importStep(JobRepository repo, PlatformTransactionManager tx, ItemReader<Row> reader, ItemWriter<User> writer) {
    return new StepBuilder("import", repo)
            .<Row, User>chunk(1000, tx)                                  // one commit for each 1,000 rows
            .reader(reader).processor(Row::toUser).writer(writer)
            .faultTolerant().skip(ParseException.class).skipLimit(50)    // tolerate a few bad lines
            .build();
}
```
Imagine a file with two million lines that breaks at line 1,200,000. Batch saved its progress in the database, so a restart goes on from the last chunk. A home-made loop would start again and import a million rows twice. The same job with the same parameters cannot run twice by mistake, either. The builder has changed between versions, so check the documentation for yours.

### Aspect, join point, pointcut, advice, weaving?
```java
@Aspect @Component static class Security2 {                            // aspect
    @Pointcut("execution(* delete*(..))") void deletes() { }           // pointcut: which methods
    @Before("deletes()") public void check(JoinPoint p) {              // advice: what to do, and when
        System.out.println("check " + p.getSignature().getName() + Arrays.toString(p.getArgs()));   // join point: this call
    }
}
@Service static class Users { public void delete(int id) { System.out.println("deleted " + id); } public void read() { } }
@Configuration @EnableAspectJAutoProxy @Import({Security2.class, Users.class}) static class App { }
void main() { try (var c = new AnnotationConfigApplicationContext(App.class)) { c.getBean(Users.class).read(); c.getBean(Users.class).delete(5); } }
// prints check delete[5]
// prints deleted 5
```
**Weaving** is joining the two; Spring does it when the bean is created, by making the proxy. A pointcut on your own annotation, `@annotation(Audited)`, is safer than one on names, because renaming a method cannot switch it off by accident.

### Which kinds of advice are there?
```java
@Aspect @Component static class All {
    @Around("execution(* pay(..))") public Object around(ProceedingJoinPoint p) throws Throwable { System.out.println("around in"); try { return p.proceed(); } finally { System.out.println("around out"); } }
    @Before("execution(* pay(..))") public void before() { System.out.println("before"); }
    @AfterThrowing(value = "execution(* pay(..))", throwing = "e") public void failed(Exception e) { System.out.println("failed: " + e.getMessage()); }
    @After("execution(* pay(..))") public void after() { System.out.println("after"); }
}
@Service static class Bank { public void pay() { throw new IllegalStateException("no money"); } }
@Configuration @EnableAspectJAutoProxy @Import({All.class, Bank.class}) static class App { }
void main() { try (var c = new AnnotationConfigApplicationContext(App.class)) { try { c.getBean(Bank.class).pay(); } catch (IllegalStateException e) { } } }
// prints around in
// prints before
// prints failed: no money
// prints after
// prints around out
```
Take the weakest kind that does the job: `@Before` for a check, `@Around` only when you need the time or the result. In `@Around`, forgetting `proceed()` means that the real method never runs, and forgetting to return its value turns every result into null.

### What is a cross-cutting concern?
```java
static <T> T timed(String name, Supplier<T> work) {          // the same idea without a framework
    long start = System.nanoTime();
    try { return work.get(); }
    finally { System.out.println(name + " measured: " + (System.nanoTime() - start >= 0)); }
}
void main() { System.out.println(timed("report", () -> "42 pages")); }
// prints report measured: true
// prints 42 pages
```
Without AOP you would write such a call in hundreds of methods, and forget some. A sensible limit: business rules do not belong in an aspect, because someone who reads the method does not see them. Keep aspects for technical matters.

### JDK proxy vs CGLIB proxy?
```java
interface Pay { String now(); }
static class Card implements Pay { public String now() { return "paid"; } public final String fixed() { return "final"; } }
void main() {
    var factory = new org.springframework.aop.framework.ProxyFactory(new Card());
    System.out.println(factory.getProxy() instanceof Card);                                             // prints false
    factory.setProxyTargetClass(true);
    Object byClass = factory.getProxy();
    System.out.println((byClass instanceof Card) + " " + byClass.getClass().getSimpleName().contains("$$")); // prints true true
}
```
With the JDK proxy, injecting `Card` instead of `Pay` fails with "expected Card but was jdk.proxy…". The CGLIB one is a real subclass, so it works. Seeing `Card$$SpringCGLIB$$0` in a stack trace tells you that a proxy is involved. A `final` method on such a class runs on the proxy object itself, whose fields are empty, and that gives a surprising `NullPointerException`.

### What does JdbcTemplate do for you?
```java
record User(int id, String name) { }
void main() {
    var db = JdbcClient.create(new DriverManagerDataSource(url()));
    db.sql("create table users(id int primary key, name varchar(20))").update();
    db.sql("insert into users values(:id, :name)").param("id", 1).param("name", "Asha").update();
    System.out.println(db.sql("select * from users where id = :id").param("id", 1).query(User.class).optional()); // prints Optional[User[id=1, name=Asha]]
    System.out.println(db.sql("select * from users where id = 9").query(User.class).optional());                  // prints Optional.empty
}
```
Connection, statement and result set are opened and closed for you, also after an error. `JdbcClient` finds the record's components by column name. A trap in the older API: `queryForObject` throws `EmptyResultDataAccessException` when there is no row, and many people expect null.

### What is `DataAccessException`?
```java
void main() {
    var jdbc = new JdbcTemplate(new DriverManagerDataSource(url()));
    jdbc.execute("create table users(email varchar(50) unique)");
    jdbc.update("insert into users values('a@x.com')");
    try { jdbc.update("insert into users values('a@x.com')"); }
    catch (DuplicateKeyException e) { System.out.println("email is taken"); }              // prints email is taken
    try { jdbc.queryForList("select * from nothing"); }
    catch (DataAccessException e) { System.out.println(e.getClass().getSimpleName()); }    // prints BadSqlGrammarException
}
```
Oracle reports a duplicate as ORA-00001, H2 as 23505, and MySQL as 1062; Spring turns all of them into `DuplicateKeyException`. Catching it is also the right way to handle a unique email. Checking first with a SELECT leaves a gap in which another request can insert the same one.

### Programmatic vs declarative transactions?
```java
void main() {
    var ds = new DriverManagerDataSource(url()); var jdbc = new JdbcTemplate(ds);
    jdbc.execute("create table log(t varchar(20))");
    var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    String slow = "result of a slow call";                                 // outside: holds no connection
    int rows = tx.execute(status -> {                                      // inside: short
        jdbc.update("insert into log values('a')");
        if (slow.isEmpty()) status.setRollbackOnly();
        return jdbc.queryForObject("select count(*) from log", Integer.class);
    });
    System.out.println(rows); // prints 1
}
```
With `@Transactional` on the whole method, the slow call to another system would keep a database connection busy. Ten such requests empty the pool, and the application seems dead. `TransactionTemplate` also has no proxy trap, because you call it yourself.

### Spring vs EJB?
```java
@Service static class Orders { @Transactional public String place() { return "placed"; } }   // Spring: a plain class
// EJB: @Stateless public class Orders { public String place() { … } }                         needs a server such as WildFly
void main() { System.out.println(new Orders().place()); } // prints placed
```
You can create and test the Spring class with `new`. For old EJB 2, that was impossible: each bean needed several interfaces and XML, and Spring was made as an answer to that. EJB 3 took over many of Spring's ideas, so today they look alike. If you meet EJB in a job, it is normally about moving away from it.

### How does Spring Security handle a request?
```java
import org.springframework.security.web.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
@Configuration @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity static class App {
    @Bean SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a.anyRequest().authenticated()).httpBasic(b -> { }).build();
    }
}
void main() {
    try (var c = new org.springframework.web.context.support.AnnotationConfigWebApplicationContext()) {
        c.setServletContext(new MockServletContext()); c.register(App.class); c.refresh();
        var names = c.getBean(SecurityFilterChain.class).getFilters().stream().map(f -> f.getClass().getSimpleName()).toList();
        System.out.println(names.contains("CsrfFilter") + " " + names.contains("BasicAuthenticationFilter")); // prints true true
        System.out.println(names.getLast()); // prints AuthorizationFilter
    }
}
```
The last filter makes the final decision, after the ones before it have found out who you are. When you debug a strange 403, set `logging.level.org.springframework.security=TRACE`: the log then names the filter that refused. Because all this runs before Spring MVC, your `@ControllerAdvice` does not see these errors.

### How do you configure it now?
```java
// not run: two chains, the first match wins
@Bean @Order(1) SecurityFilterChain api(HttpSecurity http) throws Exception {
    return http.securityMatcher("/api/**")
            .csrf(c -> c.disable()).sessionManagement(s -> s.sessionCreationPolicy(STATELESS))
            .authorizeHttpRequests(a -> a.anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(withDefaults())).build();
}
@Bean @Order(2) SecurityFilterChain pages(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(a -> a.requestMatchers("/", "/css/**").permitAll().anyRequest().authenticated())
            .formLogin(withDefaults()).build();
}
```
Rules are read from top to bottom, and the first that fits decides. So `anyRequest()` must come last, and a wide rule above a narrow one switches the narrow one off. End with `authenticated()` or `denyAll()`, so that a new, forgotten URL is closed and not open. Changes when you migrate: `antMatchers` became `requestMatchers`, and `and()` was replaced by lambdas.

### `hasRole` vs `hasAuthority`?
```java
import org.springframework.security.authorization.*;
import org.springframework.security.core.authority.AuthorityUtils;
static boolean allowed(AuthorityAuthorizationManager<Object> rule, String granted) {
    var user = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("a", null, AuthorityUtils.createAuthorityList(granted));
    return rule.authorize(() -> user, null).isGranted();
}
void main() {
    System.out.println(allowed(AuthorityAuthorizationManager.hasRole("ADMIN"), "ROLE_ADMIN"));      // prints true
    System.out.println(allowed(AuthorityAuthorizationManager.hasRole("ADMIN"), "ADMIN"));           // prints false
    System.out.println(allowed(AuthorityAuthorizationManager.hasAuthority("ADMIN"), "ADMIN"));      // prints true
}
```
A role is only an authority with the prefix `ROLE_`. If the database holds `ADMIN` and the code says `hasRole("ADMIN")`, you get a 403 although everything looks right. For finer control, use authorities that name an action, such as `orders:write`, and let a role be a bundle of them.

### What is CSRF, and when can you turn the protection off?
```html
<!-- on the attacker's page: the browser would add your bank's cookie by itself -->
<form action="https://bank.example/transfer" method="post">
  <input name="to" value="attacker"><input name="amount" value="1000">
</form>
<script>document.forms[0].submit()</script>
```
The attacker cannot read the bank's page, so they do not know the hidden CSRF token, and the request fails. If your API reads an `Authorization: Bearer` header, the browser never sends it by itself, so there is nothing to abuse, and you may disable the protection. If you keep the JWT in a **cookie**, you need it again. `SameSite=Lax` cookies help, but treat them as a second line of defence.

### 401 vs 403?
```java
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
@Configuration @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity static class App {
    @Bean org.springframework.security.web.SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a.anyRequest().hasRole("ADMIN")).httpBasic(b -> { }).build();
    }
    @Bean UserDetailsService users() { return new org.springframework.security.provisioning.InMemoryUserDetailsManager(User.withUsername("anna").password("{noop}pw").roles("USER").build()); }
}
void main() throws Exception {
    try (var c = new org.springframework.web.context.support.AnnotationConfigWebApplicationContext()) {
        c.setServletContext(new MockServletContext()); c.register(App.class); c.refresh();
        var filter = c.getBean("springSecurityFilterChain", Filter.class);
        for (String login : new String[]{null, "anna:wrong", "anna:pw"}) {
            var request = new MockHttpServletRequest("GET", "/admin"); var response = new MockHttpServletResponse();
            if (login != null) request.addHeader("Authorization", "Basic " + Base64.getEncoder().encodeToString(login.getBytes()));
            filter.doFilter(request, response, new MockFilterChain());
            System.out.println(login + " " + response.getStatus());
        }
    }
}
// prints null 401
// prints anna:wrong 401
// prints anna:pw 403
```
Anna's password was right, so the server knows her and still says no. For the client the difference is practical: on 401, get a new token or show the login page; on 403, logging in again will not help. Some APIs answer 404 instead of 403, so that they do not reveal that the thing exists.

### What happens when a Spring Boot application starts?
```java
@Configuration static class App { @Bean Object one() { System.out.println("bean"); return "x"; } }
void main() {
    var app = new org.springframework.boot.SpringApplication(App.class);
    app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);
    app.addListeners((ApplicationListener<org.springframework.boot.context.event.SpringApplicationEvent>) e -> System.out.println(e.getClass().getSimpleName()));
    app.run().close();
}
// prints ApplicationStartingEvent
// prints ApplicationEnvironmentPreparedEvent
// prints ApplicationContextInitializedEvent
// prints ApplicationPreparedEvent
// prints bean
// prints ApplicationStartedEvent
// prints ApplicationReadyEvent
```
Settings are read before the context exists (second line), and that is why a bean cannot decide which profile is active. In a web application, the server starts between the beans and `ApplicationStartedEvent`. If the start is slow, `--debug` and the actuator's `startup` endpoint show which beans take the time.

### How do you change the port or the embedded server?
```yaml
server:
  port: ${PORT:8080}        # from the environment, or 8080
  shutdown: graceful        # finish running requests first
  tomcat:
    threads.max: 200        # requests at the same time
    accept-count: 100       # waiting queue
```
In tests, use `@SpringBootTest(webEnvironment = RANDOM_PORT)` with `@LocalServerPort`, so that two builds on one machine do not collide. Changing the server is rarely needed; Tomcat is fine. Undertow is not available in Boot 4, because it does not yet support the servlet version Boot needs.

### How do you turn on HTTPS in Spring Boot?
```yaml
# keytool -genkeypair -alias shop -keyalg EC -storetype PKCS12 -keystore shop.p12      (for local tests only)
spring.ssl.bundle.jks.shop:
  keystore:
    location: file:/secrets/shop.p12
    password: ${KEYSTORE_PASSWORD}
server:
  port: 8443
  ssl.bundle: shop
```
When the load balancer ends HTTPS, the application sees plain HTTP and builds wrong links and redirects, starting with `http://`. Set `server.forward-headers-strategy: framework`, so that it trusts `X-Forwarded-Proto`. Let the certificate be renewed automatically: an expired one is among the most common causes of an outage.

### What does DevTools do, and is it safe in production?
```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-devtools</artifactId>
  <scope>runtime</scope>
  <optional>true</optional>       <!-- does not pass on to projects that use this one -->
</dependency>
```
It uses two class loaders: one for libraries, which stays, and one for your classes, which is thrown away and built again. So a restart takes one or two seconds. It also turns template caches off. The same trick causes a strange "Order cannot be cast to Order", when a cached object comes from the old loader. The remote mode is the dangerous part; never use it in production.

### Two libraries need different versions of the same jar. What do you do?
```bash
mvn dependency:tree -Dincludes=com.fasterxml.jackson.core
# shop:1.0
# +- lib-a:2.1 -> jackson-databind:2.17.0
# \- lib-b:1.4 -> (jackson-databind:2.9.8 omitted for conflict with 2.17.0)
```
Maven picks the one nearest to your project, not the newest; Gradle picks the newest. Try to settle on the higher version, and run the tests of whatever uses the older one. The order of steps: update the library that lags behind, then fix the version, then exclude. If both versions are truly needed, one library must be "shaded", that is, repackaged under another package name.

### Why is singleton the default scope?
```java
@Service static class PriceService { int withTax(int cents) { return cents * 119 / 100; } }    // no fields that change
void main() {
    try (var c = new AnnotationConfigApplicationContext(PriceService.class)) {
        var ids = IntStream.range(0, 100).mapToObj(i -> System.identityHashCode(c.getBean(PriceService.class))).collect(Collectors.toSet());
        System.out.println(ids.size() + " " + c.getBean(PriceService.class).withTax(1000)); // prints 1 1190
    }
}
```
A hundred requests, one object. Building a service with all its dependencies and proxies for every request would waste time and create garbage. It fits the way services are written: data comes in as parameters and goes out as results. The rule you must keep in return: no changing fields.

### Request vs session scope?
```java
// not run
@Component @RequestScope class RequestInfo { private String traceId; /* getter, setter */ }
@Component @SessionScope class Cart implements Serializable { private final List<Long> items = new ArrayList<>(); }

@Service class Orders {                       // a singleton …
    private final Cart cart;                  // … holds a proxy that finds the cart of the current user
    Orders(Cart cart) { this.cart = cart; }
}
```
`@RequestScope` is short for a scope plus `proxyMode = TARGET_CLASS`. Without the proxy, the start fails, because at start-up there is no request. In another thread, such as `@Async`, there is none either, and you get "No thread-bound request found". With several servers, session data has to be shared, for example with Spring Session and Redis, so many APIs avoid it.

### What do `ModelAndView`, `ViewResolver` and `BindingResult` do?
```java
static class Form { @NotBlank private String name; public String getName() { return name; } public void setName(String n) { name = n; } }
@Controller static class Pages {
    @PostMapping("/users") String save(@Valid @ModelAttribute("form") Form form, org.springframework.validation.BindingResult result) {
        return result.hasErrors() ? "user-form" : "redirect:/users";
    }
}
void main() throws Exception {
    var mvc = mvc(new Pages());
    System.out.println(mvc.perform(post("/users").param("name", "")).andReturn().getModelAndView().getViewName());      // prints user-form
    System.out.println(mvc.perform(post("/users").param("name", "Asha")).andReturn().getModelAndView().getViewName());  // prints redirect:/users
}
```
With errors, the form is shown again, with the values the user typed. On success comes a redirect, so that pressing "reload" does not send the form twice (post, redirect, get). If `BindingResult` is missing or not directly after the form, Spring answers 400 by itself. A resolver would turn `user-form` into `templates/user-form.html`.

### How do you accept and return only JSON?
```java
@RestController static class Api {
    @PostMapping(value = "/u", consumes = "application/json", produces = "application/json") Map<String, Object> save(@RequestBody Map<String, Object> body) { return body; }
}
void main() throws Exception {
    var mvc = mvc(new Api());
    System.out.println(call(mvc, post("/u").contentType("application/json").content("{\"a\":1}")));                            // prints 200 {"a":1}
    System.out.println(call(mvc, post("/u").contentType("text/plain").content("a")));                                          // prints 415
    System.out.println(call(mvc, post("/u").contentType("application/json").content("{}").accept("application/xml")));         // prints 406
    System.out.println(call(mvc, post("/u").contentType("application/json").content("{broken")));                              // prints 400
}
```
Four outcomes to know: fine, a wrong type sent, a wrong type asked for, and broken JSON. To set it for all methods, put it into `@RequestMapping` on the class. JSON is the default in Boot anyway, so the setting mostly documents the contract.

### How do you return a file for download?
```java
@RestController static class Files2 {
    @GetMapping("/report") ResponseEntity<byte[]> report() {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", ContentDisposition.attachment().filename("report 2026.pdf").build().toString())
                .body(new byte[]{1, 2, 3});
    }
}
void main() throws Exception {
    var r = mvc(new Files2()).perform(get("/report")).andReturn().getResponse();
    System.out.println(r.getHeader("Content-Disposition"));                 // prints attachment; filename="report 2026.pdf"
    System.out.println(r.getContentType() + " " + r.getContentLength());    // prints application/pdf 3
}
```
`attachment` saves the file, `inline` shows it in the browser. A `byte[]` is fine for small files. For large ones return a `FileSystemResource` or a `StreamingResponseBody`, so the file never sits in memory as a whole. Never build the path from a name in the URL: `../../etc/passwd` is the first thing an attacker tries.

### How do you add your own Actuator endpoint?
```java
import org.springframework.boot.health.contributor.*;
@Component static class QueueHealth implements HealthIndicator {
    int waiting = 1200;
    public Health health() { return (waiting < 1000 ? Health.up() : Health.down()).withDetail("waiting", waiting).build(); }
}
void main() {
    var h = new QueueHealth().health();
    System.out.println(h.getStatus() + " " + h.getDetails()); // prints DOWN {waiting=1200}
}
```
The bean appears as `queue` under `/actuator/health`. Be careful: one `DOWN` makes the whole result `DOWN`, and Kubernetes may take the pod out of service. A long queue is better shown as a metric with an alarm: `Gauge.builder("queue.waiting", …)`. In Boot 3, the classes are in `org.springframework.boot.actuate.health`.

### How do you implement single sign-on?
```yaml
spring.security.oauth2.client:
  registration.company:
    client-id: shop
    client-secret: ${CLIENT_SECRET}
    scope: openid, profile, email
  provider.company:
    issuer-uri: https://login.example.com/realms/staff
```
With `http.oauth2Login(withDefaults())`, that is all. What happens: an unknown user is sent to the provider and logs in there, or is already logged in from another application, and that is the "single" part. They come back with a code, and Spring exchanges it for tokens and opens a session. Mention logout too: ending the session in your application does not end it at the provider, unless you configure OIDC logout.

### What kinds of token are there?
```java
record Tokens(String access, Instant expires, String refresh) {
    boolean needsRefresh(Instant now) { return !now.isBefore(expires.minusSeconds(30)); }     // a little early
}
void main() {
    var t = new Tokens("ey…", Instant.parse("2026-01-01T10:05:00Z"), "r1");
    System.out.println(t.needsRefresh(Instant.parse("2026-01-01T10:00:00Z"))); // prints false
    System.out.println(t.needsRefresh(Instant.parse("2026-01-01T10:04:45Z"))); // prints true
}
```
A stolen access token works for minutes only. The refresh token lives longer, so it stays on the server or in an `HttpOnly` cookie, and is replaced each time it is used. An opaque token can be blocked at once, but every request must ask the login server. A JWT is checked locally and quickly, but cannot be taken back early.

### Spring MVC vs Jersey?
```java
@RestController @RequestMapping("/users") static class SpringApi {
    @GetMapping("/{id}") String get(@PathVariable("id") int id) { return "user " + id; }
}
// Jersey (Jakarta REST), the same endpoint:
// @Path("/users") public class UsersResource {
//     @GET @Path("/{id}") @Produces("application/json") public User get(@PathParam("id") int id) { … }
// }
void main() throws Exception { System.out.println(call(mvc(new SpringApi()), get("/users/3"))); } // prints 200 user 3
```
The ideas map one to one: `@PathParam` is `@PathVariable`, `@QueryParam` is `@RequestParam`, `ExceptionMapper` is `@ExceptionHandler`. In a Spring project, MVC works together with validation, security and tests without extra steps. You would choose the standard for Quarkus or an application server.

### Can you use JPA with MongoDB?
```java
// not run
@Document("orders")
record Order(@Id String id, String customer, List<Line> lines) { }        // lines are stored inside the order
interface Orders extends MongoRepository<Order, String> {
    List<Order> findByCustomer(String customer);                           // the same naming rules as in Spring Data JPA
}
```
There are no joins to map, no lazy loading and no dirty checking: you change the object and call `save`. The design differs as well: data that is read together is stored together. For the often asked "primary and foreign key in MongoDB": `_id` is the primary key; a foreign key is only a stored id that the database does not check.
