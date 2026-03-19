# ExperienceCore

一个同时支持 Paper 1.21+ 与 Velocity 的经验插件。

## 功能

- 玩家默认经验为 `0`
- 提供通用 API 给其他插件增减经验
- 提供 `agame(winlist, loselist, baseexperience, multiple)` 结算能力
- 所有经验变动都会写入 MySQL 日志
- 玩家可通过命令查询当前经验与经验日志
- Paper 侧提供 PlaceholderAPI 支持

## 模块

- `shared`: 公共 API、结算逻辑、MySQL 持久化
- `paper`: Paper 插件实现
- `velocity`: Velocity 插件实现

## 命令

- `/experience`
- `/experience log`
- `/experience log <page>`
- 别名: `/exp`

## PlaceholderAPI

Paper 安装 PlaceholderAPI 后可使用:

- `%experiencecore_experience%`

## 配置

Paper 与 Velocity 首次启动都会自动生成 `config.properties`:

```properties
mysql.host=127.0.0.1
mysql.port=3306
mysql.database=experiencecore
mysql.username=root
mysql.password=password
mysql.use-ssl=false
mysql.table-prefix=ec_
command.log-page-size=10
```

## API 示例

### Paper

```java
ExperienceApi api = Bukkit.getServicesManager()
        .load(ExperienceApi.class);

api.addExperience(player.getUniqueId(), player.getName(), 50L);
api.removeExperience(player.getUniqueId(), player.getName(), 10L);
api.getExperience(player.getUniqueId()).thenAccept(System.out::println);
api.agame(winners, losers, 20L, 1.5D);
```

### Velocity

```java
ExperienceVelocityPlugin plugin = (ExperienceVelocityPlugin) server.getPluginManager()
        .getPlugin("experiencecore")
        .flatMap(container -> container.getInstance().map(ExperienceVelocityPlugin.class::cast))
        .orElseThrow();

ExperienceApi api = plugin.getExperienceApi();
api.addExperience(player.getUniqueId(), player.getUsername(), 50L);
```

## agame 规则

单个赢家获得的经验为:

```text
baseexperience * player_number * multiple / winner_number
```

- `player_number = winlist.size() + loselist.size()`
- `winner_number = winlist.size()`
- 结果按 `Math.round(...)` 四舍五入到整数
- `winlist` 玩家增加经验
- `loselist` 玩家扣除相同经验

## 构建

```bash
mvn test
mvn package -DskipTests
```

产物位置:

- `paper/target/paper-1.0.0-SNAPSHOT.jar`
- `velocity/target/velocity-1.0.0-SNAPSHOT.jar`
