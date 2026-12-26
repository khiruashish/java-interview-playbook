# Servlets and JSP

Low priority. New projects rarely use JSP, but Spring MVC runs on servlets, and older bank systems still have both. Learn the first section; skim the second. No code here was run.

## Servlets (still useful)

### What is a servlet, and how does Spring use it?

A Java class that handles HTTP requests inside a container such as Tomcat. Spring MVC has one main servlet, the `DispatcherServlet`, which finds the controller for each request.

### Life cycle?

Load the class, create **one** instance, `init()` once, `service()` for each request on its own thread, `destroy()` at shutdown. `service()` calls `doGet`, `doPost` and so on.

### Is a servlet thread-safe?

No. One instance serves many threads, so do not keep request data in fields. The same rule applies to Spring controllers.

!!! warning "Trap"

    Older notes recommend `SingleThreadModel`. It was deprecated in Servlet 2.4 and removed in 6.0.

### Why use `init()` when there is a constructor?

`ServletConfig` is not available yet in the constructor.

### `ServletConfig` vs `ServletContext`?

Config: settings for one servlet. Context: shared by the whole application.

### `forward` vs `sendRedirect` vs `include`?

| | Where | URL in browser | Request data |
|---|---|---|---|
| `forward` | On the server | Unchanged | Kept |
| `sendRedirect` | The browser makes a second request | Changes | Lost |
| `include` | On the server | Unchanged | Kept; output is added to yours |

!!! warning "Trap"

    Some notes say a redirect "kills the session variables". It loses *request* attributes; the session stays.

### How do you stop a form being sent twice on refresh?

Post/Redirect/Get: after the POST, redirect to a page loaded with GET. For payments, also use an idempotency key.

### GET vs POST?

GET reads, can be cached and bookmarked, and should change nothing. POST sends data in the body.

!!! info "Corrections"

    The "1024 character" limit in older notes is not in the HTTP standard; browsers and servers set their own, often about 8 KB. POST is not secure by itself: HTTPS protects both. But never put secrets in a URL, because URLs are logged.

### How are sessions tracked?

With a `JSESSIONID` cookie. URL rewriting is the fallback, and it leaks the session id. Mark the cookie `HttpOnly`, `Secure` and `SameSite`, and change the id after login. With several servers, keep sessions in Redis or use tokens.

### Filter vs listener?

A filter wraps each request (logging, security, compression). A listener reacts to events, such as application start. Spring Security is a chain of filters.

### What replaced `web.xml`?

Annotations such as `@WebServlet`, and Spring Boot's auto-configuration. The package is now `jakarta.servlet`.

## JSP (for old systems)

### What is JSP?

An HTML page with Java parts, turned into a servlet on first use. Life cycle: translate, compile, load, `jspInit()`, `_jspService()` per request, `jspDestroy()`. You cannot override `_jspService()`.

### Scripting elements?

`<% code %>` goes into the service method, `<%= value %>` prints, `<%! declaration %>` becomes a field or method, so it is shared by all threads. Prefer `${...}` and JSTL tags to Java code.

### Implicit objects?

`request`, `response`, `session`, `application`, `out`, `config`, `pageContext`, `page`, and `exception` (error pages only).

### Four scopes?

page, request, session, application.

### `<%@ include %>` vs `<jsp:include>`?

The directive copies the file in when the page is translated. The action calls the page on every request, so its content is always current.

### `<%-- --%>` vs `<!-- -->`?

The first never reaches the browser. The second is visible in the page source.

### How do you prevent XSS in JSP?

`${name}` does **not** escape HTML. Use `<c:out value="${name}"/>` or `fn:escapeXml`.

### What would you use today?

A REST API with React or Angular, or Thymeleaf for pages built on the server. Spring Boot has only limited JSP support.
