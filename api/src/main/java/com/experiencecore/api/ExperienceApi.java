package com.experiencecore.api;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 公开 API — 供第三方插件增减玩家经验。
 *
 * <p>所有方法均为异步（{@link CompletableFuture}），不会阻塞主线程。</p>
 */
public interface ExperienceApi {

    /**
     * 增加玩家经验，记录日志（outcome=WIN, source=API）。
     *
     * @param playerId   玩家 UUID（不可为 null）
     * @param playerName 玩家名（用于日志，可传空串）
     * @param amount     增加量（取绝对值）
     * @return 操作后玩家的最新经验值
     */
    CompletableFuture<Long> addExperience(UUID playerId, String playerName, long amount);

    /**
     * 减少玩家经验，记录日志（outcome=LOSE, source=API）。
     * 经验可降为负数，调用方如需保底请自行判断。
     *
     * @param playerId   玩家 UUID（不可为 null）
     * @param playerName 玩家名（用于日志，可传空串）
     * @param amount     减少量（取绝对值）
     * @return 操作后玩家的最新经验值
     */
    CompletableFuture<Long> removeExperience(UUID playerId, String playerName, long amount);
}
