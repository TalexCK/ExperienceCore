package com.experiencecore.velocity.command;

import com.experiencecore.shared.ExperienceLogEntry;
import com.experiencecore.shared.ExperiencePlatformService;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * 处理玩家经验查询与日志分页查询。
 */
public final class ExperienceCommand implements SimpleCommand {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.SIMPLIFIED_CHINESE)
                    .withZone(ZoneId.systemDefault());

    private final ExperiencePlatformService experienceApi;
    private final int pageSize;
    private final boolean devMode;
    private final long defaultExperience;

    public ExperienceCommand(ExperiencePlatformService experienceApi, int pageSize, boolean devMode, long defaultExperience) {
        this.experienceApi = experienceApi;
        this.pageSize = Math.max(1, pageSize);
        this.devMode = devMode;
        this.defaultExperience = defaultExperience;
    }

    @Override
    public void execute(Invocation invocation) {
        if (!(invocation.source() instanceof Player player)) {
            invocation.source().sendMessage(Component.text("该命令只能由玩家执行。", NamedTextColor.RED));
            return;
        }

        String[] arguments = invocation.arguments();
        if (arguments.length == 0) {
            showBalance(player);
            return;
        }

        if ("log".equalsIgnoreCase(arguments[0])) {
            int page = parsePage(arguments);
            showLogs(player, page);
            return;
        }

        if ("reset".equalsIgnoreCase(arguments[0])) {
            if (!devMode) {
                player.sendMessage(Component.text("该命令仅在开发模式下可用。", NamedTextColor.RED));
                return;
            }
            resetAllExperience(player);
            return;
        }

        player.sendMessage(Component.text("用法: /ec [log <页码>]" + (devMode ? " | reset" : ""), NamedTextColor.YELLOW));
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        String[] arguments = invocation.arguments();
        if (arguments.length <= 1) {
            String input = arguments.length == 0 ? "" : arguments[0].toLowerCase(Locale.ROOT);
            List<String> suggestions = new java.util.ArrayList<>();
            if ("log".startsWith(input)) {
                suggestions.add("log");
            }
            if (devMode && "reset".startsWith(input)) {
                suggestions.add("reset");
            }

            return suggestions;
        }
        return List.of();
    }

    private void showBalance(Player player) {
        experienceApi.getExperience(player.getUniqueId()).whenComplete((experience, throwable) -> {
            if (throwable != null) {
                player.sendMessage(Component.text("读取经验失败，请联系管理员。", NamedTextColor.RED));
                return;
            }
            player.sendMessage(Component.text("当前经验: " + experience, NamedTextColor.GREEN));
        });
    }

    private void showLogs(Player player, int page) {
        experienceApi.getExperienceLogs(player.getUniqueId(), page, pageSize).whenComplete((logs, throwable) -> {
            if (throwable != null) {
                player.sendMessage(Component.text("读取经验记录失败，请联系管理员。", NamedTextColor.RED));
                return;
            }

            if (logs.isEmpty()) {
                player.sendMessage(Component.text("暂无经验记录。", NamedTextColor.YELLOW));
                return;
            }

            player.sendMessage(Component.text("经验记录 第 " + page + " 页", NamedTextColor.GOLD));
            for (ExperienceLogEntry entry : logs) {
                player.sendMessage(formatEntry(entry));
            }
        });
    }

    private Component formatEntry(ExperienceLogEntry entry) {
        String line = String.format(
                Locale.ROOT,
                "[%s] %s %+d | base=%d | multiple=%s",
                TIME_FORMATTER.format(entry.createdAt()),
                entry.outcome(),
                entry.changeAmount(),
                entry.baseExperience(),
                entry.multiple()
        );
        return Component.text(line, entry.changeAmount() >= 0 ? NamedTextColor.GREEN : NamedTextColor.RED);
    }

    private void resetAllExperience(Player player) {
        experienceApi.resetAllExperience(defaultExperience)
                .whenComplete((count, throwable) -> {
                    if (throwable != null) {
                        player.sendMessage(Component.text("经验重置失败，请联系管理员。", NamedTextColor.RED));
                        return;
                    }
                    player.sendMessage(Component.text("[DEV] 已将 " + count + " 名玩家的经验重置为 " + defaultExperience, NamedTextColor.GREEN));
                });
    }

    private int parsePage(String[] arguments) {
        if (arguments.length < 2) {
            return 1;
        }
        try {
            return Math.max(1, Integer.parseInt(arguments[1]));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }
}
