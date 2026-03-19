package com.experiencecore.shared;

import com.experiencecore.shared.ExperienceLogEntry;
import com.experiencecore.shared.ExperienceOutcome;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;

public final class MySqlExperienceRepository {

    private final StorageSettings settings;
    private final PlatformLogger logger;
    private final String experienceTable;
    private final String logTable;

    public MySqlExperienceRepository(StorageSettings settings, PlatformLogger logger) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.experienceTable = settings.normalizedPrefix() + "player_experience";
        this.logTable = settings.normalizedPrefix() + "experience_logs";
    }

    public void initialize() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException exception) {
            throw new SQLException("未找到 MySQL JDBC 驱动", exception);
        }

        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid CHAR(36) NOT NULL PRIMARY KEY,
                        player_name VARCHAR(32) NOT NULL DEFAULT '',
                        experience BIGINT NOT NULL DEFAULT 0,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """.formatted(experienceTable));

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS %s (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        player_uuid CHAR(36) NOT NULL,
                        player_name VARCHAR(32) NOT NULL DEFAULT '',
                        change_amount BIGINT NOT NULL,
                        balance_after BIGINT NOT NULL,
                        base_experience BIGINT NOT NULL,
                        multiple DOUBLE NOT NULL,
                        outcome VARCHAR(16) NOT NULL,
                        source VARCHAR(32) NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_%s_player_time (player_uuid, created_at DESC)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """.formatted(logTable, settings.normalizedPrefix() + "log"));
        }
    }

    public long getExperience(UUID playerId) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT experience FROM " + experienceTable + " WHERE player_uuid = ?"
             )) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong("experience");
                }
                return 0L;
            }
        }
    }

    public long applyChange(
            UUID playerId,
            String playerName,
            long changeAmount,
            long baseExperience,
            double multiple,
            ExperienceOutcome outcome,
            String source
    ) throws SQLException {
        if (changeAmount == 0) {
            return getExperience(playerId);
        }

        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                upsertPlayer(connection, playerId, playerName);
                long current = lockAndReadExperience(connection, playerId);
                long updated = current + changeAmount;
                updateExperience(connection, playerId, playerName, updated);
                insertLog(connection, playerId, playerName, changeAmount, updated, baseExperience, multiple, outcome, source);
                connection.commit();
                return updated;
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public long resetPlayer(UUID playerId, String playerName, long targetExperience) throws SQLException {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                upsertPlayer(connection, playerId, playerName);
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE " + experienceTable + " SET experience = ?, player_name = ? WHERE player_uuid = ?"
                )) {
                    statement.setLong(1, targetExperience);
                    statement.setString(2, safeName(playerName));
                    statement.setString(3, playerId.toString());
                    statement.executeUpdate();
                }
                connection.commit();
                return targetExperience;
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public void initializePlayer(UUID playerId, String playerName, long defaultExperience) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT IGNORE INTO " + experienceTable + " (player_uuid, player_name, experience) VALUES (?, ?, ?)"
             )) {
            statement.setString(1, playerId.toString());
            statement.setString(2, safeName(playerName));
            statement.setLong(3, defaultExperience);
            statement.executeUpdate();
        }
    }

    public int resetAllPlayers(long targetExperience) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE " + experienceTable + " SET experience = ?"
             )) {
            statement.setLong(1, targetExperience);
            return statement.executeUpdate();
        }
    }

    public List<ExperienceLogEntry> getLogs(UUID playerId, int offset, int limit) throws SQLException {
        List<ExperienceLogEntry> entries = new ArrayList<>();
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, player_uuid, player_name, change_amount, balance_after,
                            base_experience, multiple, outcome, source, created_at
                     FROM %s
                     WHERE player_uuid = ?
                     ORDER BY created_at DESC, id DESC
                     LIMIT ? OFFSET ?
                     """.formatted(logTable))) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, limit);
            statement.setInt(3, offset);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    Timestamp createdAt = resultSet.getTimestamp("created_at");
                    entries.add(new ExperienceLogEntry(
                            resultSet.getLong("id"),
                            UUID.fromString(resultSet.getString("player_uuid")),
                            resultSet.getString("player_name"),
                            resultSet.getLong("change_amount"),
                            resultSet.getLong("balance_after"),
                            resultSet.getLong("base_experience"),
                            resultSet.getDouble("multiple"),
                            ExperienceOutcome.valueOf(resultSet.getString("outcome")),
                            resultSet.getString("source"),
                            createdAt == null ? Instant.EPOCH : createdAt.toInstant()
                    ));
                }
            }
        }
        return entries;
    }

    private Connection openConnection() throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", settings.username());
        properties.setProperty("password", settings.password());
        properties.setProperty("useSSL", Boolean.toString(settings.useSsl()));
        properties.setProperty("characterEncoding", "utf8");
        properties.setProperty("serverTimezone", "UTC");
        properties.setProperty("allowPublicKeyRetrieval", "true");
        String url = "jdbc:mysql://%s:%d/%s".formatted(settings.host(), settings.port(), settings.database());
        return DriverManager.getConnection(url, properties);
    }

    private void upsertPlayer(Connection connection, UUID playerId, String playerName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO %s (player_uuid, player_name, experience)
                VALUES (?, ?, 0)
                ON DUPLICATE KEY UPDATE player_name = VALUES(player_name)
                """.formatted(experienceTable))) {
            statement.setString(1, playerId.toString());
            statement.setString(2, safeName(playerName));
            statement.executeUpdate();
        }
    }

    private long lockAndReadExperience(Connection connection, UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT experience FROM " + experienceTable + " WHERE player_uuid = ? FOR UPDATE"
        )) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return 0L;
                }
                return resultSet.getLong("experience");
            }
        }
    }

    private void updateExperience(Connection connection, UUID playerId, String playerName, long updatedExperience) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE %s
                SET experience = ?, player_name = ?
                WHERE player_uuid = ?
                """.formatted(experienceTable))) {
            statement.setLong(1, updatedExperience);
            statement.setString(2, safeName(playerName));
            statement.setString(3, playerId.toString());
            statement.executeUpdate();
        }
    }

    private void insertLog(
            Connection connection,
            UUID playerId,
            String playerName,
            long changeAmount,
            long balanceAfter,
            long baseExperience,
            double multiple,
            ExperienceOutcome outcome,
            String source
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO %s (
                    player_uuid, player_name, change_amount, balance_after,
                    base_experience, multiple, outcome, source
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.formatted(logTable))) {
            statement.setString(1, playerId.toString());
            statement.setString(2, safeName(playerName));
            statement.setLong(3, changeAmount);
            statement.setLong(4, balanceAfter);
            statement.setLong(5, baseExperience);
            statement.setDouble(6, multiple);
            statement.setString(7, outcome.name());
            statement.setString(8, source);
            statement.executeUpdate();
        }
    }

    private String safeName(String playerName) {
        if (playerName == null || playerName.isBlank()) {
            return "";
        }
        if (playerName.length() <= 32) {
            return playerName;
        }
        logger.warn("检测到过长玩家名，已截断到 32 字符: " + playerName);
        return playerName.substring(0, 32);
    }
}
