package com.experiencecore.paper;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class PlayerJoinListener implements Listener {

    private final ExperienceCorePaperPlugin plugin;
    private final long defaultExperience;

    public PlayerJoinListener(ExperienceCorePaperPlugin plugin, long defaultExperience) {
        this.plugin = plugin;
        this.defaultExperience = defaultExperience;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getExperienceService()
                .initializePlayer(player.getUniqueId(), player.getName(), defaultExperience)
                .whenComplete((ignored, throwable) -> {
                    if (throwable != null) {
                        plugin.getLogger().warning("初始化玩家 " + player.getName() + " 的经验失败: " + throwable.getMessage());
                    }
                });
    }
}
