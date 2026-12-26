# Servlets and JSP

Low priority. New projects rarely use JSP, but Spring MVC runs on servlets, and older bank systems still have both. Learn the first section; skim the second.

The servlet examples run on the Spring test classes and Tomcat 11 libraries. The JSP pages were not run. Common imports are left out.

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

## More servlet questions

### What does a servlet container do?

It opens the ports, turns HTTP into request and response objects, creates servlets, gives each request a thread, manages sessions and compiles JSPs. Tomcat, Jetty and Undertow are containers.

### Web server vs application server?

A web server, such as Nginx, serves files and forwards requests. A servlet container adds servlets and JSP. A full application server, such as WildFly, adds EJB, JMS and more.

### `GenericServlet` vs `HttpServlet`?

`GenericServlet` works for any protocol. `HttpServlet` extends it with `doGet`, `doPost` and the rest. You always extend `HttpServlet`.

### Should you override `service()`?

No. It already calls the right `doXxx` method and answers 405 for the others. Override `doGet` or `doPost`.

### How do you support GET and POST with the same code?

Call one shared method from both. Do it only for reading; a change should accept only POST.

### What is `load-on-startup`?

It creates the servlet when the application starts, not at the first request. Lower numbers go first.

### Request parameter vs attribute?

A parameter comes from the client and is always text. An attribute is an object your server code adds with `setAttribute`, to pass to the next servlet or JSP.

### What do `getSession()` and `getSession(false)` do?

The first creates a session if there is none. The second returns null, which is right when you only want to check.

### How does a session end?

`session.invalidate()` at logout, or a timeout (30 minutes in Tomcat by default). `setMaxInactiveInterval` changes it in **seconds**; `web.xml` uses minutes.

### Session cookie vs persistent cookie?

A session cookie goes when the browser closes. A persistent one has `Max-Age`. Set `Max-Age=0` to delete a cookie.

### What is a request wrapper for?

A filter can wrap the request or response to change what the servlet sees, such as cleaning input or reading the body twice.

### How do you stop the browser from caching a page?

`Cache-Control: no-store`. Older pages also send `Pragma: no-cache` and `Expires: 0`.

### What are async servlets?

`request.startAsync()` frees the thread while slow work runs. Spring uses it for `DeferredResult` and streaming.

### How do you handle errors for the whole app?

`<error-page>` in `web.xml`, for a status code or an exception. In Spring, `@RestControllerAdvice`.

### Servlet vs CGI?

CGI started a new process for each request. A servlet stays loaded and uses a thread, which is much faster.

## More JSP questions

### What directives are there?

`page` (settings such as `import`, `session`, `errorPage`), `include` (copies a file in) and `taglib` (loads a tag library).

### What are the standard actions?

`<jsp:include>`, `<jsp:forward>`, `<jsp:param>`, `<jsp:useBean>`, `<jsp:setProperty>` and `<jsp:getProperty>`. `<jsp:plugin>` was for applets and is obsolete.

### What does `<jsp:useBean>` do?

It finds an object by id in a scope (page by default) or creates it. `<jsp:setProperty property="*">` copies all matching request parameters into it.

!!! warning "Trap"

    `property="*"` lets a user set any field, such as `admin=true`. Name the properties one by one.

### What can the expression language do?

`${person.dog.name}` goes through nested objects, `${list[0]}` and `${map['a b']}` use brackets, and `${param.id}` reads a parameter. A null prints as empty text rather than failing.

### Which JSTL tags are used most?

`<c:forEach>`, `<c:if>`, `<c:choose>`, `<c:out>`, `<c:url>` and `<fmt:formatDate>`.

### Variable in `<% %>` vs `<%! %>`?

In a scriptlet it is local to the request. In a declaration it is a field shared by all users, so it is not thread-safe.

### How do you turn scriptlets off?

`<scripting-invalid>true</scripting-invalid>` in a `<jsp-property-group>` in `web.xml`.

### `JspWriter` vs `PrintWriter`?

`out` in a JSP is a `JspWriter`, which has a buffer. The response's `PrintWriter` writes past it, so mixing both can put text in the wrong order.

### How does a JSP show an error page?

`<%@ page errorPage="error.jsp" %>` on the page and `isErrorPage="true"` on the error page, which then has the `exception` object.

### How do you make a custom tag?

Write a tag file (`.tag`), or extend `SimpleTagSupport` and describe it in a TLD file.

### What is MVC in this setting?

The servlet is the controller, a bean or service is the model, and the JSP is the view. Java code in a JSP breaks this split.

## Listeners and set-up

### What is a deployment descriptor?

The file `web.xml`: servlets, URL patterns, filters, listeners and parameters. Annotations replaced most of it.

### What is a `ServletContextListener` for?

Code that runs when the application starts (`contextInitialized`) and stops (`contextDestroyed`), such as opening and closing a shared resource.

### How do you share data between servlets?

One request: request attributes. One user: the session. The whole application: `ServletContext` attributes, which all threads share, so store only thread-safe objects.
