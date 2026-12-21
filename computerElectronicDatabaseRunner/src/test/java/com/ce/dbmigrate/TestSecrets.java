package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.fail;

final class TestSecrets {

    static final String PASSWORD = "S3nT1n3l-PASS-9f3a";

    private TestSecrets() {
    }

    static void assertAbsent(String... texts) {
        if (texts == null) {
            return;
        }
        for (String text : texts) {
            if (text != null && text.contains(PASSWORD)) {
                fail("La salida contiene la contraseña centinela");
            }
        }
    }
}
