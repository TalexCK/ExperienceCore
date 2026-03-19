package com.experiencecore.paper;

import com.experiencecore.api.ExperienceApi;
import com.experiencecore.paper.command.PaperExperienceCommand;
import com.experiencecore.paper.integration.PaperPlaceholderExpansion;
import com.experiencecore.shared.ExperiencePlatformService;
import com.experiencecore.shared.PlatformLogger;
import com.experiencecore.shared.StorageSettings;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExperienceCorePaperPlugin extends JavaPlugin {

    private ExperiencePlatformService experienceService;
    private PaperPlaceholderExpansion placeholderExpansion;

    @Override
    public void onEnable() {
        try {
            PaperConfigLoader.createIfMissing(getDataFolder().toPath());
        } catch (IOException exception) {
            getLogger().log(Level.SEVERE, "创建默认配置失败，插件无法启用。", exception);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        PluginConfig pluginConfig = PluginConfig.load(getDataFolder().toPath());
        this.experienceService = new ExperiencePlatformService(
                pluginConfig.storage,
                this::resolvePlayerNames,
                new BukkitPlatformLogger()
        );

        try {
            this.experienceService.initialize().join();
        } catch (Exception exception) {
            Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
            getLogger().log(Level.SEVERE, "连接 MySQL 失败，请检查 config.yml 中的数据库配置。", cause);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getServer().getServicesManager().register(
                ExperienceApi.class,
                this.experienceService,
                this,
                ServicePriority.Normal
        );

        PaperExperienceCommand ecCommand = new PaperExperienceCommand(
                this,
                pluginConfig.logPageSize,
                pluginConfig.devMode,
                pluginConfig.defaultExperience
        );
        Objects.requireNonNull(getCommand("ec")).setExecutor(ecCommand);
        Objects.requireNonNull(getCommand("ec")).setTabCompleter(ecCommand);

        getServer().getPluginManager().registerEvents(
                new PlayerJoinListener(this, pluginConfig.defaultExperience),
                this
        );

        registerPlaceholderApi();
    }

    @Override
    public void onDisable() {
        if (placeholderExpansion != null) {
            placeholderExpansion.unregister();
            placeholderExpansion = null;
        }

        if (experienceService != null) {
            experienceService.close();
            experienceService = null;
        }

        getServer().getServicesManager().unregisterAll(this);
    }

    public ExperiencePlatformService getExperienceService() {
        return Objects.requireNonNull(experienceService, "经验服务尚未初始化");
    }

    private void registerPlaceholderApi() {
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            getLogger().info("未检测到 PlaceholderAPI，跳过占位符注册。");
            return;
        }

        this.placeholderExpansion = new PaperPlaceholderExpansion(this);
        if (placeholderExpansion.register()) {
            getLogger().info("已注册 PlaceholderAPI 扩展。");
            return;
        }

        getLogger().warning("PlaceholderAPI 扩展注册失败。");
        this.placeholderExpansion = null;
    }

    private Map<UUID, String> resolvePlayerNames(Iterable<UUID> playerIds) {
        java.util.LinkedHashMap<UUID, String> names = new java.util.LinkedHashMap<>();
        for (UUID playerId : playerIds) {
            String name = "";
            org.bukkit.entity.Player onlinePlayer = getServer().getPlayer(playerId);
            if (onlinePlayer != null) {
                name = onlinePlayer.getName();
            } else {
                name = getServer().getOfflinePlayer(playerId).getName();
                if (name == null) {
                    name = "";
                }
            }
            names.put(playerId, name);
        }
        return names;
    }

    private final class BukkitPlatformLogger implements PlatformLogger {

        @Override
        public void info(String message) {
            getLogger().info(message);
        }

        @Override
        public void warn(String message) {
            getLogger().warning(message);
        }

        @Override
        public void error(String message, Throwable throwable) {
            getLogger().log(Level.SEVERE, message, throwable);
        }
    }

    private static final class PluginConfig {

        final StorageSettings storage;
        final int logPageSize;
        final boolean devMode;
        final long defaultExperience;

        PluginConfig(StorageSettings storage, int logPageSize, boolean devMode, long defaultExperience) {
            this.storage = storage;
            this.logPageSize = logPageSize;
            this.devMode = devMode;
            this.defaultExperience = defaultExperience;
        }

        static PluginConfig load(java.nio.file.Path dataDirectory) {
            YamlConfiguration config = PaperConfigLoader.load(dataDirectory);
            StorageSettings storage = new StorageSettings(
                    config.getString("mysql.host", "127.0.0.1"),
                    config.getInt("mysql.port", 3306),
                    config.getString("mysql.database", "experiencecore"),
                    config.getString("mysql.username", "root"),
                    config.getString("mysql.password", "password"),
                    config.getBoolean("mysql.use-ssl", false),
                    config.getString("mysql.table-prefix", "ec_")
            );
            int logPageSize = config.getInt("command.log-page-size", 10);
            boolean devMode = config.getBoolean("dev.enabled", true);
            long defaultExperience = config.getLong("dev.default-experience", 1000L);
            return new PluginConfig(storage, logPageSize, devMode, defaultExperience);
        }
    }
}
