package com.ce.dbmigrate;

import org.flywaydb.core.api.logging.Log;
import org.flywaydb.core.api.logging.LogCreator;
import org.flywaydb.core.api.logging.LogFactory;

/**
 * Flyway borra el logger activo al aplicar la configuración y, con {@code loggers=console},
 * usa el logger de reserva. Ese logger de reserva es el único que escribe, y siempre redacta.
 */
public final class FlywayLogBridge implements LogCreator {

    private final Redactor redactor;
    private final ConsoleOutput console;

    private FlywayLogBridge(Redactor redactor, ConsoleOutput console) {
        this.redactor = redactor;
        this.console = console;
    }

    public static void install(Redactor redactor, ConsoleOutput console) {
        FlywayLogBridge bridge = new FlywayLogBridge(redactor, console);
        LogFactory.setFallbackLogCreator(bridge);
        LogFactory.setLogCreator(bridge);
    }

    @Override
    public Log createLogger(Class<?> clazz) {
        return new Log() {
            @Override
            public boolean isDebugEnabled() {
                return false;
            }

            @Override
            public void debug(String message) {
                // El nivel debug de Flyway vuelca la configuración, incluida la URL.
            }

            @Override
            public void info(String message) {
                console.info(line(message));
            }

            @Override
            public void warn(String message) {
                console.error(line(message));
            }

            @Override
            public void error(String message) {
                console.error(line(message));
            }

            @Override
            public void error(String message, Exception exception) {
                console.error(line(message));
                if (exception == null) {
                    return;
                }
                String detail = ErrorClassifier.publishable(exception.getMessage());
                if (detail.isEmpty()) {
                    console.error(exception.getClass().getSimpleName());
                    return;
                }
                console.error(exception.getClass().getSimpleName() + ": " + detail);
            }

            @Override
            public void notice(String message) {
                console.info(line(message));
            }

            private String line(String message) {
                return "flyway=" + redactor.apply(message == null ? "" : message);
            }
        };
    }
}
