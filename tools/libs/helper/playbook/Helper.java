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
}
