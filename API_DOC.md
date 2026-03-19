# ExperienceCore API 文档

面向第三方插件作者的集成指南。

---

## 概述

ExperienceCore 提供统一的玩家经验系统，支持 Paper（Bukkit）和 Velocity 两个平台。所有 API 操作均为**异步**（`CompletableFuture`），不会阻塞主线程。

公开 API 仅暴露两个方法：**增加经验** 和 **减少经验**。

- **接口**: `com.experiencecore.api.ExperienceApi`
- **API Jar**: `experiencecore-api.jar`（编译时依赖，运行时由插件提供）

---

## API 接口

```java
package com.experiencecore.api;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface ExperienceApi {

    CompletableFuture<Long> addExperience(UUID playerId, String playerName, long amount);

    CompletableFuture<Long> removeExperience(UUID playerId, String playerName, long amount);
}
```

---

## 方法详解

### `addExperience`

```java
CompletableFuture<Long> addExperience(UUID playerId, String playerName, long amount)
```

| 参数 | 类型 | 说明 |
|---|---|---|
| `playerId` | `UUID` | 玩家唯一 ID（不可为 null） |
| `playerName` | `String` | 玩家名（用于日志，可传空串） |
| `amount` | `long` | 增加的经验量（取绝对值） |

**返回**: 操作后玩家的最新经验值。

**日志记录**: 记录到 `ec_experience_logs`，`source=API`，`outcome=WIN`。

```java
api.addExperience(player.getUniqueId(), player.getName(), 100L)
   .whenComplete((newBalance, ex) -> {
       if (ex != null) { /* 处理错误 */ return; }
       player.sendMessage("经验增加！当前经验: " + newBalance);
   });
```

---

### `removeExperience`

```java
CompletableFuture<Long> removeExperience(UUID playerId, String playerName, long amount)
```

与 `addExperience` 相同，但经验为负变动。经验可降为负数（无下限保护）。

**日志记录**: `source=API`，`outcome=LOSE`。

```java
api.removeExperience(player.getUniqueId(), player.getName(), 50L)
   .whenComplete((newBalance, ex) -> {
       if (ex != null) { /* 处理错误 */ return; }
       player.sendMessage("经验减少！当前经验: " + newBalance);
   });
```

---

## Paper 平台集成

### 1. 依赖声明（plugin.yml）

```yaml
depend:
  - ExperienceCore
# 或软依赖（可选集成）
softdepend:
  - ExperienceCore
```

### 2. 获取 API 实例

```java
import com.experiencecore.api.ExperienceApi;
import org.bukkit.Bukkit;

ExperienceApi api = Bukkit.getServicesManager().load(ExperienceApi.class);
if (api == null) {
    // ExperienceCore 未加载
}
```

### 3. PlaceholderAPI 占位符

若服务器同时安装了 PlaceholderAPI，可直接使用：

```
%experiencecore_experience%
```

返回玩家当前经验值（字符串形式）。

---

## Velocity 平台集成

```java
import com.experiencecore.api.ExperienceApi;
import com.experiencecore.velocity.ExperienceVelocityPlugin;
import com.velocitypowered.api.plugin.PluginContainer;

Optional<PluginContainer> container = server.getPluginManager().getPlugin("experiencecore");
ExperienceApi api = container
    .flatMap(PluginContainer::getInstance)
    .filter(o -> o instanceof ExperienceVelocityPlugin)
    .map(o -> ((ExperienceVelocityPlugin) o).getExperienceService())
    .orElse(null);
```

---

## 编译时依赖

将 `experiencecore-api.jar` 放入项目并以 `provided` 作用域引入（运行时由 ExperienceCore 插件提供）。

**Maven**:
```xml
<dependency>
    <groupId>com.experiencecore</groupId>
    <artifactId>experiencecore-api</artifactId>
    <version>1.0.0</version>
    <scope>provided</scope>
</dependency>
```

