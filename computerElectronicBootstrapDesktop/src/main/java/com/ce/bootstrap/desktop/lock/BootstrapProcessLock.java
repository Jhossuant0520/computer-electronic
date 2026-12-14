package com.ce.bootstrap.desktop.lock;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import com.ce.bootstrap.desktop.process.BootstrapLaunchException;

/**
 * Exclusión entre procesos del asistente.
 * <p>
 * Usa un {@link FileLock} exclusivo del sistema operativo. El archivo puede
 * permanecer en disco, pero el bloqueo se suelta cuando el proceso termina o
 * se cierra el canal. No es un bit en un archivo que pueda quedar “atascado”
 * tras un cierre inesperado.
 */
public final class BootstrapProcessLock implements AutoCloseable {

    public static final String BUSY_MESSAGE =
        "Ya hay otra inicialización en curso en este equipo. Cierra la otra ventana o espera a que termine.";

    private final Path lockFile;
    private FileChannel channel;
    private FileLock lock;

    public BootstrapProcessLock(Path lockFile) {
        this.lockFile = lockFile;
    }

    public Path lockFile() {
        return lockFile;
    }

    public boolean isHeld() {
        return lock != null && lock.isValid();
    }

    public void acquire() {
        if (isHeld()) {
            throw new BootstrapLaunchException(BUSY_MESSAGE);
        }
        try {
            Files.createDirectories(lockFile.getParent());
            channel = FileChannel.open(
                lockFile,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE);
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException ex) {
                closeQuietly();
                throw new BootstrapLaunchException(BUSY_MESSAGE);
            }
            if (lock == null) {
                closeQuietly();
                throw new BootstrapLaunchException(BUSY_MESSAGE);
            }
        } catch (BootstrapLaunchException ex) {
            throw ex;
        } catch (IOException ex) {
            closeQuietly();
            throw new BootstrapLaunchException(
                "No se pudo reservar la inicialización en este equipo.");
        }
    }

    @Override
    public void close() {
        closeQuietly();
    }

    private void closeQuietly() {
        if (lock != null) {
            try {
                lock.release();
            } catch (IOException ex) {
                // El canal se cierra a continuación.
            }
            lock = null;
        }
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ex) {
                // Liberar el candado es lo prioritario.
            }
            channel = null;
        }
    }
}
