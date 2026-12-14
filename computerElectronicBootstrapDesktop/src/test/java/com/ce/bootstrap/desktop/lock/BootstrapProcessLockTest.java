package com.ce.bootstrap.desktop.lock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ce.bootstrap.desktop.process.BootstrapLaunchException;

class BootstrapProcessLockTest {

    @Test
    void secondAcquireFailsUntilTheFirstIsReleased(@TempDir Path dir) {
        Path lockFile = dir.resolve("runtime").resolve("bootstrap.lock");
        BootstrapProcessLock first = new BootstrapProcessLock(lockFile);
        BootstrapProcessLock second = new BootstrapProcessLock(lockFile);

        first.acquire();
        assertTrue(first.isHeld());
        BootstrapLaunchException rejected = assertThrows(BootstrapLaunchException.class, second::acquire);
        assertEquals(BootstrapProcessLock.BUSY_MESSAGE, rejected.getMessage());
        assertFalse(second.isHeld());

        first.close();
        assertFalse(first.isHeld());
        second.acquire();
        assertTrue(second.isHeld());
        second.close();
    }

    @Test
    void closingTheChannelMakesTheLockAvailableAgain(@TempDir Path dir) {
        Path lockFile = dir.resolve("runtime").resolve("orphan.lock");
        BootstrapProcessLock held = new BootstrapProcessLock(lockFile);
        held.acquire();
        assertTrue(held.isHeld());

        // Cerrar el canal libera el FileLock del sistema aunque el archivo siga en disco.
        held.close();
        assertFalse(held.isHeld());

        BootstrapProcessLock afterUnexpectedClose = new BootstrapProcessLock(lockFile);
        afterUnexpectedClose.acquire();
        assertTrue(afterUnexpectedClose.isHeld());
        afterUnexpectedClose.close();
    }
}
