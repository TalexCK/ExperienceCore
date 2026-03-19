package com.experiencecore.paper.command;

import com.experiencecore.shared.ExperienceLogEntry;
import com.experiencecore.paper.ExperienceCorePaperPlugin;
import java.text.DecimalFormat;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class PaperExperienceCommand implements CommandExecutor, TabCompleter {

    private static final DecimalFormat MULTIPLE_FORMAT = new DecimalFormat("0.##");

    private final ExperienceCorePaperPlugin plugin;
    private final int pageSize;
    private final boolean devMode;
    private final long defaultExperience;

    public PaperExperienceCommand(ExperienceCorePaperPlugin plugin, int pageSize, boolean devMode, long defaultExperience) {
        this.plugin = plugin;
        this.pageSize = Math.max(1, pageSize);
        this.devMode = devMode;
        this.defaultExperience = defaultExperience;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行。");
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("log")) {
            int page = parsePage(args);
            queryLogs(player, page);
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reset")) {
            if (!devMode) {
                player.sendMessage(ChatColor.RED + "该命令仅在开发模式下可用。");
                return true;
            }
            resetAllExperience(player);
            return true;
        }

        queryCurrentExperience(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            List<String> suggestions = new java.util.ArrayList<>();
            if ("log".startsWith(input)) {
                suggestions.add("log");
            }
            if (devMode && "reset".startsWith(input)) {
                suggestions.add("reset");
            }
            return suggestions;
        }
        return Collections.emptyList();
    }

    private void queryCurrentExperience(Player player) {
        plugin.getExperienceService().getExperience(player.getUniqueId()).whenComplete((experience, throwable) -> plugin.getServer().getScheduler()
                .runTask(plugin, () -> {
                    if (throwable != null) {
                        plugin.getLogger().warning("查询经验失败: " + throwable.getMessage());
                        player.sendMessage(ChatColor.RED + "经验查询失败，请稍后再试。");
                        return;
                    }

                    player.sendMessage(ChatColor.GOLD + "你的当前经验: "
                            + ChatColor.YELLOW + experience);
                }));
    }

    private void queryLogs(Player player, int page) {
        plugin.getExperienceService().getExperienceLogs(player.getUniqueId(), page, pageSize).whenComplete((logs, throwable) -> plugin.getServer().getScheduler()
                .runTask(plugin, () -> {
                    if (throwable != null) {
                        Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                                ? throwable.getCause()
                                : throwable;
                        plugin.getLogger().warning("查询经验日志失败: " + cause.getMessage());
                        player.sendMessage(ChatColor.RED + "经验日志查询失败，请稍后再试。");
                        return;
                    }

                    if (logs.isEmpty()) {
                        player.sendMessage(ChatColor.YELLOW + "暂无经验日志。");
                        return;
                    }

                    player.sendMessage(ChatColor.GOLD + "经验日志 - 第 " + page + " 页");
                    for (ExperienceLogEntry log : logs) {
                        player.sendMessage(formatLogLine(log));
                    }
                }));
    }

    private String formatLogLine(ExperienceLogEntry log) {
        ChatColor signColor = log.changeAmount() >= 0 ? ChatColor.GREEN : ChatColor.RED;
        String outcome = log.outcome().name();
        long baseExperience = log.baseExperience();
        double multiple = log.multiple();
        String readableOutcome = switch (outcome) {
            case "WIN" -> "胜利";
            case "LOSE" -> "失败";
            default -> outcome;
        };

        return ChatColor.GRAY + "[" + readableOutcome + "] "
                + ChatColor.WHITE + "基础经验 "
                + ChatColor.AQUA + baseExperience
                + ChatColor.WHITE + " | 倍率 "
                + ChatColor.AQUA + MULTIPLE_FORMAT.format(multiple)
                + ChatColor.WHITE + " | 变动 "
                + signColor + (log.changeAmount() >= 0 ? "+" : "") + log.changeAmount();
    }

    private void resetAllExperience(Player player) {
        plugin.getExperienceService().resetAllExperience(defaultExperience)
                .whenComplete((count, throwable) -> plugin.getServer().getScheduler()
                        .runTask(plugin, () -> {
                            if (throwable != null) {
                                plugin.getLogger().warning("重置所有经验失败: " + throwable.getMessage());
                                player.sendMessage(ChatColor.RED + "经验重置失败，请稍后再试。");
                                return;
                            }
                            player.sendMessage(ChatColor.GREEN + "[DEV] 已将 " + count + " 名玩家的经验重置为 "
                                    + ChatColor.YELLOW + defaultExperience);
                        }));
    }

    private int parsePage(String[] args) {
        if (args.length < 2) {
            return 1;
        }

        try {
            return Math.max(1, Integer.parseInt(args[1]));
        } catch (NumberFormatException exception) {
            return 1;
        }
    }
}
