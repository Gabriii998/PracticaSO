package testsupport;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * In-memory stand-in for the injected EntityManager. It only stores what each
 * test puts in it and records every query, so the tests can assert the JPQL,
 * its named parameters, and what was persisted, merged or removed.
 */
public final class FakeEntityManager {

    /** One query created by the code under test. */
    public static final class RecordedQuery {
        public final String jpql;
        public final Class<?> resultClass;
        public final Map<String, Object> params = new LinkedHashMap<>();
        public Integer maxResults;
        public Integer firstResult;
        public final List<Object> results;

        RecordedQuery(String jpql, Class<?> resultClass, List<Object> results) {
            this.jpql = jpql;
            this.resultClass = resultClass;
            this.results = results;
        }
    }

    private final Map<Class<?>, Map<Object, Object>> store = new HashMap<>();
    private final List<RecordedQuery> queries = new ArrayList<>();
    private final List<Object> persisted = new ArrayList<>();
    private final List<Object> merged = new ArrayList<>();
    private final List<Object> removed = new ArrayList<>();
    private Function<RecordedQuery, List<Object>> answers = q -> new ArrayList<>();
    private long nextId = 1000L;
    private final Map<Object, StringBuilder> criteria = new IdentityHashMap<>();
    private final EntityManager proxy;

    public FakeEntityManager() {
        proxy = Fake.of(EntityManager.class, this::handle);
    }

    public EntityManager get() {
        return proxy;
    }

    /** Makes {@code em.find(type, id)} return the entity. */
    public FakeEntityManager put(Class<?> type, Object id, Object entity) {
        store.computeIfAbsent(type, k -> new HashMap<>()).put(id, entity);
        return this;
    }

    /** Decides the rows returned by every query (JPQL text, named or criteria). */
    public FakeEntityManager answer(Function<RecordedQuery, List<Object>> answers) {
        this.answers = answers;
        return this;
    }

    public FakeEntityManager nextId(long nextId) {
        this.nextId = nextId;
        return this;
    }

    public List<RecordedQuery> queries() {
        return queries;
    }

    public RecordedQuery onlyQuery() {
        if (queries.size() != 1) {
            throw new AssertionError("Expected exactly one query, got " + queries.size());
        }
        return queries.get(0);
    }

    public List<Object> persisted() {
        return persisted;
    }

    public List<Object> merged() {
        return merged;
    }

    public List<Object> removed() {
        return removed;
    }

    private Object handle(String method, Object[] args) throws Exception {
        switch (method) {
            case "find":
                return store.getOrDefault((Class<?>) args[0], Map.of()).get(args[1]);
            case "persist":
                assignId(args[0]);
                persisted.add(args[0]);
                return null;
            case "merge":
                merged.add(args[0]);
                return args[0];
            case "remove":
                removed.add(args[0]);
                return null;
            case "createQuery":
                if (args[0] instanceof String) {
                    return typedQuery(record((String) args[0], args.length > 1 ? (Class<?>) args[1] : null));
                }
                return typedQuery(record("criteria: " + criteria.get(args[0]), null));
            case "createNamedQuery":
                return typedQuery(record("named:" + args[0], args.length > 1 ? (Class<?>) args[1] : null));
            case "getCriteriaBuilder":
                return criteriaBuilder();
            default:
                throw Fake.unexpected("EntityManager." + method);
        }
    }

    private RecordedQuery record(String jpql, Class<?> resultClass) {
        RecordedQuery q = new RecordedQuery(jpql, resultClass, new ArrayList<>());
        queries.add(q);
        return q;
    }

    private void assignId(Object entity) throws Exception {
        Method setId = entity.getClass().getMethod("setId", Long.class);
        setId.invoke(entity, nextId++);
    }

    private TypedQuery<?> typedQuery(RecordedQuery q) {
        Fake.Handler handler = (method, args) -> {
            switch (method) {
                case "setParameter":
                    q.params.put((String) args[0], args[1]);
                    return null; // replaced below by the proxy itself
                case "setMaxResults":
                    q.maxResults = (Integer) args[0];
                    return null;
                case "setFirstResult":
                    q.firstResult = (Integer) args[0];
                    return null;
                case "getResultList":
                    return answers.apply(q);
                case "getSingleResult":
                    List<Object> rows = answers.apply(q);
                    if (rows.isEmpty()) {
                        throw new NoResultException("fake: no rows");
                    }
                    return rows.get(0);
                default:
                    throw Fake.unexpected("TypedQuery." + method);
            }
        };
        TypedQuery<?>[] self = new TypedQuery<?>[1];
        self[0] = Fake.of(TypedQuery.class, (method, args) -> {
            Object result = handler.invoke(method, args);
            return method.startsWith("set") ? self[0] : result;
        });
        return self[0];
    }

    private CriteriaBuilder criteriaBuilder() {
        return Fake.of(CriteriaBuilder.class, (method, args) -> {
            switch (method) {
                case "createQuery":
                    return criteriaQuery();
                case "count":
                    return Fake.of(Expression.class, (m, a) -> {
                        throw Fake.unexpected("Expression." + m);
                    });
                default:
                    throw Fake.unexpected("CriteriaBuilder." + method);
            }
        });
    }

    private CriteriaQuery<?> criteriaQuery() {
        StringBuilder description = new StringBuilder();
        CriteriaQuery<?>[] self = new CriteriaQuery<?>[1];
        self[0] = Fake.of(CriteriaQuery.class, (method, args) -> {
            switch (method) {
                case "from":
                    description.append("from ").append(((Class<?>) args[0]).getSimpleName());
                    return Fake.of(Root.class, (m, a) -> {
                        throw Fake.unexpected("Root." + m);
                    });
                case "select":
                    description.append(args[0] instanceof Root ? " select root" : " select expression");
                    return self[0];
                default:
                    throw Fake.unexpected("CriteriaQuery." + method);
            }
        });
        criteria.put(self[0], description);
        return self[0];
    }

    /** Helper for single-value answers that may be null, such as MAX(id). */
    public static List<Object> rows(Object... values) {
        List<Object> list = new ArrayList<>();
        for (Object v : values) {
            list.add(v);
        }
        return list;
    }
}
