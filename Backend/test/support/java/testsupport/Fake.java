package testsupport;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Minimal dynamic fake for interfaces, so the unit tests need no mocking library.
 * The handler receives the method name and the arguments; any call the handler
 * does not expect must fail loudly through {@link #unexpected(String)}.
 */
public final class Fake {

    @FunctionalInterface
    public interface Handler {
        Object invoke(String method, Object[] args) throws Throwable;
    }

    private Fake() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T of(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(Fake.class.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        switch (method.getName()) {
                            case "equals":
                                return proxy == args[0];
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            default:
                                return "Fake<" + type.getSimpleName() + ">";
                        }
                    }
                    try {
                        return handler.invoke(method.getName(), args == null ? new Object[0] : args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    public static UnsupportedOperationException unexpected(String method) {
        return new UnsupportedOperationException("Unexpected call in test fake: " + method);
    }
}
