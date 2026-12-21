package com.ce.dbmigrate;

import java.sql.Connection;
import java.sql.SQLException;

/** Apertura JDBC. La ejecución normal usa el driver; los tests no abren sockets. */
@FunctionalInterface
public interface JdbcConnector {

    Connection connect(String url, String user, String password) throws SQLException;
}
