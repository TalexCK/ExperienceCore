package com.experiencecore.shared;

public record StorageSettings(
        String host,
        int port,
        String database,
        String username,
        String password,
        boolean useSsl,
        String tablePrefix
) {

    public String normalizedPrefix() {
        return tablePrefix == null || tablePrefix.isBlank() ? "ec_" : tablePrefix;
    }
}
