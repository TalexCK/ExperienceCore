package com.experiencecore.velocity;

import com.experiencecore.shared.StorageSettings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * 负责生成并读取 Velocity 侧配置（config.yml）。
 */
public final class VelocityConfigLoader {

    private static final String CONFIG_FILE_NAME = "config.yml";

    private VelocityConfigLoader() {
    }

    public static ConfigValues load(Path dataDirectory) throws IOException {
        Files.createDirectories(dataDirectory);
        Path configFile = dataDirectory.resolve(CONFIG_FILE_NAME);

        if (Files.notExists(configFile)) {
            try (OutputStream outputStream = Files.newOutputStream(configFile);
                 OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                writer.write(defaultYaml());
            }
        }

        Map<String, Object> config;
        try (InputStream inputStream = Files.newInputStream(configFile)) {
            Yaml yaml = new Yaml();
            Map<String, Object> loaded = yaml.load(inputStream);
            config = loaded != null ? loaded : new LinkedHashMap<>();
        }

        StorageSettings storageSettings = new StorageSettings(
                getString(config, "mysql", "host", "127.0.0.1"),
                getInt(config, "mysql", "port", 3306),
                getString(config, "mysql", "database", "experiencecore"),
                getString(config, "mysql", "username", "root"),
                getString(config, "mysql", "password", "password"),
                getBoolean(config, "mysql", "use-ssl", false),
                getString(config, "mysql", "table-prefix", "ec_")
        );
        int pageSize = getInt(config, "command", "log-page-size", 10);
        boolean devMode = getBoolean(config, "dev", "enabled", true);
        long defaultExperience = getLong(config, "dev", "default-experience", 1000L);
        return new ConfigValues(storageSettings, Math.max(1, pageSize), devMode, defaultExperience);
    }

    private static String getString(Map<String, Object> config, String section, String key, String defaultValue) {
        Object sec = config.get(section);
        if (!(sec instanceof Map<?, ?> sectionMap)) {
            return defaultValue;
        }
        Object value = sectionMap.get(key);
        return value != null ? value.toString() : defaultValue;
    }

    private static int getInt(Map<String, Object> config, String section, String key, int defaultValue) {
        Object sec = config.get(section);
        if (!(sec instanceof Map<?, ?> sectionMap)) {
            return defaultValue;
        }
        Object value = sectionMap.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }

    private static long getLong(Map<String, Object> config, String section, String key, long defaultValue) {
        Object sec = config.get(section);
        if (!(sec instanceof Map<?, ?> sectionMap)) {
            return defaultValue;
        }
        Object value = sectionMap.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(value.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }

    private static boolean getBoolean(Map<String, Object> config, String section, String key, boolean defaultValue) {
        Object sec = config.get(section);
        if (!(sec instanceof Map<?, ?> sectionMap)) {
            return defaultValue;
        }
        Object value = sectionMap.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value != null) {
            return Boolean.parseBoolean(value.toString());
        }
        return defaultValue;
    }

    private static String defaultYaml() {
        return """
                # ExperienceCore Velocity 配置

                mysql:
                  host: 127.0.0.1
                  port: 3306
                  database: experiencecore
                  username: root
                  password: password
                  use-ssl: false
                  table-prefix: ec_

                command:
                  log-page-size: 10

                dev:
                  enabled: true
                  default-experience: 1000
                """;
    }

    public record ConfigValues(StorageSettings storageSettings, int logPageSize, boolean devMode, long defaultExperience) {
    }
}
