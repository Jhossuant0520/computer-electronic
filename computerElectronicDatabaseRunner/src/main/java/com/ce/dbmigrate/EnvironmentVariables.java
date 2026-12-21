package com.ce.dbmigrate;

/** Lectura de variables de entorno. Los tests sustituyen la implementación. */
public interface EnvironmentVariables {

    String get(String name);

    static EnvironmentVariables system() {
        return System::getenv;
    }
}
