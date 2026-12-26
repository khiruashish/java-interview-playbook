# Spring and Spring Boot

Say which version you used. Spring Boot 3 needs Java 17+ and moved from `javax.*` to `jakarta.*`; Spring Boot 4 builds on Spring Framework 7.

The examples run on Java 25, Spring Boot 4.2 (Spring 7.1), Jakarta Persistence 3.2 and Hibernate 7.4 with an H2 database, unless they start with "not run". Common imports are left out. `mvc(…)`, `call(…)`, `db(…)`, `statements(…)`, `connect(…)` and `url()` are short set-up methods from [Helper.java](https://github.com/khiruashish/java-interview-playbook/blob/main/tools/libs/helper/playbook/Helper.java).

## Core

### IoC vs DI?

IoC is the principle: the container, not your code, creates and connects objects. DI is how Spring does it: it passes in what each bean needs.

### Constructor vs setter vs field injection?

Prefer the constructor: fields can be `final`, the object is never half-built, and unit tests need no Spring. With one constructor, `@Autowired` is unnecessary. Use a setter for optional dependencies. Avoid field injection.

!!! warning "Trap"

    Older notes say constructor injection "works better for many properties". A constructor with many parameters really means the class does too much.

### BeanFactory vs ApplicationContext?

BeanFactory is the basic container and creates beans on request. ApplicationContext extends it with eager singleton creation, events, i18n and automatic detection of post-processors, which is why annotations work out of the box.

### Bean scopes?

`singleton` (default, one per container), `prototype` (new for each request to the container), and for the web `request`, `session`, `application` and `websocket`. `global-session` was removed in Spring 5.

!!! warning "Trap"

    A prototype injected into a singleton is created only once. Use `ObjectProvider<T>` or `@Lookup`. Spring does not call destroy methods on prototypes.

### Bean life cycle?

Instantiate, inject dependencies, `*Aware` callbacks, `postProcessBeforeInitialization` (this runs `@PostConstruct`), `afterPropertiesSet`, custom init method, `postProcessAfterInitialization` (AOP proxies are made here), in use, then `@PreDestroy`, `destroy()`, custom destroy method.

### `@Bean` vs `@Component`?

`@Component` goes on your own class, found by scanning. `@Bean` goes on a method in a `@Configuration` class, for objects you build yourself, such as library classes.

### `@Component`, `@Service`, `@Repository`, `@Controller`?

All are detected by scanning. `@Repository` also translates persistence exceptions to `DataAccessException`. `@Controller` handles web requests. `@Service` adds only meaning.

### `@Primary` vs `@Qualifier`?

With several beans of one type, `@Primary` marks the default and `@Qualifier("name")` picks one at the injection point. Qualifier wins. Inject `List<PaymentGateway>` or `Map<String, PaymentGateway>` to get them all.

### What about a circular dependency?

Spring Boot 2.6+ fails at start-up by default. Fix the design: move the shared part into a third bean, or publish an event. `@Lazy` on one side is a workaround.

### What is AOP, and what is its proxy trap?

It puts cross-cutting code (transactions, security, logging) into aspects. Spring AOP uses run-time proxies and intercepts only method calls on Spring beans; AspectJ weaves bytecode and can do more. **Trap:** a method calling another method on `this` bypasses the proxy, so `@Transactional`, `@Async` or `@Cacheable` on the second has no effect.

## Boot

### Spring vs Spring Boot?

Boot adds auto-configuration, starter dependencies with matched versions, an embedded server and production tools (Actuator). It does not replace Spring.

### What does `@SpringBootApplication` do?

`@SpringBootConfiguration` + `@EnableAutoConfiguration` + `@ComponentScan` (from that class's package downwards, so beans in a sibling package are missed).

### How does auto-configuration work?

Boot reads candidate classes from `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` and applies those whose conditions match (`@ConditionalOnClass`, `@ConditionalOnMissingBean`...). Your own bean wins. Run with `--debug` to see why each one matched. Before Boot 2.7 the list was in `spring.factories`.

### `application.properties` and `application-dev.properties` both exist. Which loads?

Both, if `dev` is active; the profile file overrides matching keys. Without the profile, only the first. Activate it with `SPRING_PROFILES_ACTIVE=dev`. Environment variables override both files, and command-line arguments override those.

### `@Value` key is missing: does the app start?

No, it fails with "Could not resolve placeholder". Give a default: `@Value("${timeout:30}")`. For groups of settings prefer `@ConfigurationProperties` with `@Validated`.

### One bean in DEV, another in UAT?

Two beans of the same type, one with `@Profile("dev")`, one with `@Profile("uat")`, or `@ConditionalOnProperty`.

### What is Actuator?

Endpoints for health, metrics, loggers and more. Only `health` is exposed over HTTP by default. Never expose `env` or `heapdump` publicly. Kubernetes uses `/actuator/health/liveness` and `/readiness`.

### How do you connect two databases?

Two `DataSource` beans, one `@Primary`, each with its own `EntityManagerFactory`, transaction manager and repository package. One local transaction cannot cover both; see [transactions](jpa-transactions.md).

## Web and REST

### `@Controller` vs `@RestController`?

`@RestController` = `@Controller` + `@ResponseBody`: the return value becomes the response body rather than a view name.

### `@PathVariable` vs `@RequestParam`?

Path identifies a resource (`/orders/42`); query parameters filter, sort or page (`/orders?status=open&page=0`). JAX-RS calls the second one `@QueryParam`.

!!! warning "Trap"

    Older notes say you can omit the name when it matches. That works only if code is compiled with `-parameters`. Boot's Maven and Gradle plugins set it, but since Boot 3.2 there is no fallback, so a plain IDE or `javac` build can fail at run time.

### PUT vs PATCH vs POST? Which are idempotent?

POST creates or processes and is not idempotent. PUT replaces the whole resource and is idempotent. PATCH changes part of it and is not guaranteed to be. GET, HEAD, OPTIONS and DELETE are idempotent: repeating them leaves the server in the same state, even if the status differs. Make POST safe to retry with an `Idempotency-Key`.

### Which status codes should you know?

200 OK, 201 Created (with `Location`), 202 Accepted, 204 No Content, 400 invalid input, **401 not authenticated**, **403 authenticated but not allowed**, 404 Not Found, 409 Conflict, 422 semantic error, 429 Too Many Requests, 500 server bug, 502/503/504 upstream or overload problems.

### How do you handle exceptions globally?

```java
@RestControllerAdvice
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail notFound(ResourceNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
    }
}
```

Two mistakes seen in older examples: they return `ex.getMessage()` for 500s, which can leak SQL or internal details, and they use 404 for an id of 0 or less, which is invalid input: 400. Also note that a plain `Exception` handler catches Spring's own exceptions (405, 415...) and turns them into 500s; extend `ResponseEntityExceptionHandler` to keep the right codes.

### Filter vs Interceptor vs AOP?

A servlet filter runs before Spring MVC and sees every request (security, request ids). A `HandlerInterceptor` knows which controller method will run. AOP works on any bean method. To log request and response bodies, use a filter with the content-caching wrappers, and mask personal data.

### RestTemplate vs RestClient vs WebClient?

`RestClient` (Spring 6.1) is the modern choice for blocking calls. `WebClient` is for reactive or streaming. `RestTemplate` is the older API. Always set connect and read timeouts.

### What is CORS?

A *browser* rule: a page from one origin may call another only if that server allows it. Configure exact origins on the server. It does not protect an API from non-browser clients.

## Security

### Authentication vs authorization?

Who are you, and what may you do.

### OAuth 2.0 vs OpenID Connect vs JWT?

OAuth 2.0 is a framework for *delegated access*. OpenID Connect adds login on top. JWT is only a *token format*: signed, not encrypted, so never put secrets in it. They are not alternatives to each other.

### How do you secure an API with JWT in Boot?

```java
@Bean
SecurityFilterChain api(HttpSecurity http) throws Exception {
    return http
        .csrf(csrf -> csrf.disable())      // only because no cookies are used for authentication
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a
            .requestMatchers("/actuator/health").permitAll()
            .requestMatchers(HttpMethod.GET, "/products/**").hasAuthority("SCOPE_products:read")
            .anyRequest().authenticated())
        .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
        .build();
}
```

With `issuer-uri` set, Spring checks the signature, expiry and issuer; configure the audience as well. Keep access tokens short-lived. `WebSecurityConfigurerAdapter` was removed in Spring Security 6.

### What is `@PreAuthorize`?

A check before the method runs: `@PreAuthorize("hasRole('ADMIN') or #id == authentication.name")`. It needs `@EnableMethodSecurity`.

### Someone forged a JWT with another username. How do you know?

The signature will not verify without the private key. Reject the token, and never accept the `none` algorithm or let the token choose its own.

### How do you store passwords? And secrets?

Passwords: a slow salted hash (bcrypt or Argon2) through `PasswordEncoder`, never encryption. Application secrets: a vault or secret manager, never Git.

### How do you prevent SQL injection?

Bind parameters everywhere. Column or table names cannot be bound, so check them against an allow-list.

## Testing

### Unit vs slice vs integration test?

Unit: JUnit + Mockito, no Spring. Slice: `@WebMvcTest` or `@DataJpaTest` loads one layer. Integration: `@SpringBootTest`, with Testcontainers for a real database. `@MockBean` was deprecated in Boot 3.4 in favour of `@MockitoBean`.

### How do you test static methods?

`try (var mocked = Mockito.mockStatic(Util.class))`. Better: wrap the call in a small bean, or inject a `Clock` in place of `LocalDate.now()`.

## More on the container

### What are the main parts of the Spring Framework?

Core container (beans, context, expression language), AOP, data access (JDBC, ORM, transactions), web (MVC and WebFlux), messaging and testing. Spring Boot, Data, Security, Cloud and Batch are separate projects built on it.

### Why use Spring at all?

It creates and connects objects for you, so classes stay plain and easy to test. It also takes away repeated code for transactions, JDBC, security and web handling.

### In what ways can you configure Spring?

Annotations (`@Component` and scanning), Java classes (`@Configuration` with `@Bean`), and XML in older projects. All three can be mixed.

### What is autowiring, and how does Spring choose the bean?

Spring finds a bean by type. If several match, it uses `@Qualifier`, then `@Primary`, then the parameter name. If none match, start-up fails unless you ask for `Optional<T>` or `ObjectProvider<T>`.

!!! warning "Trap"

    Old notes list XML modes: `byName`, `byType`, `constructor`, `autodetect`. `autodetect` is gone, and the others matter only for XML.

### Can you inject all beans of one type?

Yes: `List<PaymentHandler>` or `Map<String, PaymentHandler>`, where the key is the bean name. It is a clean way to build a strategy pattern. `@Order` sets the order of the list.

### `@Configuration` vs `@Component` for `@Bean` methods?

In a `@Configuration` class, one `@Bean` method calling another still gets the shared bean, because Spring wraps the class. In a plain `@Component`, it is a normal call and creates a second object.

### Is a singleton bean thread-safe?

No. Spring makes one instance and shares it between all requests. Keep it free of changing fields.

### How do you use a prototype bean inside a singleton?

Injected directly, it is created once and then never changes. Ask for a new one each time with `ObjectProvider<T>.getObject()`.

### `@PostConstruct` and `@PreDestroy`?

They run after injection is complete and before the bean is destroyed. Use them to warm up a cache or close a resource. Spring does not call `@PreDestroy` on prototype beans.

### What is a BeanPostProcessor?

A hook that sees every bean before and after initialisation. Spring uses it to create the proxies for `@Transactional`, `@Async` and AOP.

### How do you run code at start-up?

`ApplicationRunner` or `CommandLineRunner`, or an `@EventListener(ApplicationReadyEvent.class)`.

### What are Spring events?

One bean publishes an object with `ApplicationEventPublisher`; others listen with `@EventListener`. They run in the same thread by default. `@TransactionalEventListener` waits until the transaction has committed, which suits sending an email.

### `@Value` vs `@ConfigurationProperties`?

`@Value` reads one setting. `@ConfigurationProperties` maps a whole group to a class or record, and checks it with `@Validated`.

### In what order does Boot read settings?

Later sources win: `application.yml`, then the profile file, then environment variables, then command-line arguments. `SPRING_DATASOURCE_URL` sets `spring.datasource.url`.

### What is a starter?

A dependency that brings a set of libraries that work together, such as `spring-boot-starter-web`. The parent POM fixes their versions.

### How do you switch off one auto-configuration?

`@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)`. Run with `--debug` to see which ones applied and why.

### `@Async`: how does it work, and where does it fail?

The method runs on another thread and returns `void` or a `CompletableFuture`. It needs `@EnableAsync`, does nothing when called from the same class, and does not carry over the transaction.

### How do you schedule a job?

`@Scheduled(cron = "0 0 2 * * *")` with `@EnableScheduling`.

!!! warning "Trap"

    With three instances, the job runs three times. Use a lock such as ShedLock, or Quartz with a database.

### How does `@Cacheable` work?

A proxy looks in the cache first and calls the method only on a miss. `@CacheEvict` removes and `@CachePut` updates. Like every proxy feature, it is skipped for calls inside the same class.

### What is Spring Batch for?

Large jobs with no user waiting: read, process, write in chunks, for example 1,000 rows per transaction. A **job** has **steps**; a step has a reader, processor and writer. It records progress, so a failed job can restart where it stopped.

## AOP in detail

### Aspect, join point, pointcut, advice, weaving?

The **aspect** is the class with the shared behaviour. A **join point** is a place where it could run; in Spring, always a method call. A **pointcut** picks some of them. **Advice** is the code that runs. **Weaving** links them, at run time through a proxy.

### Which kinds of advice are there?

`@Before`, `@AfterReturning`, `@AfterThrowing`, `@After` (always, like finally) and `@Around`, which can change the arguments and result, or skip the call.

### What is a cross-cutting concern?

Work that many classes need but that is not their main job: logging, security, transactions, timing.

### JDK proxy vs CGLIB proxy?

A JDK proxy implements the bean's interfaces. CGLIB makes a subclass, so it cannot override final classes or methods. Spring Boot uses CGLIB by default.

## Data access

### What does JdbcTemplate do for you?

Opens and closes everything, turns `SQLException` into clear unchecked exceptions, and maps rows with a `RowMapper`. In new code, `JdbcClient` offers the same with a simpler style.

### What is `DataAccessException`?

The parent of Spring's database exceptions, such as `DuplicateKeyException`. They are the same for every database and unchecked, so you catch only what you can handle.

### Programmatic vs declarative transactions?

Declarative is `@Transactional`: clear, and right almost always. Programmatic is `TransactionTemplate`: useful when only part of a method should be in the transaction.

### Spring vs EJB?

EJB needs an application server and gives transactions, security and pooling through it. Spring gives the same to plain classes in any Java process. New projects rarely choose EJB.

## Security in detail

### How does Spring Security handle a request?

A chain of servlet filters runs before your controller. One reads the login data, an `AuthenticationManager` checks it, and the result is stored in the `SecurityContext`. A later filter checks the access rules.

### How do you configure it now?

With a `SecurityFilterChain` bean. `WebSecurityConfigurerAdapter`, seen in most old notes, was removed in Spring Security 6.

```java
@Bean
SecurityFilterChain api(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(a -> a
                    .requestMatchers("/public/**").permitAll()
                    .requestMatchers("/admin/**").hasRole("ADMIN")
                    .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
            .build();
}
```

### `hasRole` vs `hasAuthority`?

`hasRole("ADMIN")` checks for `ROLE_ADMIN`; `hasAuthority("ADMIN")` checks for exactly `ADMIN`. Mixing them up is a common cause of a 403.

### What is CSRF, and when can you turn the protection off?

Another site makes the user's browser send a request with their cookie. Spring adds a secret token to stop it. You can turn it off for an API that uses only a bearer token in a header and no cookies.

### 401 vs 403?

401: we do not know who you are. 403: we know, and you may not do this.

## Asked in real interviews

### What happens when a Spring Boot application starts?

`SpringApplication.run` reads the settings, creates the application context, scans for components, applies auto-configuration, creates the singleton beans, and starts the embedded server. Then the start-up runners run.

### How do you change the port or the embedded server?

`server.port=9090`; `0` picks a free one. To use Jetty, exclude the Tomcat starter and add the Jetty starter.

### How do you turn on HTTPS in Spring Boot?

Set `server.ssl.key-store`, its password and type, or use an SSL bundle. In production, HTTPS usually ends at the load balancer.

### What does DevTools do, and is it safe in production?

It restarts the app when classes change. It is switched off when you run a packaged jar, and you mark it `developmentOnly` or `optional`, so it is not shipped.

### Two libraries need different versions of the same jar. What do you do?

Look with `mvn dependency:tree`. Maven takes the version nearest to your project. Fix the version in `dependencyManagement`, or exclude the wrong one. `NoSuchMethodError` at run time is the typical sign.

### Why is singleton the default scope?

Most beans keep no state, so one instance is enough and saves memory and time.

### Request vs session scope?

One bean per HTTP request, or one per user session. To inject either into a singleton, Spring puts a proxy in between.

### What do `ModelAndView`, `ViewResolver` and `BindingResult` do?

`ModelAndView` holds the data and the page name. `ViewResolver` turns the name into a template. `BindingResult` holds validation errors, and must come directly after the validated parameter.

### How do you accept and return only JSON?

`@PostMapping(consumes = "application/json", produces = "application/json")`. Other formats get 415 or 406.

### How do you return a file for download?

A `ResponseEntity<Resource>` with `Content-Disposition: attachment; filename="report.pdf"` and the right content type. For large files, stream it or use a pre-signed URL.

### How do you add your own Actuator endpoint?

A bean with `@Endpoint(id = "build")` and a method marked `@ReadOperation`. For a health check, implement `HealthIndicator`.

### How do you implement single sign-on?

Use OpenID Connect with a provider such as Keycloak, Entra ID or Okta. In Boot: the OAuth2 client starter plus the client id, secret and issuer. The user signs in once and every app trusts that provider.

### What kinds of token are there?

Access token: short-lived, sent with each call. Refresh token: gets a new access token. ID token: says who the user is, for the client only. Tokens are either readable (JWT) or opaque, which the server must look up.

### Spring MVC vs Jersey?

Jersey implements the Jakarta REST standard (`@Path`, `@GET`). Spring MVC has its own annotations. In a Spring project, use MVC.

### Can you use JPA with MongoDB?

Not in the usual way. Use Spring Data MongoDB with `@Document` and `MongoRepository`; the style is alike, but it is not JPA.
