package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import service.CustomerFacadeREST;
import service.PromptFacadeREST;
import service.ToolFacadeREST;
import testsupport.TestSupport;

/**
 * Integration boundary: REST facades + real EclipseLink mappings and JPQL + real
 * Derby (embedded, in memory). No HTTP and no container.
 *
 * Each test seeds its own rows with plain JDBC, every simulated request runs in
 * its own EntityManager and transaction (as the container does per request), the
 * results are checked with plain SQL, and every row is deleted after the test.
 */
public abstract class IntegrationTestBase {

    private static final String URL = "jdbc:derby:memory:homework1it";
    /** Controlled timestamp for seeded rows. */
    protected static final Timestamp SEEDED_AT = Timestamp.valueOf("2026-01-15 10:30:00");

    private static EntityManagerFactory emf;
    protected Connection db;

    @BeforeAll
    static void startPersistenceUnit() {
        if (emf == null) {
            // Creates the schema (drop-and-create) in the in-memory database.
            emf = Persistence.createEntityManagerFactory("Homework1IT");
            emf.createEntityManager().close();
        }
    }

    @BeforeEach
    void openJdbcAndCheckEmpty() throws SQLException {
        db = DriverManager.getConnection(URL, "root", "root");
        for (String table : TABLES) {
            assertEquals(0L, count("SELECT COUNT(*) FROM " + table), table + " must start empty");
        }
    }

    private static final String[] TABLES = {
        "PROMPT_TOOL", "PROMPT_TAG", "PROMPT", "TAG", "TOOL", "CUSTOMER", "CREDENTIALS"
    };

    @AfterEach
    void deleteEverything() throws SQLException {
        try {
            for (String table : TABLES) {
                try (PreparedStatement st = db.prepareStatement("DELETE FROM " + table)) {
                    st.executeUpdate();
                }
            }
        } finally {
            db.close();
        }
    }

    // ---------------------------------------------------------------- requests

    /** Runs one simulated request: new persistence context, one transaction, commit. */
    protected <R> R request(Function<EntityManager, R> body) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction tx = em.getTransaction();
        tx.begin();
        try {
            R result = body.apply(em);
            tx.commit();
            return result;
        } finally {
            if (tx.isActive()) {
                tx.rollback();
            }
            em.close();
        }
    }

    /** A new persistence context for tests that manage the transaction themselves. */
    protected static EntityManager newEntityManager() {
        return emf.createEntityManager();
    }

    protected static PromptFacadeREST prompts(EntityManager em) {
        PromptFacadeREST facade = new PromptFacadeREST();
        TestSupport.inject(facade, "em", em);
        return facade;
    }

    protected static ToolFacadeREST tools(EntityManager em) {
        ToolFacadeREST facade = new ToolFacadeREST();
        TestSupport.inject(facade, "em", em);
        return facade;
    }

    protected static CustomerFacadeREST customers(EntityManager em) {
        CustomerFacadeREST facade = new CustomerFacadeREST();
        TestSupport.inject(facade, "em", em);
        return facade;
    }

    // ------------------------------------------------------------- JDBC seeding

    private long nextId(String sequence) throws SQLException {
        try (PreparedStatement st = db.prepareStatement("VALUES NEXT VALUE FOR " + sequence);
                ResultSet rs = st.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    protected void exec(String sql, Object... params) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                st.setObject(i + 1, params[i]);
            }
            st.executeUpdate();
        }
    }

    /** Inserts credentials + customer; returns the customer id. */
    protected long seedCustomer(String username, String password, String name) throws SQLException {
        long credentialsId = nextId("CREDENTIALS_GEN");
        exec("INSERT INTO CREDENTIALS (ID, USERNAME, PASSWORD) VALUES (?, ?, ?)", credentialsId, username, password);
        long id = nextId("CUSTOMER_GEN");
        exec("INSERT INTO CUSTOMER (ID, NAME, EMAIL, CREDENTIALS_ID) VALUES (?, ?, ?, ?)",
                id, name, username + "@example.com", credentialsId);
        return id;
    }

    protected long seedTool(String name, String language, boolean isPrivate, long authorId) throws SQLException {
        long id = nextId("TOOL_GEN");
        exec("INSERT INTO TOOL (ID, NAME, DESCRIPTION, LANG, CODE, VERSION, ISPRIVATE, CREATIONDATE, AUTHOR_ID)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, "about " + name, language, "def " + name + "(): pass", "1.0",
                isPrivate ? 1 : 0, SEEDED_AT, authorId);
        return id;
    }

    protected long seedPrompt(String title, boolean isPrivate, long authorId, String... tags) throws SQLException {
        long id = nextId("PROMPT_GEN");
        exec("INSERT INTO PROMPT (ID, TITLE, DESCRIPTION, TEMPLATE, ISPRIVATE, CREATIONDATE, AUTHOR_ID)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, title, "about " + title, "Template of " + title + " {{x}}", isPrivate ? 1 : 0, SEEDED_AT, authorId);
        for (String tag : tags) {
            exec("INSERT INTO PROMPT_TAG (PROMPT_ID, TAG_ID) VALUES (?, ?)", id, seedTag(tag));
        }
        return id;
    }

    /** Returns the id of the catalog tag with this code, inserting it when it is not there yet. */
    protected long seedTag(String code) throws SQLException {
        List<Object> existing = row("SELECT ID FROM TAG WHERE CODE = ?", code);
        if (!existing.isEmpty()) {
            return ((Number) existing.get(0)).longValue();
        }
        long id = nextId("TAG_GEN");
        exec("INSERT INTO TAG (ID, CODE) VALUES (?, ?)", id, code);
        return id;
    }

    protected void seedLink(long promptId, long toolId) throws SQLException {
        exec("INSERT INTO PROMPT_TOOL (PROMPTS_ID, TOOLS_ID) VALUES (?, ?)", promptId, toolId);
    }

    // ------------------------------------------------------------- JDBC oracle

    protected long count(String sql, Object... params) throws SQLException {
        List<Object> row = row(sql, params);
        return ((Number) row.get(0)).longValue();
    }

    /** First row of the query, or an empty list when there is none. */
    protected List<Object> row(String sql, Object... params) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                st.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = st.executeQuery()) {
                List<Object> row = new ArrayList<>();
                if (rs.next()) {
                    for (int c = 1; c <= rs.getMetaData().getColumnCount(); c++) {
                        Object value = rs.getObject(c);
                        // CLOBs are only readable while the result set is open.
                        row.add(value instanceof Clob ? ((Clob) value).getSubString(1, (int) ((Clob) value).length()) : value);
                    }
                }
                return row;
            }
        }
    }

    /** First column of every row, in database order. */
    protected List<Object> column(String sql, Object... params) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                st.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = st.executeQuery()) {
                List<Object> values = new ArrayList<>();
                while (rs.next()) {
                    values.add(rs.getObject(1));
                }
                return values;
            }
        }
    }
}
