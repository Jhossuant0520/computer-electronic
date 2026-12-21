package com.ce.dbmigrate;

import java.util.HashMap;
import java.util.Map;

final class MapEnvironment implements EnvironmentVariables {

    private final Map<String, String> values;

    MapEnvironment(Map<String, String> values) {
        this.values = new HashMap<>(values);
    }

    @Override
    public String get(String name) {
        return values.get(name);
    }
}
