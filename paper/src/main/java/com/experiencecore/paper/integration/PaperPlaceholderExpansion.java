package com.experiencecore.paper.integration;

import com.experiencecore.paper.ExperienceCorePaperPlugin;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class PaperPlaceholderExpansion extends me.clip.placeholderapi.expansion.PlaceholderExpansion {

    private final ExperienceCorePaperPlugin plugin;

    public PaperPlaceholderExpansion(ExperienceCorePaperPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "experiencecore";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Codex";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null || player.getUniqueId() == null) {
            return "0";
        }

        if (!params.equalsIgnoreCase("experience")) {
            return null;
        }

        try {
            Long value = plugin.getExperienceService().getExperience(player.getUniqueId()).join();
            return String.valueOf(value == null ? 0L : value);
        } catch (Exception exception) {
            plugin.getLogger().warning("读取 PlaceholderAPI 占位符失败: " + exception.getMessage());
            return "0";
        }
    }
}
