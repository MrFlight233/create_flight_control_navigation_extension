# libs/ —— 本地编译依赖（不入库）

本工程用 `compileOnly fileTree(dir: 'libs', include: ['*.jar'])` 拿这些 jar，所以**它们不进仓库**
（体积大 + 再分发会牵连各自许可）。克隆后按下面的清单把文件放进 `libs/` 即可构建。

| 文件 | 用途 | 来源 |
|---|---|---|
| `create_flight_control.jar` | 飞控学（本模组硬依赖，导航配置卡 / 终端 / 变量系统的 API 都在里面） | CurseForge / Modrinth 搜 `create_flight_control`（neoforge 0.8.5，MC 1.21.1） |
| `simulated-neoforge-1.21.1-1.3.3.jar` | 模拟（导航台 `NavTableBlockEntity`、`NavigationTarget`） | [机械动力：航空学] bundled 包里的 `META-INF/jarjar/simulated-*.jar` |
| `aeronautics_bundled.jar` | 航空学 bundle（依赖声明里的一条硬依赖） | CurseForge / Modrinth 搜 `create-aeronautics-bundled` 1.3.3 |
| `create-1.21.1-6.0.10.jar` | Create 本体（`SmartBlockEntity` 等父类链，**缺它编译不过**） | Modrinth `create` 6.0.10 / maven.createmod.net |
| `ponder-neoforge-1.0.92+mc1.21.1.jar` | Ponder（`VirtualBlockEntity`，方块实体父类链上的下一环） | `https://maven.createmod.net/net/createmod/ponder/ponder-neoforge/` |
| `explorerscompass.jar` | 探险者指南针（可选，反射适配） | CurseForge / Modrinth（1.21.1-3.4.0-neoforge） |
| `naturescompass.jar` | 自然罗盘（可选，反射适配） | CurseForge / Modrinth（1.21.1-3.4.0-neoforge） |

`aero_reformation`（末影指南针）不需要 jar：那条链路全程反射，没装就自动跳过。

为什么必须 `compileOnly` 而不是 `implementation`：这些都是**别人的模组**，运行时由玩家自己装；
本模组只编译期引用，绝不打进自己的 jar。
