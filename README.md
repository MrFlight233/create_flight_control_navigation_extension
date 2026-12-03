# 飞控学导航拓展（Create Flight Control Navigation Extension）

让《机械动力：飞控学》的**导航配置生成器**能直接从指南针、地图和**导航台**读取坐标：
一个 jar，两套功能，客户端与专用服务端都要装。

- modid：`create_flight_control_navigation_extension`
- 目标：Minecraft 1.21.1 / NeoForge 21.1.268（官方映射，Java 21）
- 产物：`build/libs/create_flight_control_navigation_extension-0.1.0.jar`
- 授权：GPL-3.0-only（与飞控学一致）

## 一、两套功能

### 1. 导航物品快照（纯客户端）

导航配置生成器主面板「路径点」那一行右侧多出一个**导航物品**按钮。点开是一个同屏弹窗：

- 弹窗左侧是幽灵格：从**弹窗自带的只读背包**（3 行 + 快捷栏）里点选物品，或按住左键拖进格子，
  物品**始终留在你的背包里**（不走容器点击，拿不走也复制不了）；
- 右侧信息卡显示：类型（来源种类）、物品名、坐标 X·Y·Z、维度、**有无真实高度**、来源；
- 点「应用」才把坐标写进**当前路径点**，点「移除」只清格子；
- 认得出但还没有目标（比如指南针还没开始搜索）会明说，认不出的物品直接显示"不支持这个物品"。

| 导航源 | 读什么 | 有真实高度？ |
| --- | --- | --- |
| 探险家指南针 | `ExplorersCompass` 的 `COMPASS_STATE_COMPONENT` / `FOUND_X/Z_COMPONENT` | 否 |
| 自然罗盘 | `NaturesCompassItem#getState` + `getFoundBiomeX/Z` | 否 |
| 磁石指南针 | 原版 `COMPASS` + `LODESTONE_TRACKER` | 是 |
| 追溯指南针 | 玩家 `LastDeathLocation` | 是 |
| 原版指南针 | 世界出生点 | 是 |
| 地图 | `MapItemSavedData#getBanners()`（只认**旗帜标点**） | 是 |
| 末影指南针（`aero_reformation`，反射读，可选） | `EnderCompassData.target()` 的 `GlobalPos` | 是（+0.5 对齐方块中心） |

写入规则是**按轴**的：有真实 Y 的源 → X/Y/Z 全写、并清掉三轴变量；没有真实 Y 的源 →
只写 X/Z、只清 X/Z，Y 值与 Y 变量保持玩家原样。不消耗物品、不发包、不写 NBT。

### 2. 导航台实时绑定（服务端权威）

用飞控学的**工具枪**右键导航台 → 再右键导航配置生成器：生成器的 fcmap 源被换成"这台导航台"，
并且工具枪拿在手里时会像选中火控显示器一样给导航台描一个青色线框。
之后路径点的变量下拉框里出现 `navtable.x` / `navtable.z`，采样值来自
`NavTableBlockEntity#getTargetPosition(true)`（与 X/Z 同源的 Y 才是真实高度）。

- 三处 Mixin 绕开飞控学"只认火控显示器"的硬编码：
  `FcMapToolGunBinding#use`（自己构造 `FcMapSource`）、
  `FireControlMapCompat#isAvailable`（只对带本模组版本位标记的源返回 true）、
  `NavigationTerminalBlockEntity#resolveRouteInputs`（拦 `NavigationFcMapRouteResolver.resolve` 的调用）。
- **设定高度**：X 或 Z 选中 `navtable.*` 时，原生 Y 变量下拉会被整个换成数字输入框（占同一格位置），
  该值按路径点存在 `CUSTOM_DATA` 的兄弟键 `fc_nav_ext:base_y` 里，不碰 `create_flight_control:*` 自己的子键。
  导航源没有真实高度时它就是基准；**没填就不允许应用**（提示第几个点缺），绝不拿 0 当基准撞地。
- 阻塞语义与上游一致：找不到目标 / 区块未加载 / 导航台已被搬走，都抛 `IllegalStateException`，
  终端显示原因（`navtable_no_target` 等）并停下，而不是拿旧坐标乱飞。

## 二、决策记录（M1–M5）

| 项 | 选择 | 落地方式 |
| --- | --- | --- |
| M1 导航源范围 | 七类全上 | `nav/` 下七个解析器 + 反射式末影指南针 |
| M2 设定高度粒度 | 按路径点存 + 未填阻塞 Apply | `NavBaseYStore` 存 `{v:1,p:[...]}`；`isDraftValid` 返 false 并提示第几点 |
| M3 地图源 | 只认旗帜标点 | `VanillaSources.BannerMap` 只读 `getBanners()`，装饰点不再处理 |
| M4 无有效目标 | 阻塞（不继续导航） | sampler 抛 `IllegalStateException("navtable_no_target")`，沿用上游同语义 |
| M5 末影指南针 Y | 幽灵格侧 +0.5 对齐方块中心 | `AeroEnderCompassSource` 返回 `y+0.5` |

## 三、构建

需要 **JDK 21**（`JAVA_HOME` 指向它，或在 `gradle.properties` 里取消 `org.gradle.java.home` 那行注释），
以及把编译期依赖放进 `libs/`（清单与下载来源见 [`libs/README.md`](libs/README.md)）：

```bash
gradlew.bat build        # 产出 build/libs/create_flight_control_navigation_extension-0.1.0.jar
gradlew.bat test         # 12 个单元测试（NBT 读写、旧存档兼容、sourceId 确定性）
gradlew.bat runClient    # 起开发客户端（需要 run/mods 里放好运行时依赖）
```

编译期依赖全部走 `libs/*.jar`（Create 6.0.10、飞控学 0.8.5、航空气械 simulated 1.3.3、
aeronautics_bundled 1.3.3、Ponder 1.0.92、两个罗盘），**不 shade、不打包进产物**。

## 四、已知限制

1. **飞行器上的导航台可用**：子空间飞行器上的方块实体仍然挂在同一个 `ServerLevel` 上，
   `level.getBlockEntity(source.position())` 地面和空中都能取到 —— 飞控学自己取火控显示器
   （`FireControlMapCompat.resolve`）就是这个取法。本模组还按上游同款规则比对 `structureId`：
   导航台被拆走或换到另一台飞行器上时，终端按 M4 语义**阻塞**（`navtable_structure_changed`，
   原因会显示在终端上），不会拿旧坐标乱飞。
2. 设定高度输入框与原生 Y 变量下拉是"同一格的两个状态"，靠 `setVisible(false)` + 移到屏幕外实现；
   原生屏幕是手动绘制这些控件的，所以额外铺了一层不透明底板，避免透出。
3. 混入目标类在开机时 `Class.forName` 预加载一次，对不上会打
   `混入目标 … 加载失败（相关功能可能不生效）`，便于快速定位版本变化。
4. 地图只认旗帜；多标点"谁近选谁"没有迟滞（与飞控学原生一致）。
5. 终端每 tick 会重算整条航线（上游行为），本模组没有额外加缓存。
6. 末影指南针走反射：`aero_reformation` 更新后若字段改名，只会在日志里 warn 一次并退回"不识别"。

## 五、验证状态

- 构建：`gradlew build` 通过（JDK 21，产物见 `build/libs/`）
- 单元测试：12 个全部通过（`NavTableUtilTest` 6 + `NavBaseYStoreTest` 6）
- 真机：开发客户端可加载，混入目标类开机自检零报错
- 详细记录见 [`docs/VERIFY.md`](docs/VERIFY.md)（每次真机验证后更新）

## 六、目录结构

```
.
├─ build.gradle / settings.gradle / gradle.properties   # 构建配置
├─ gradle/wrapper/ + gradlew(.bat)                      # Gradle 包装器
├─ libs/                                                # 编译期依赖 jar（不入库，清单见 libs/README.md）
├─ src/main/java/…                                      # 模组源码（18 个普通类 + 11 个 Mixin）
├─ src/main/resources/…                                 # mods.toml / mixins.json / 语言文件
├─ src/test/java/…                                      # 单元测试
├─ docs/                                                # 设计文档、会诊记录、验证记录（索引见 docs/README.md）
├─ scripts/                                             # 本地辅助脚本（如起专用服务端）
├─ LICENSE / README.md / CHANGELOG.md                   # 授权、说明、变更日志
└─ run/                                                 # 开发客户端运行目录（不入库）
```
