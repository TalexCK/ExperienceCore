package com.experiencecore.shared;

import com.experiencecore.api.ExperienceApi;

import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ExperiencePlatformService implements ExperienceApi, AutoCloseable {

    private static final int DEFAULT_LOG_PAGE_SIZE = 10;

    private final MySqlExperienceRepository repository;
    private final PlayerNameResolver playerNameResolver;
    private final PlatformLogger logger;
    private final ExecutorService executorService;

    public ExperiencePlatformService(
            StorageSettings settings,
            PlayerNameResolver playerNameResolver,
            PlatformLogger logger
    ) {
        this.repository = new MySqlExperienceRepository(settings, logger);
        this.playerNameResolver = Objects.requireNonNull(playerNameResolver, "playerNameResolver");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.executorService = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "experiencecore-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    public CompletableFuture<Void> initialize() {
        return CompletableFuture.runAsync(() -> {
            try {
                repository.initialize();
                logger.info("MySQL 表初始化完成");
            } catch (SQLException exception) {
                throw new RuntimeException("初始化 MySQL 失败", exception);
            }
        }, executorService);
    }

    @Override
    public CompletableFuture<Long> addExperience(UUID playerId, String playerName, long amount) {
        return applySingleChange(playerId, playerName, Math.abs(amount), Math.abs(amount), 1.0D, ExperienceOutcome.WIN, "API");
    }

    @Override
    public CompletableFuture<Long> removeExperience(UUID playerId, String playerName, long amount) {
        return applySingleChange(playerId, playerName, -Math.abs(amount), Math.abs(amount), 1.0D, ExperienceOutcome.LOSE, "API");
    }

    public CompletableFuture<Long> getExperience(UUID playerId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return repository.getExperience(playerId);
            } catch (SQLException exception) {
                throw new RuntimeException("查询经验失败", exception);
            }
        }, executorService);
    }

    public CompletableFuture<Long> resetExperience(UUID playerId, String playerName, long targetExperience) {
        if (playerId == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("playerId 不能为空"));
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                return repository.resetPlayer(playerId, playerName == null ? "" : playerName, targetExperience);
            } catch (SQLException exception) {
                throw new RuntimeException("重置经验失败", exception);
            }
        }, executorService);
    }

    public CompletableFuture<Void> initializePlayer(UUID playerId, String playerName, long defaultExperience) {
        if (playerId == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("playerId 不能为空"));
        }
        return CompletableFuture.runAsync(() -> {
            try {
                repository.initializePlayer(playerId, playerName == null ? "" : playerName, defaultExperience);
            } catch (SQLException exception) {
                throw new RuntimeException("初始化玩家失败", exception);
            }
        }, executorService);
    }

    public CompletableFuture<Integer> resetAllExperience(long targetExperience) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return repository.resetAllPlayers(targetExperience);
            } catch (SQLException exception) {
                throw new RuntimeException("重置所有玩家经验失败", exception);
            }
        }, executorService);
    }

    public CompletableFuture<List<ExperienceLogEntry>> getExperienceLogs(UUID playerId, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safePageSize = pageSize <= 0 ? DEFAULT_LOG_PAGE_SIZE : Math.min(pageSize, 50);
        int offset = (safePage - 1) * safePageSize;
        return CompletableFuture.supplyAsync(() -> {
            try {
                return repository.getLogs(playerId, offset, safePageSize);
            } catch (SQLException exception) {
                throw new RuntimeException("查询经验日志失败", exception);
            }
        }, executorService);
    }

    public CompletableFuture<GameSettlementResult> agame(
            List<UUID> winList,
            List<UUID> loseList,
            long baseExperience,
            double multiple
    ) {
        List<UUID> winners = List.copyOf(new LinkedHashSet<>(winList));
        List<UUID> losers = List.copyOf(new LinkedHashSet<>(loseList));
        if (winners.isEmpty()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("winlist 不能为空"));
        }

        for (UUID winner : winners) {
            if (losers.contains(winner)) {
                return CompletableFuture.failedFuture(new IllegalArgumentException("同一玩家不能同时出现在 winlist 和 loselist"));
            }
        }

        int totalPlayers = winners.size() + losers.size();
        long delta = ExperienceMath.calculateGameDelta(baseExperience, multiple, totalPlayers, winners.size());

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<UUID, String> nameMapping = playerNameResolver.resolve(combine(winners, losers));
                Map<UUID, Long> balances = new LinkedHashMap<>();

                for (UUID winner : winners) {
                    long updated = repository.applyChange(
                            winner,
                            nameMapping.getOrDefault(winner, ""),
                            delta,
                            baseExperience,
                            multiple,
                            ExperienceOutcome.WIN,
                            "AGAME"
                    );
                    balances.put(winner, updated);
                }

                for (UUID loser : losers) {
                    long updated = repository.applyChange(
                            loser,
                            nameMapping.getOrDefault(loser, ""),
                            -delta,
                            baseExperience,
                            multiple,
                            ExperienceOutcome.LOSE,
                            "AGAME"
                    );
                    balances.put(loser, updated);
                }

                return new GameSettlementResult(delta, totalPlayers, winners.size(), winners, losers, balances);
            } catch (SQLException exception) {
                throw new RuntimeException("agame 结算失败", exception);
            }
        }, executorService);
    }

    @Override
    public void close() {
        executorService.shutdownNow();
    }

    private CompletableFuture<Long> applySingleChange(
            UUID playerId,
            String playerName,
            long changeAmount,
            long baseExperience,
            double multiple,
            ExperienceOutcome outcome,
            String source
    ) {
        if (playerId == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("playerId 不能为空"));
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                return repository.applyChange(
                        playerId,
                        playerName,
                        changeAmount,
                        baseExperience,
                        multiple,
                        outcome,
                        source
                );
            } catch (SQLException exception) {
                throw new RuntimeException("更新经验失败", exception);
            }
        }, executorService);
    }

    private Collection<UUID> combine(List<UUID> winners, List<UUID> losers) {
        LinkedHashSet<UUID> playerIds = new LinkedHashSet<>(winners);
        playerIds.addAll(losers);
        return playerIds;
    }
}
