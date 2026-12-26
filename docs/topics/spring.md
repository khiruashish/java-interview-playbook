# Spring and Spring Boot

Say which version you used. Spring Boot 3 needs Java 17+ and moved from `javax.*` to `jakarta.*`; Spring Boot 4 builds on Spring Framework 7.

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

Two fixes to your 2025 version: it returned `ex.getMessage()` for 500s, which can leak SQL or internal details, and it used 404 for an id of 0 or less, which is invalid input: 400. Also note that a plain `Exception` handler catches Spring's own exceptions (405, 415...) and turns them into 500s; extend `ResponseEntityExceptionHandler` to keep the right codes.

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
