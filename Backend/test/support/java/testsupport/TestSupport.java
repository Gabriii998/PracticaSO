package testsupport;

import authn.Credentials;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import model.entities.Customer;

/** Small helpers shared by unit and integration tests. Assertions stay in the tests. */
public final class TestSupport {

    private TestSupport() {
    }

    /** Sets a private field declared by the object's class or one of its superclasses. */
    public static void inject(Object target, String fieldName, Object value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalArgumentException("No field " + fieldName + " in " + target.getClass());
    }

    /** "Basic base64(user:password)", written independently of the production decoder. */
    public static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** "Basic base64(raw)" for malformed credential payloads. */
    public static String basicRaw(String raw) {
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Credentials credentials(Long id, String username, String password) {
        Credentials c = new Credentials();
        c.setId(id);
        c.setUsername(username);
        c.setPassword(password);
        return c;
    }

    public static Customer customer(Long id, String name, String username, String password) {
        Customer c = new Customer();
        c.setId(id);
        c.setName(name);
        c.setEmail(username + "@example.com");
        c.setCredentials(credentials(id, username, password));
        return c;
    }

    /** UriInfo whose absolute path is the given URI, as JAX-RS provides for POST /prompt. */
    public static UriInfo uriInfo(String absolutePath) {
        return Fake.of(UriInfo.class, (method, args) -> {
            if (method.equals("getAbsolutePathBuilder")) {
                return UriBuilder.fromUri(absolutePath);
            }
            throw Fake.unexpected("UriInfo." + method);
        });
    }
}
