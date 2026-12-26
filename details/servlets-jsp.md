### What is a servlet, and how does Spring use it?
```java
@WebServlet("/hello") static class Hello extends HttpServlet {
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException { res.getWriter().print("Hello " + req.getParameter("name")); }
}
void main() {
    try (var site = site(new Hello())) { System.out.println(site.get("/hello?name=Asha")); }                             // prints 200 Hello Asha
    System.out.println(HttpServlet.class.isAssignableFrom(org.springframework.web.servlet.DispatcherServlet.class));   // prints true
}
```
`site(…)` starts a real Tomcat 11 with the given servlets and sends real HTTP requests. The last line shows that Spring's `DispatcherServlet` is an ordinary servlet too. It is mapped to `/`, looks up which controller method fits the URL, converts the parameters, calls the method and writes the result as JSON.

### Life cycle?
```java
@WebServlet("/a") static class Life extends HttpServlet {
    Life() { System.out.println("constructor"); }
    @Override public void init() { System.out.println("init"); }
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) { System.out.println("doGet"); }
    @Override public void destroy() { System.out.println("destroy"); }
}
void main() { try (var site = site(new Life())) { site.get("/a"); site.get("/a"); } }
// prints constructor
// prints init
// prints doGet
// prints doGet
// prints destroy
```
Two requests, but one object and one `init`. Without `load-on-startup`, `init` runs at the first request, so the first user waits. `destroy` runs at a normal shutdown, not when the process is killed, so never rely on it to save data.

### Is a servlet thread-safe?
```java
static class Bad extends HttpServlet {
    String name;                                        // shared by all requests
    final CyclicBarrier bothHere = new CyclicBarrier(2);
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        name = req.getParameter("name");
        try { bothHere.await(); } catch (Exception e) { throw new IOException(e); }
        res.getWriter().print(name);
    }
}
static String ask(Bad servlet, String name) throws Exception {
    var req = new MockHttpServletRequest("GET", "/"); req.setParameter("name", name); var res = new MockHttpServletResponse();
    servlet.service(req, res); return res.getContentAsString();
}
void main() throws Exception {
    var servlet = new Bad();
    try (var pool = Executors.newFixedThreadPool(2)) {
        var a = pool.submit(() -> ask(servlet, "Asha")); var b = pool.submit(() -> ask(servlet, "Ravi"));
        System.out.println(a.get().equals(b.get()));    // prints true
    }
}
```
Two users asked at the same moment and both got the same name: one saw the other's data. The barrier only makes the bad timing certain; in production it happens once a week and nobody can repeat it. Use a local variable. Fields are fine for things that never change, such as a service set in `init`.

### Why use `init()` when there is a constructor?
```java
@WebServlet(value = "/a", initParams = @WebInitParam(name = "city", value = "Pune")) static class Conf extends HttpServlet {
    String city;
    Conf() { try { getInitParameter("city"); } catch (NullPointerException e) { System.out.println("too early"); } }
    @Override public void init() { city = getInitParameter("city"); }
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException { res.getWriter().print(city); }
}
void main() { try (var site = site(new Conf())) { System.out.println(site.get("/a")); } }
// prints too early
// prints 200 Pune
```
The container first creates the object and only then hands it the settings. Override `init()` without parameters. If you override `init(ServletConfig)` instead and forget `super.init(config)`, then `getServletContext()` fails later, which is a favourite follow-up question.

### `ServletConfig` vs `ServletContext`?
```java
@WebServlet(value = "/a", initParams = @WebInitParam(name = "role", value = "reader")) static class A extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { getServletContext().setAttribute("motto", "keep calm"); r.getWriter().print(getServletConfig().getInitParameter("role")); }
}
@WebServlet("/b") static class B extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print(getInitParameter("role") + ", " + getServletContext().getAttribute("motto")); }
}
void main() { try (var site = site(new A(), new B())) { System.out.println(site.get("/a")); System.out.println(site.get("/b")); } }
// prints 200 reader
// prints 200 null, keep calm
```
`B` cannot see the setting of `A`, but it does see what `A` put into the context. There is one config for each servlet and one context for each web application, also on the same Tomcat. In Spring Boot, `application.yml` has taken over the job of both.

### `forward` vs `sendRedirect` vs `include`?
```java
@WebServlet("/target") static class Target extends HttpServlet {
    @Override protected void service(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("[note=" + q.getAttribute("note") + "]"); }
}
@WebServlet("/go") static class Go extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws ServletException, IOException {
        q.setAttribute("note", "hi");
        switch (q.getParameter("how")) {
            case "forward" -> q.getRequestDispatcher("/target").forward(q, r);
            case "include" -> { r.getWriter().print("before "); q.getRequestDispatcher("/target").include(q, r); r.getWriter().print(" after"); }
            default -> r.sendRedirect("/target");
        }
    }
}
void main() {
    try (var site = site(new Target(), new Go())) {
        System.out.println(site.get("/go?how=forward"));    // prints 200 [note=hi]
        System.out.println(site.get("/go?how=include"));    // prints 200 before [note=hi] after
        System.out.println(site.get("/go?how=redirect"));   // prints 302 /target
        System.out.println(site.get("/target"));            // prints 200 [note=null]
    }
}
```
The redirect sent only an address back, and the browser's second request knows nothing of the note. Forward for showing a view; redirect after a change, or to another site. Write `return` after a redirect: the method goes on running, and a later write causes `IllegalStateException`. Never redirect to an address taken from a parameter without checking it.

### How do you stop a form being sent twice on refresh?
```java
@WebServlet("/orders") static class Orders extends HttpServlet {
    final AtomicInteger saved = new AtomicInteger();
    @Override protected void doPost(HttpServletRequest q, HttpServletResponse r) throws IOException { r.sendRedirect("/orders?id=" + saved.incrementAndGet()); }
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("order " + q.getParameter("id") + ", total " + saved); }
}
void main() {
    try (var site = site(new Orders())) {
        String go = site.post("/orders", "item=pen"); System.out.println(go);   // prints 302 /orders?id=1
        String page = go.substring(4);
        site.get(page); System.out.println(site.get(page));                    // prints 200 order 1, total 1
    }
}
```
After the redirect, the browser stands on a GET page. Refreshing repeats the GET, and the total stays 1. This does not help against a double click, which sends two POSTs before the first answer. For that, put a random key into the form, store it with a unique constraint, and answer the second request with the first result.

### GET vs POST?
```java
@WebServlet("/pay") static class Pay extends HttpServlet {
    @Override protected void doPost(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("paid " + q.getParameter("amount") + ", query " + q.getQueryString()); }
}
void main() {
    try (var site = site(new Pay())) {
        System.out.println(site.post("/pay", "amount=20"));   // prints 200 paid 20, query null
        System.out.println(site.get("/pay?amount=20"));       // prints 405
    }
}
```
With POST, the amount was in the body and not in the URL, so it is not in the access log or the browser history. Why must a GET change nothing? Browsers, search engines and chat previews open links on their own. A "delete" link that uses GET will one day be opened by a robot.

### How are sessions tracked?
```java
@WebServlet("/count") static class Count extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException {
        var s = q.getSession(); int n = s.getAttribute("n") instanceof Integer i ? i + 1 : 1; s.setAttribute("n", n); r.getWriter().print(n);
    }
}
void main() {
    try (var site = site(new Count())) {
        System.out.println(site.get("/count"));                                                                        // prints 200 1
        String cookie = site.header("Set-Cookie");
        System.out.println(cookie.startsWith("JSESSIONID=") + " " + cookie.contains("HttpOnly"));                      // prints true true
        System.out.println(site.get("/count"));                                                                        // prints 200 2
    }
}
```
The browser stores only a random number; the counter stays on the server. Whoever steals the number is logged in as you, so `HttpOnly` hides it from JavaScript and `Secure` keeps it off plain HTTP. Call `request.changeSessionId()` after login, or an attacker can prepare an id beforehand (session fixation). Spring Security does that for you.

### Filter vs listener?
```java
static class Timing implements Filter {
    public void doFilter(ServletRequest q, ServletResponse r, FilterChain chain) throws IOException, ServletException {
        System.out.println("before " + ((HttpServletRequest) q).getRequestURI()); chain.doFilter(q, r); System.out.println("after");
    }
}
static class Watch implements HttpSessionListener { public void sessionCreated(HttpSessionEvent e) { System.out.println("new session"); } }
@WebServlet("/a") static class A extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) { System.out.println("servlet"); q.getSession(); } }
void main() { try (var site = site(new Timing(), new Watch(), new A())) { site.get("/a"); } }
// prints before /a
// prints servlet
// prints new session
// prints after
```
The filter stands around the servlet, and can stop the request by not calling `chain.doFilter`. Forgetting that call by mistake gives an empty page with status 200. A listener cannot stop anything; it is only told. In Spring, extend `OncePerRequestFilter`, because a forward can pass through a filter twice.

### What replaced `web.xml`?
```java
// not run: set-up of a Spring Boot application
@Bean ServletRegistrationBean<ReportServlet> report() {
    return new ServletRegistrationBean<>(new ReportServlet(), "/report/*");
}
@Bean FilterRegistrationBean<AuditFilter> audit() {
    var bean = new FilterRegistrationBean<>(new AuditFilter());
    bean.addUrlPatterns("/api/*");
    bean.setOrder(1);
    return bean;
}
```
In a plain web application, `@WebServlet("/report/*")` on the class is enough. The annotations cannot define the **order** of filters, which is one reason `web.xml` still exists. In Spring Boot, a filter that is a bean applies to every URL by itself; the registration bean above limits it and sets the order.

### What is JSP?
```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<ul>
  <c:forEach items="${orders}" var="o">
    <li><c:out value="${o.name}"/></li>
  </c:forEach>
</ul>
```
The container turns this into a Java class whose `_jspService` method writes the HTML line by line. That is why the first call is slow, and why a typing error shows up only when somebody opens the page, unless you compile the pages in the build. Put JSPs under `WEB-INF`, so nobody can open them without going through your servlet. In JSTL 3, the tag address is `jakarta.tags.core`; old pages have `http://java.sun.com/jsp/jstl/core`.

### Scripting elements?
```jsp
<%! private int visits = 0; %>          <%-- a field: one for all users --%>
<% int now = ++visits; %>               <%-- a local variable: one for each request --%>
<p>Visit <%= now %></p>                 <%-- becomes out.print(now); so no semicolon --%>
```
The counter looks fine in a test with one user. With many, `++visits` from several threads loses counts. If you find such code in an old page, move the logic to a servlet or service first, and only then change the page to `${now}`.

### Implicit objects?
```jsp
<p>${param.id}</p>                         <%-- request.getParameter("id") --%>
<p>${header["User-Agent"]}</p>
<p>${cookie.theme.value}</p>
<p>${pageContext.request.contextPath}</p>  <%-- the way to the request object in EL --%>
<% application.log("opened by " + request.getRemoteUser()); %>
```
There are two sets, and people mix them up. In scriptlets you have `request`, `session`, `out` and so on. In `${…}` you have `param`, `header`, `cookie`, `requestScope`, `sessionScope` and `pageContext`. So `${request.contextPath}` prints nothing, because EL looks for an *attribute* called "request".

### Four scopes?
```jsp
<c:set var="msg" value="from request" scope="request"/>
<c:set var="msg" value="from session" scope="session"/>
${msg}                 <%-- from request: page, request, session, application, in this order --%>
${sessionScope.msg}    <%-- from session --%>
```
The plain name takes the first match, from the smallest scope to the largest. If an old page suddenly shows a wrong value, look for the same name in a smaller scope. Choose the smallest scope that works: whatever sits in the session costs memory for every user who is logged in.

### `<%@ include %>` vs `<jsp:include>`?
```jsp
<%@ include file="/WEB-INF/parts/header.jspf" %>

<jsp:include page="/WEB-INF/parts/basket.jsp">
  <jsp:param name="size" value="small"/>
</jsp:include>
```
The first is copy and paste before compiling: both files become one class and share variables, so the same variable name in both is a compile error. The second is a method call at run time: a class of its own, its own variables, and it accepts parameters. Take the directive for fixed parts and the action for parts that depend on the user.

### `<%-- --%>` vs `<!-- -->`?
```jsp
<%-- TODO: remove the old discount rule --%>
<!-- rendered for ${user.name} -->
```
The browser receives only the second, and there `${user.name}` was even evaluated. Internal remarks, host names and commented-out code in HTML comments can be read by anyone with "view source". Security tests regularly find them.

### How do you prevent XSS in JSP?
```jsp
<%-- name = <script>steal(document.cookie)</script> --%>
<p>${name}</p>                                   <%-- the script RUNS --%>
<p><c:out value="${name}"/></p>                  <%-- shown as text --%>
<input value="${fn:escapeXml(name)}">            <%-- inside an attribute --%>
```
`c:out` turns `<` into `&lt;`, so the browser shows the text and does not run it. Escaping depends on the place: inside a `<script>` block or a URL, HTML escaping is not enough. A `Content-Security-Policy` header is a second wall. Thymeleaf, Angular and React escape by default; there, the danger is in `th:utext`, `innerHTML` and `dangerouslySetInnerHTML`.

### What would you use today?
```html
<!-- Thymeleaf: valid HTML, opens in a browser even without a server -->
<li th:each="o : ${orders}" th:text="${o.name}">Sample order</li>
```
`th:text` escapes by itself, and a designer can open the file directly. Spring Boot cannot serve JSPs from an executable jar, only from a war, which is the practical reason to leave them. A sensible answer about an old system: keep the pages that work, build new ones the new way, and move page by page rather than all at once.

### What does a servlet container do?
```java
@WebServlet("/who") static class Who extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException {
        r.getWriter().print(getServletContext().getServerInfo().split("/")[0] + " " + Thread.currentThread().getName().startsWith("http-nio"));
    }
}
void main() { try (var site = site(new Who())) { System.out.println(site.get("/who")); } } // prints 200 Apache Tomcat true
```
We never created a thread, a socket or a request object; Tomcat did. Its pool has 200 threads by default (`server.tomcat.threads.max`). If all of them wait for a slow database, new requests queue up, and the application looks dead although the CPU is idle. With `spring.threads.virtual.enabled=true`, each request gets a cheap virtual thread.

### Web server vs application server?
```nginx
server {
    listen 443 ssl;
    location /static/ { root /var/www; }                 # files: Nginx itself
    location /        { proxy_pass http://127.0.0.1:8080; # Java: Tomcat
                        proxy_set_header X-Forwarded-Proto $scheme; }
}
```
A usual set-up: Nginx handles HTTPS and files, and Tomcat runs the Java code behind it. Because of the proxy, Tomcat sees plain HTTP and may build `http://` links, so set `server.forward-headers-strategy: framework`. Spring Boot brings its own Tomcat inside the jar, and so most new projects need no application server.

### `GenericServlet` vs `HttpServlet`?
```java
static class Plain extends GenericServlet { @Override public void service(ServletRequest q, ServletResponse r) throws IOException { r.getWriter().print("same for all"); } }
static class Web extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("only GET"); } }
static String call(Servlet s, String method) throws Exception { var r = new MockHttpServletResponse(); s.service(new MockHttpServletRequest(method, "/"), r); return r.getStatus() + " " + r.getContentAsString(); }
void main() throws Exception {
    System.out.println(call(new Plain(), "DELETE"));                // prints 200 same for all
    System.out.println(call(new Web(), "GET"));                     // prints 200 only GET
    System.out.println(call(new Web(), "DELETE").startsWith("405")); // prints true
}
```
The generic one does not know what GET or DELETE is, so it treats all alike. `HttpServlet` looks at the method, calls the matching `doXxx`, and answers 405 if you did not write one. It is an abstract class without abstract methods, because it cannot know which ones you need.

### Should you override `service()`?
```java
@WebServlet("/a") static class Good extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("read"); } }
@WebServlet("/b") static class Bad extends HttpServlet { @Override protected void service(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("anything goes"); } }
void main() {
    try (var site = site(new Good(), new Bad())) {
        System.out.println(site.post("/a", ""));   // prints 405
        System.out.println(site.post("/b", ""));   // prints 200 anything goes
    }
}
```
By overriding `service`, `Bad` lost the check of the method, and also the ready-made answers to HEAD and OPTIONS. If you need something before every request, a filter is the right place. Spring's own `FrameworkServlet` does override it, but calls `super.service` for the normal cases.

### How do you support GET and POST with the same code?
```java
@WebServlet("/search") static class Search extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { search(q, r); }
    @Override protected void doPost(HttpServletRequest q, HttpServletResponse r) throws IOException { search(q, r); }
    private void search(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("found " + q.getParameter("text")); }
}
void main() {
    try (var site = site(new Search())) {
        System.out.println(site.get("/search?text=pen"));    // prints 200 found pen
        System.out.println(site.post("/search", "text=pen")); // prints 200 found pen
    }
}
```
`getParameter` reads from the URL and from a form body, so the shared method need not care. It does **not** read JSON: for that, read the body yourself with `getReader()`. A search with very many filters is a fair reason to allow POST as well.

### What is `load-on-startup`?
```java
@WebServlet(value = "/a", loadOnStartup = 2) static class Second extends HttpServlet { @Override public void init() { System.out.println("second"); } }
@WebServlet(value = "/b", loadOnStartup = 1) static class First extends HttpServlet { @Override public void init() { System.out.println("first"); } }
@WebServlet("/c") static class Lazy extends HttpServlet { @Override public void init() { System.out.println("lazy"); } @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) { } }
void main() { try (var site = site(new Second(), new First(), new Lazy())) { System.out.println("started"); site.get("/c"); } }
// prints first
// prints second
// prints started
// prints lazy
```
An error in `init` is found at start-up in the first two, but only by the first visitor in the third. In Spring Boot, the `DispatcherServlet` is lazy by default; `spring.mvc.servlet.load-on-startup=1` moves that small delay from the first user to the start.

### Request parameter vs attribute?
```java
var req = new MockHttpServletRequest("GET", "/");
req.setParameter("age", "41");                        // what the browser sent
req.setAttribute("user", List.of("Asha", "admin"));   // what your code added
Object user = req.getAttribute("user");
System.out.println(req.getParameter("age") + 1);                     // prints 411
System.out.println(Integer.parseInt(req.getParameter("age")) + 1);   // prints 42
System.out.println(user instanceof List);                            // prints true
System.out.println(req.getParameter("user"));                        // prints null
```
The first result, 411, shows that a parameter is always text. There is a `setParameter` only in this test class: the real request has none, since parameters belong to the client. And for the same reason you must check every parameter, also hidden form fields, which anyone can change.

### What do `getSession()` and `getSession(false)` do?
```java
var req = new MockHttpServletRequest();
System.out.println(req.getSession(false));           // prints null
var created = req.getSession();
System.out.println(created.isNew());                 // prints true
System.out.println(req.getSession(false) == created); // prints true
```
If you check for a login with `getSession()`, every robot that visits gets a session, which sits in memory for 30 minutes. That can fill a server. JSPs create a session as well, unless you write `<%@ page session="false" %>`. For REST APIs, tell Spring Security to use `SessionCreationPolicy.STATELESS`.

### How does a session end?
```java
@WebServlet("/login") static class Login extends HttpServlet { @Override protected void doPost(HttpServletRequest q, HttpServletResponse r) { q.getSession().setAttribute("user", "Asha"); q.getSession().setMaxInactiveInterval(15 * 60); } }
@WebServlet("/logout") static class Logout extends HttpServlet { @Override protected void doPost(HttpServletRequest q, HttpServletResponse r) { var s = q.getSession(false); if (s != null) s.invalidate(); } }
@WebServlet("/me") static class Me extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { var s = q.getSession(false); r.getWriter().print(s == null ? "guest" : s.getAttribute("user")); } }
void main() {
    try (var site = site(new Login(), new Logout(), new Me())) {
        site.post("/login", ""); System.out.println(site.get("/me"));    // prints 200 Asha
        site.post("/logout", ""); System.out.println(site.get("/me"));   // prints 200 guest
    }
}
```
The browser still sends the old cookie after logout, but the server no longer knows that number. Removing only the attribute is not enough, because everything else in the session would stay. The timeout counts from the **last request**, so an open page that asks for news every minute keeps a session alive for ever.

### Session cookie vs persistent cookie?
```java
var res = new MockHttpServletResponse();
var theme = new Cookie("theme", "dark"); theme.setMaxAge(30 * 24 * 3600); theme.setPath("/"); theme.setHttpOnly(true); theme.setSecure(true); theme.setAttribute("SameSite", "Lax");
res.addCookie(theme);
var gone = new Cookie("old", ""); gone.setMaxAge(0); gone.setPath("/");
res.addCookie(gone);
System.out.println(res.getHeaders("Set-Cookie").getFirst().contains("Max-Age=2592000")); // prints true
System.out.println(new Cookie("x", "1").getMaxAge());                                    // prints -1
System.out.println(res.getCookie("old").getMaxAge());                                    // prints 0
```
The default -1 means "until the browser closes", though many browsers restore the old session at the next start. To delete a cookie, the path and domain must be the same as when it was set, or nothing happens. A cookie holds about 4 KB and travels with every request, so keep it small.

### What is a request wrapper for?
```java
static class Trimmed extends HttpServletRequestWrapper {
    Trimmed(HttpServletRequest q) { super(q); }
    @Override public String getParameter(String name) { String v = super.getParameter(name); return v == null ? null : v.strip(); }
}
static class TrimFilter implements Filter { public void doFilter(ServletRequest q, ServletResponse r, FilterChain c) throws IOException, ServletException { c.doFilter(new Trimmed((HttpServletRequest) q), r); } }
@WebServlet("/a") static class A extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("[" + q.getParameter("name") + "]"); } }
void main() { try (var site = site(new TrimFilter(), new A())) { System.out.println(site.get("/a?name=%20Asha%20")); } } // prints 200 [Asha]
```
The servlet did not change and does not notice. This is the decorator pattern. A second use: the body of a request can be read only once, so a logging filter that reads it leaves nothing for the controller. Spring's `ContentCachingRequestWrapper` keeps a copy. A complete wrapper would also override `getParameterValues` and `getParameterMap`.

### How do you stop the browser from caching a page?
```java
@WebServlet("/account") static class Account extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.setHeader("Cache-Control", "no-store"); r.getWriter().print("balance"); }
}
void main() { try (var site = site(new Account())) { site.get("/account"); System.out.println(site.header("Cache-Control")); } } // prints no-store
```
The usual reason: a user logs out, presses Back, and the account page appears again. `no-store` means "do not keep a copy". `no-cache` sounds stronger but is weaker: "you may keep it, but ask me before you use it". Set the header before you write the body. Spring Security sends these headers by default.

### What are async servlets?
```java
@WebServlet(value = "/slow", asyncSupported = true) static class Slow extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) {
        AsyncContext async = q.startAsync(); async.setTimeout(5_000);
        CompletableFuture.supplyAsync(() -> "report", CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS))
                .thenAccept(text -> { try { async.getResponse().getWriter().print(text); } catch (IOException e) { throw new UncheckedIOException(e); } finally { async.complete(); } });
    }                                                     // the Tomcat thread is free from here on
}
void main() { try (var site = site(new Slow())) { System.out.println(site.get("/slow")); } } // prints 200 report
```
`doGet` returned at once, and the answer came 100 ms later from another thread. The user does not get it faster; the server can simply serve more users at the same time. Forgetting `complete()` leaves the request open until the timeout. With virtual threads, simple blocking code reaches the same goal, so new code seldom needs this, apart from streaming.

### How do you handle errors for the whole app?
```java
@WebServlet("/fail") static class Fail extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) { throw new IllegalStateException("password=secret"); } }
@WebServlet("/error") static class ErrorView extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("Sorry. Problem with " + q.getAttribute(RequestDispatcher.ERROR_REQUEST_URI)); } }
void main() {
    var page = new org.apache.tomcat.util.descriptor.web.ErrorPage(); page.setErrorCode(500); page.setLocation("/error");
    try (var site = site(new Fail(), new ErrorView(), page)) { System.out.println(site.get("/fail")); } // prints 500 Sorry. Problem with /fail
}
// The same in web.xml:
//   <error-page><error-code>500</error-code><location>/error</location></error-page>
```
The user sees a friendly text, the status stays 500, so monitoring still notices, and the message of the exception stays in the log. Without an error page, Tomcat would show the stack trace to everybody. In Spring Boot, exceptions from controllers go to `@RestControllerAdvice`; errors thrown in a **filter** never get that far and end at `/error`.

### Servlet vs CGI?
```java
@WebServlet("/n") static class Counter extends HttpServlet {
    final AtomicInteger n = new AtomicInteger();
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print(n.incrementAndGet() + " " + ProcessHandle.current().pid()); }
}
void main() {
    try (var site = site(new Counter())) {
        String[] a = site.get("/n").split(" "), b = site.get("/n").split(" ");
        System.out.println(a[1] + " " + b[1] + " " + a[2].equals(b[2])); // prints 1 2 true
    }
}
```
Both requests ran in the same process, and the counter was still there. A CGI program would start, connect to the database, answer and end, each time, and always count 1. The price of staying alive is that a memory leak or a shared field now matters. AWS Lambda has brought some of the old model back, with "cold starts" as the known cost.

### What directives are there?
```jsp
<%@ page contentType="text/html;charset=UTF-8" import="java.util.List" session="false" errorPage="/error.jsp" %>
<%@ include file="header.jspf" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
```
Directives speak to the translator, not to the user: they print nothing. If `charset` is missing, names such as "Müller" come out broken, a classic fault in old applications. `import` may appear several times on one page; most other attributes may not.

### What are the standard actions?
```jsp
<jsp:include page="menu.jsp"/>
<jsp:forward page="login.jsp">
  <jsp:param name="from" value="basket"/>
</jsp:forward>
```
An action runs at request time, a directive at translation time. After `<jsp:forward>`, the rest of the page is skipped, and what was already in the buffer is thrown away. If the buffer had already been sent, the forward fails. Such decisions belong in a servlet or filter, before any page starts.

### What does `<jsp:useBean>` do?
```jsp
<jsp:useBean id="user" class="com.example.User" scope="request"/>
<jsp:setProperty name="user" property="name"  param="name"/>
<jsp:setProperty name="user" property="email" param="email"/>
<p>Hello <jsp:getProperty name="user" property="name"/></p>
```
In Java this is: take the attribute "user", or create it with the empty constructor, then call `setName(request.getParameter("name"))`. The trap with `property="*"` is called **mass assignment**, and Spring has it too: if you bind a form directly to an entity, a user can send `admin=true`. Bind to a small record that has only the allowed fields.

### What can the expression language do?
```java
var el = new jakarta.el.ELProcessor();
el.defineBean("person", Map.of("name", "Asha", "dog", Map.of("name", "Bruno")));
el.defineBean("list", List.of(10, 20, 30));
Object dog = el.eval("person.dog.name"), second = el.eval("list[1] + 5"), none = el.eval("person.cat.name"), empty = el.eval("empty person.cat"), big = el.eval("list.stream().filter(x -> x > 15).toList()");
System.out.println(dog + " " + second + " " + none + " " + empty + " " + big); // prints Bruno 25 null true [20, 30]
```
This is the same language, run without a page. `person.cat` does not exist, and nothing failed: good for pages, but it also hides typing errors, since a wrong name simply prints nothing. `person.name` calls `getName()` on a bean. `empty` is true for null, `""` and an empty list. Spring's `#{…}` is a different, larger language, SpEL.

### Which JSTL tags are used most?
```jsp
<c:choose>
  <c:when test="${empty orders}"><p>No orders yet.</p></c:when>
  <c:otherwise>
    <c:forEach items="${orders}" var="o" varStatus="st">
      <tr class="${st.index % 2 == 0 ? 'even' : 'odd'}">
        <td>${st.count}</td>
        <td><c:out value="${o.name}"/></td>
        <td><fmt:formatNumber value="${o.total}" minFractionDigits="2"/></td>
      </tr>
    </c:forEach>
  </c:otherwise>
</c:choose>
<a href="<c:url value='/orders'/>">All orders</a>
```
There is no `<c:else>`; use `choose`, `when` and `otherwise`. `index` starts at 0 and `count` at 1. `<c:url>` adds the context path, so links still work if the application moves from `/` to `/shop`. JSTL also has `<sql:query>`; never use it, because SQL does not belong in a page.

### Variable in `<% %>` vs `<%! %>`?
```jsp
<%! int shared = 0; %>
<% int local = 0; %>
<% shared++; local++; %>
shared=<%= shared %> local=<%= local %>
```
Reload the page three times: `shared` shows 1, 2, 3, and `local` always 1. In the generated class, `shared` is a field and `local` is a variable inside `_jspService`. If `shared` held a user's name, the next user could see it: the same fault as in "Is a servlet thread-safe?".

### How do you turn scriptlets off?
```xml
<jsp-config>
  <jsp-property-group>
    <url-pattern>*.jsp</url-pattern>
    <scripting-invalid>true</scripting-invalid>
    <page-encoding>UTF-8</page-encoding>
  </jsp-property-group>
</jsp-config>
```
Every page with `<% … %>` now fails to translate. In an old application, do it folder by folder: use a pattern such as `/orders/*` for the parts that are already clean, and no new Java code can slip in there.

### `JspWriter` vs `PrintWriter`?
```jsp
<% out.print("A"); %>
<% response.getWriter().print("B"); %>
<% out.print("C"); %>
```
The browser may get `BAC`. "A" waits in the buffer of `out` (8 KB by default), while "B" goes directly to the response. The buffer has a purpose: until it is sent, a page can still change its headers or forward to an error page. After that you get "response has already been committed".

### How does a JSP show an error page?
```jsp
<%-- error.jsp --%>
<%@ page isErrorPage="true" %>
<h1>Something went wrong</h1>
<p>Number for support: <c:out value="${requestScope.errorId}"/></p>
<% application.log("page failed", exception); %>
```
Log the exception and show the user only a number they can tell the support team. Printing `exception.getMessage()` may reveal table names or paths. An `<error-page>` in `web.xml` covers all pages at once, so nobody can forget it on a new one.

### How do you make a custom tag?
```jsp
<%-- /WEB-INF/tags/price.tag --%>
<%@ attribute name="cents" required="true" type="java.lang.Integer" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<span class="price"><fmt:formatNumber value="${cents / 100}" minFractionDigits="2"/> EUR</span>

<%-- in a page --%>
<%@ taglib prefix="my" tagdir="/WEB-INF/tags" %>
<my:price cents="1999"/>
```
A tag file needs no Java and no TLD, so it is the first choice. Write a class (`SimpleTagSupport` with `doTag()`) only when there is real logic. The idea is the same as a component in Angular or React: a name, some inputs, and a piece of HTML.

### What is MVC in this setting?
```java
@WebServlet("/orders") static class OrderController extends HttpServlet {
    private final Supplier<List<String>> orders = () -> List.of("pen", "book");                         // model
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws ServletException, IOException {
        q.setAttribute("orders", orders.get());                                                          // controller
        q.getRequestDispatcher("/WEB-INF/orders").forward(q, r);
    }
}
@WebServlet("/WEB-INF/orders") static class View extends HttpServlet {                                   // stands in for orders.jsp
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print("<li>" + String.join("<li>", (List<String>) q.getAttribute("orders"))); }
}
void main() {
    try (var site = site(new OrderController(), new View())) {
        System.out.println(site.get("/orders"));           // prints 200 <li>pen<li>book
        System.out.println(site.get("/WEB-INF/orders"));   // prints 404
    }
}
```
The browser cannot open the view directly, because Tomcat blocks `/WEB-INF`; only a forward gets there. So the data is always prepared first. Spring MVC does the same with less code: the controller returns the name of the view, and the `Model` takes the place of the request attributes.

### What is a deployment descriptor?
```xml
<web-app xmlns="https://jakarta.ee/xml/ns/jakartaee" version="6.1">
  <servlet>
    <servlet-name>report</servlet-name>
    <servlet-class>com.example.ReportServlet</servlet-class>
    <load-on-startup>1</load-on-startup>
  </servlet>
  <servlet-mapping>
    <servlet-name>report</servlet-name>
    <url-pattern>/report/*</url-pattern>
  </servlet-mapping>
  <session-config><session-timeout>30</session-timeout></session-config>
</web-app>
```
It lives in `WEB-INF/web.xml`. If the file and an annotation disagree, the file wins, so you can change a setting without compiling. Old files start with `java.sun.com` or `xmlns.jcp.org`; from Jakarta EE 9 on, it is `jakarta.ee`. The timeout here is in minutes.

### What is a `ServletContextListener` for?
```java
static class Start implements ServletContextListener {
    public void contextInitialized(ServletContextEvent e) { e.getServletContext().setAttribute("version", "2.1"); System.out.println("open"); }
    public void contextDestroyed(ServletContextEvent e) { System.out.println("close"); }
}
@WebServlet("/v") static class V extends HttpServlet { @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print(getServletContext().getAttribute("version")); } }
void main() { try (var site = site(new Start(), new V())) { System.out.println(site.get("/v")); } }
// prints open
// prints 200 2.1
// prints close
```
It runs before any servlet and closes after all of them. Spring's `ContextLoaderListener` starts the whole Spring container this way in a classic war file. In Spring Boot, use `@PostConstruct`, `@PreDestroy` or `ApplicationReadyEvent`. Threads that you start here must be stopped in `contextDestroyed`, or each redeploy leaks memory.

### How do you share data between servlets?
```java
@WebServlet("/put") static class Put extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) { q.setAttribute("x", "request"); q.getSession().setAttribute("x", "session"); getServletContext().setAttribute("x", "application"); }
}
@WebServlet("/show") static class Show extends HttpServlet {
    @Override protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().print(q.getAttribute("x") + " " + q.getSession().getAttribute("x") + " " + getServletContext().getAttribute("x")); }
}
void main() { try (var site = site(new Put(), new Show())) { site.get("/put"); System.out.println(site.get("/show")); } } // prints 200 null session application
```
The second request still finds the values from the session and the application, but not the request attribute. Another user would see only "application". With two servers behind a load balancer, even that one is not shared: the context exists once **per server**, so use Redis or the database for data all servers must agree on.
