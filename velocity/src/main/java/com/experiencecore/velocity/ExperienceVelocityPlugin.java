package com.experiencecore.velocity;

import com.experiencecore.shared.ExperiencePlatformService;
import com.experiencecore.shared.PlatformLogger;
import com.experiencecore.shared.StorageSettings;
import com.experiencecore.velocity.command.ExperienceCommand;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;

/**
 * Velocity 平台入口。
 */
@Plugin(
        id = "experiencecore",
        name = "ExperienceCore",
        version = "1.0.0",
        authors = {"Codex"}
)
public final class ExperienceVelocityPlugin {

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final Path dataDirectory;
    private ExperiencePlatformService experienceService;
    private int logPageSize;
    private boolean devMode;
    private long defaultExperience;

    @Inject
    public ExperienceVelocityPlugin(
            ProxyServer proxyServer,
            Logger logger,
            @DataDirectory Path dataDirectory
    ) {
        this.proxyServer = proxyServer;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        try {
            VelocityConfigLoader.ConfigValues configValues = VelocityConfigLoader.load(dataDirectory);
            this.logPageSize = configValues.logPageSize();
            this.devMode = configValues.devMode();
            this.defaultExperience = configValues.defaultExperience();
            this.experienceService = new ExperiencePlatformService(
                    configValues.storageSettings(),
                    this::resolvePlayerNames,
                    new Slf4jPlatformLogger()
            );
            this.experienceService.initialize().join();
            registerCommands();
            logger.info("ExperienceCore Velocity 已启用。");
        } catch (IOException exception) {
            logger.error("读取配置失败，插件无法启用。", exception);
        } catch (RuntimeException exception) {
            logger.error("初始化共享经验服务失败。", exception);
        }
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (experienceService != null) {
            experienceService.close();
        }
    }

    public ExperiencePlatformService getExperienceService() {
        return experienceService;
    }

    @Subscribe
    public void onPostLogin(PostLoginEvent event) {
        if (experienceService == null) {
            return;
        }
        experienceService.initializePlayer(
                event.getPlayer().getUniqueId(),
                event.getPlayer().getUsername(),
                defaultExperience
        ).whenComplete((ignored, throwable) -> {
            if (throwable != null) {
                logger.warn("初始化玩家 {} 的经验失败: {}", event.getPlayer().getUsername(), throwable.getMessage());
            }
        });
    }

    private void registerCommands() {
        CommandManager commandManager = proxyServer.getCommandManager();
        commandManager.register(
                commandManager.metaBuilder("ec")
                        .plugin(this)
                        .build(),
                new ExperienceCommand(experienceService, logPageSize, devMode, defaultExperience)
        );
    }

    private Map<UUID, String> resolvePlayerNames(Iterable<UUID> playerIds) {
        LinkedHashMap<UUID, String> names = new LinkedHashMap<>();
        for (UUID playerId : playerIds) {
            String name = proxyServer.getPlayer(playerId)
                    .map(com.velocitypowered.api.proxy.Player::getUsername)
                    .orElse("");
            names.put(playerId, name);
        }
        return names;
    }

    private final class Slf4jPlatformLogger implements PlatformLogger {

        @Override
        public void info(String message) {
            logger.info(message);
        }

        @Override
        public void warn(String message) {
            logger.warn(message);
        }

        @Override
        public void error(String message, Throwable throwable) {
            logger.error(message, throwable);
        }
    }
}
