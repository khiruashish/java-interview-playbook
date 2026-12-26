package playbook;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceConfiguration;
import org.hibernate.SessionFactory;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Set-up that every example would otherwise repeat. */
public class Helper {
    private static int databases;

    /** A fresh in-memory H2 database. */
    public static String url() { return "jdbc:h2:mem:db" + ++databases + ";DB_CLOSE_DELAY=-1"; }

    /** A JDBC connection to a fresh database, after running the given statements. */
    public static Connection connect(String... setup) throws SQLException {
        Connection con = DriverManager.getConnection(url());
        try (var st = con.createStatement()) { for (String sql : setup) st.execute(sql); }
        return con;
    }

    /**
     * Jakarta Persistence on a fresh database, with a table for each entity. Strict JPQL: non-standard queries fail.
     * Hibernate is the provider, but only the counting and recording of SQL below depends on it.
     */
    public static EntityManagerFactory db(Class<?>... entities) {
        var config = new PersistenceConfiguration("playbook")
                .property(PersistenceConfiguration.JDBC_URL, url())
                .property(PersistenceConfiguration.SCHEMAGEN_DATABASE_ACTION, "create")
                .property("hibernate.jpa.compliance.query", true)
                .property("hibernate.generate_statistics", true)
                .property("hibernate.session_factory.statement_inspector", (StatementInspector) sql -> { SQL.add(sql); return sql; });
        for (Class<?> e : entities) config.managedClass(e);
        var emf = config.createEntityManagerFactory();
        SQL.clear();
        return emf;
    }

    /** Number of SQL statements since the last call. */
    public static long statements(EntityManagerFactory emf) {
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        long n = stats.getPrepareStatementCount();
        stats.clear();
        return n;
    }

    private static final java.util.List<String> SQL = new java.util.ArrayList<>();

    /** The SQL Hibernate sent since the last call. */
    public static java.util.List<String> sql() {
        var copy = java.util.List.copyOf(SQL);
        SQL.clear();
        return copy;
    }

    /** A Spring Data JPA repository without a Spring context. */
    public static <R> R repo(jakarta.persistence.EntityManager em, Class<R> type) {
        return new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(em).getRepository(type);
    }

    /** Spring MVC with just these controllers and advices, without a server. */
    public static MockMvc mvc(Object... controllersAndAdvices) {
        var isAdvice = (java.util.function.Predicate<Object>) o -> org.springframework.core.annotation.AnnotatedElementUtils
                .hasAnnotation(o.getClass(), org.springframework.web.bind.annotation.ControllerAdvice.class);
        var all = java.util.List.of(controllersAndAdvices);
        return MockMvcBuilders.standaloneSetup(all.stream().filter(isAdvice.negate()).toArray())
                .setControllerAdvice(all.stream().filter(isAdvice).toArray()).build();
    }

    /** Sends the request and returns the status and the body, such as "200 hello". */
    public static String call(MockMvc mvc, RequestBuilder request) throws Exception {
        var r = mvc.perform(request).andReturn().getResponse();
        return (r.getStatus() + " " + r.getContentAsString()).trim();
    }

    /** A real Tomcat with one web application. Give it servlets with @WebServlet, filters (for every URL), listeners and error pages. */
    public static Site site(Object... parts) { return new Site(parts); }

    /** Answers are "status body", or "status address" for a redirect. Cookies are kept between calls, as in a browser. */
    public static final class Site implements AutoCloseable {
        private final org.apache.catalina.startup.Tomcat tomcat = new org.apache.catalina.startup.Tomcat();
        private final java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder().cookieHandler(new java.net.CookieManager()).build();
        private java.net.http.HttpHeaders headers;

        private Site(Object... parts) {
            try {
                tomcat.setBaseDir(java.nio.file.Files.createTempDirectory("site").toString());
                tomcat.setPort(0);
                tomcat.getConnector();
                var ctx = (org.apache.catalina.core.StandardContext) tomcat.addContext("", null);
                int n = 0;
                for (Object part : parts) {
                    String name = "part" + n++;
                    if (part instanceof jakarta.servlet.Servlet servlet) {
                        var info = servlet.getClass().getAnnotation(jakarta.servlet.annotation.WebServlet.class);
                        var wrapper = org.apache.catalina.startup.Tomcat.addServlet(ctx, name, servlet);
                        wrapper.setAsyncSupported(true);
                        wrapper.setLoadOnStartup(info.loadOnStartup());
                        for (var param : info.initParams()) wrapper.addInitParameter(param.name(), param.value());
                        for (String url : info.value()) ctx.addServletMappingDecoded(url, name);
                        for (String url : info.urlPatterns()) ctx.addServletMappingDecoded(url, name);
                    } else if (part instanceof jakarta.servlet.Filter filter) {
                        var def = new org.apache.tomcat.util.descriptor.web.FilterDef();
                        def.setFilterName(name); def.setFilter(filter); def.setAsyncSupported("true"); ctx.addFilterDef(def);
                        var map = new org.apache.tomcat.util.descriptor.web.FilterMap();
                        map.setFilterName(name); map.addURLPattern("/*"); ctx.addFilterMap(map);
                    } else if (part instanceof org.apache.tomcat.util.descriptor.web.ErrorPage page) {
                        ctx.addErrorPage(page);
                    } else if (part instanceof jakarta.servlet.ServletContextListener || part instanceof jakarta.servlet.http.HttpSessionListener) {
                        ctx.addApplicationLifecycleListener(part);
                    } else {
                        ctx.addApplicationEventListener(part);
                    }
                }
                tomcat.start();
            } catch (Exception e) { throw new IllegalStateException(e); }
        }

        public String get(String path) { return send(path, "GET", ""); }
        public String post(String path, String form) { return send(path, "POST", form); }
        /** A header of the last answer, or null. */
        public String header(String name) { return headers.firstValue(name).orElse(null); }

        private String send(String path, String method, String form) {
            try {
                var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + tomcat.getConnector().getLocalPort() + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .method(method, java.net.http.HttpRequest.BodyPublishers.ofString(form)).build();
                var answer = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                headers = answer.headers();
                String body = answer.body().startsWith("<!doctype") ? "" : answer.body().strip();
                return (answer.statusCode() + " " + headers.firstValue("Location").orElse(body)).strip();
            } catch (Exception e) { throw new IllegalStateException(e); }
        }

        @Override public void close() {
            try { tomcat.stop(); tomcat.destroy(); client.shutdownNow(); } catch (Exception e) { throw new IllegalStateException(e); }
        }
    }
}
