package com.ce.dbmigrate;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.Consumer;

final class FakeJdbc {

    private FakeJdbc() {
    }

    static Connection database(String schema, Consumer<String> sqlSeen) {
        ClassLoader loader = Connection.class.getClassLoader();
        if (loader == null) {
            loader = ClassLoader.getSystemClassLoader();
        }
        ClassLoader classLoader = loader;
        var handler = (java.lang.reflect.InvocationHandler) (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "fake-jdbc";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            return switch (method.getName()) {
                case "createStatement" -> Proxy.newProxyInstance(
                    classLoader, new Class<?>[] {Statement.class}, (p, m, a) -> handle(schema, sqlSeen, classLoader, m, a));
                case "executeQuery" -> {
                    String sql = String.valueOf(args[0]);
                    sqlSeen.accept(sql);
                    if (!"SELECT DATABASE()".equals(sql)) {
                        throw new SQLException("consulta no permitida");
                    }
                    yield Proxy.newProxyInstance(
                        classLoader, new Class<?>[] {ResultSet.class}, (p, m, a) -> handle(schema, sqlSeen, classLoader, m, a));
                }
                case "next" -> true;
                case "getString" -> schema;
                case "close" -> null;
                case "isClosed" -> false;
                default -> defaultValue(method.getReturnType());
            };
        };
        return (Connection) Proxy.newProxyInstance(classLoader, new Class<?>[] {Connection.class}, handler);
    }

    private static Object handle(
        String schema,
        Consumer<String> sqlSeen,
        ClassLoader classLoader,
        java.lang.reflect.Method method,
        Object[] args
    ) throws SQLException {
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "toString" -> "fake-jdbc";
                case "hashCode" -> 1;
                case "equals" -> false;
                default -> null;
            };
        }
        return switch (method.getName()) {
            case "executeQuery" -> {
                String sql = String.valueOf(args[0]);
                sqlSeen.accept(sql);
                if (!"SELECT DATABASE()".equals(sql)) {
                    throw new SQLException("consulta no permitida");
                }
                yield Proxy.newProxyInstance(
                    classLoader,
                    new Class<?>[] {ResultSet.class},
                    (p, m, a) -> handle(schema, sqlSeen, classLoader, m, a));
            }
            case "next" -> true;
            case "getString" -> schema;
            case "close" -> null;
            case "isClosed" -> false;
            default -> defaultValue(method.getReturnType());
        };
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        return null;
    }
}
