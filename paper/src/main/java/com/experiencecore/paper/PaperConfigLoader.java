package com.experiencecore.paper;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;

public final class PaperConfigLoader {

    private static final String CONFIG_FILE_NAME = "config.yml";

    private PaperConfigLoader() {
    }

    public static void createIfMissing(Path dataDirectory) throws IOException {
        Files.createDirectories(dataDirectory);
        Path configFile = dataDirectory.resolve(CONFIG_FILE_NAME);
        if (Files.exists(configFile)) {
            return;
        }
        try (OutputStream outputStream = Files.newOutputStream(configFile);
             OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
            writer.write(defaultYaml());
        }
    }

    public static YamlConfiguration load(Path dataDirectory) {
        Path configFile = dataDirectory.resolve(CONFIG_FILE_NAME);
        return YamlConfiguration.loadConfiguration(configFile.toFile());
    }

    private static String defaultYaml() {
        return """
                # ExperienceCore Paper 配置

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
}
