# 导航源适配 Mod 实施计划

> 目标：为《机械动力：飞控学》的导航配置生成器增加一个「通用导航源输入格」，支持把探险家指南针、自然罗盘、原版指南针、磁石指南针、追溯指南针、带旗帜标点的地图等物品中的坐标，一次性抄入当前路径点的 X/Y/Z 输入框。
>
> 版本基线：Minecraft 1.21.1 / NeoForge，飞控学 `create_flight_control-neoforge-0.8.5`，探险家指南针 `ExplorersCompass-1.21.1-3.4.0-neoforge`，自然罗盘 `NaturesCompass-1.21.1-3.4.0-neoforge`。
>
> 状态：**方案已定稿，尚未创建工程代码**。

---

## 1. 调研结论

### 1.1 飞控学本身有没有类似功能？——没有

已对飞控学 0.8.5 的全部 870 个反编译类做了穷举检查，结论如下：

- 源码中**不存在** compass / lodestone / recovery / banner 等物品读取逻辑。
- 生成器菜单 `NavigationProfileBuilderMenu` 只有 **2 个 AFN 频率物品槽**，其余全是文本框和按钮，没有任何「导入坐标」按钮。
- 导航终端右键只打开菜单，不处理物品。
- 机械臂交互点 `NavigationProfileArmInteractionPointType` 仅用于配置卡在方块间取放。
- Xaero 地图集成只做路径**渲染**，不能在地图上点击设目标。
- 鼠标飞行目标是屏幕瞄准圆，属于手动操控，与导航配置无关。

飞控学现有的坐标输入只有四类：

| 来源 | 形式 | 说明 |
|---|---|---|
| 字面 XYZ | 手填输入框 | 静态数值，本方案要自动化的就是这一步 |
| `self` / `self_static` | 坐标变量 | 机体实时 / 进入路径时锁定的质心坐标 |
| `fcmap.x` / `fcmap.z` | 坐标变量 | 火控模组「连接显示器」方块上的手动标点，需工具枪绑定，运行时动态采样 |
| AFN 变量 | 坐标变量 | 外部频段广播 |

最接近的 `fcmap` 是**方块引用 + 动态变量**，与「物品一次性填表」是完全不同的东西。因此本方案是在**填补空白**，不是重复造轮子。

### 1.2 关键 API 已核实

| 目标 | 核实结果 |
|---|---|
| `NavigationProfileBuilderScreen` | client-only，构造签名 `(NavigationProfileBuilderMenu, Inventory, Component)` |
| 坐标输入框 | `xBox(24,113,73)` / `yBox(118,113,73)` / `zBox(212,113,82)`，均为 `EditBox` |
| 草稿写入口 | `private void setCurrentPathValue(Consumer<UiPathDraft>)`，内部调用 `onDraftEdited()` 刷新 Apply 状态 |
| 草稿结构 | `UiPathDraft` 是 `private static final` 内部类，`x/y/z` 为**格式化字符串**（非 double），另有 `xReference/yReference/zReference` |
| 界面事件 | `mouseClicked(double,double,int)` 内含 `adaptiveMouseX/Y` 缩放换算；`render(GuiGraphics,...)` 为绘制入口 |
| 探险家指南针 | `getState()`、`getFoundStructureX()`、`getFoundStructureZ()` 均为 public；`FOUND_X/FOUND_Z/COMPASS_STATE` 是 `networkSynchronized` 数据组件 |
| 自然罗盘 | `getState()`、`getFoundBiomeX()`、`getFoundBiomeZ()`；组件同样是 `networkSynchronized` |

---

## 2. 硬约束（不可突破）

1. **不依赖 `create_afn`**：不在 `mods.toml` 声明，不编译引用任何 `com.createafn.*`。
2. **不与 AFN 冲突**：禁止调用或覆盖 `PlatformHooks` 的任何 `setAfn*` 钩子，禁止引用 `ace.flight.compat.afn.*`，禁止改 `AfnChannel` 编解码。
3. **不改 sealed 接口**：不动 `CoordinateVariableReference` 的 `permits`，不新增变量类型。
4. **不改终端、不改编解码**：不碰 `NavigationTerminalBlockEntity`、不碰 `NavigationProfileCodec`。
5. **纯客户端表单辅助**：不新增真实容器槽、不发网络包、不写 NBT、不消耗物品。

因此实现面收敛为 **client-only mixin × 2**。

---

## 3. 需求规格（逐条对应）

| # | 需求 | 实现映射 |
|---|---|---|
| 1 | 打开导航配置生成器 | 不变 |
| 2 | 坐标输入行下方那行旁边加物品格，仅标记不消耗 | 客户端幽灵格，画在 zBox 右侧 `x≈305,y≈113` |
| 3 | 指南针有目标时自动写 X/Z（有 Y 则写 Y） | 放入瞬间解析 `NavigationFix`，写入草稿 + 输入框 |
| 4 | 无目标则不写入 | 解析返回空 `NavigationFix`，只标记、给提示 |
| 5 | 只写标记那一下，之后可自由改 | 一次性写入；无持续 tick、无回写监听；按轴清理变量——写入 X/Z 时只清 X/Z 变量，无 Y 时 Y 的偏移量与变量都不动（§7.1.1） |
| 6 | 关页即清空标记 | 标记存 Screen 实例字段，Screen 销毁即消失 |
| 7 | 支持六类导航物品 | `NavigationSource` 解析器注册表 |
| 8 | 带 Y 的数据要填 Y | `NavigationFix.hasY` 控制是否覆盖 yBox |
| 9 | 维度不同不换算，照填 + 提示 | 维度仅用于 `Component` 提示，不参与坐标计算 |

---

## 4. 整体架构

```
放入物品（幽灵格左键）
        │
        ▼
NavigationSourceRegistry.resolve(stack, player, level)
        │  按顺序尝试每个解析器，第一个 accepts() 命中者产出
        ▼
NavigationFix { x, y, hasY, dimension, label, kind }
        │
        ├─ hasY == true  → 写 xBox / yBox / zBox，并把 X/Y/Z 三轴变量选择器清为 0
        └─ hasY == false → 只写 xBox / zBox 并把 X/Z 两轴变量清为 0；yBox 与 Y 变量都不动
        │
        ▼
setCurrentPathValue(...) → onDraftEdited() → Apply 按钮可用
        │
        ▼
玩家点 Apply → 走飞控学原有保存流程（完全复用）
```

全程不跨网络、不落盘、不进真实容器。

---

## 5. 统一数据模型

```java
public record NavigationFix(
    double x,
    double y,
    boolean hasY,                    // false 时不得覆盖 yBox
    @Nullable ResourceLocation dimension,
    String label,                    // 界面显示来源，如「探险家指南针」
    SourceKind kind
) {}

public enum SourceKind {
    STRUCTURE, BIOME, SPAWN, LODESTONE, DEATH, MAP_BANNER
}
```

写入规则（**按轴独立**，偏移量与变量同步处理）：

- X/Z **必写**：写 xBox/zBox 的偏移量，并清空 X/Z 两轴的第二行变量选择器为 `0`。
- Y **仅当 `hasY == true`** 才写：此时写 yBox 偏移量并清空 Y 轴变量；`hasY == false` 时 **yBox 偏移量和 Y 轴变量都不动**。
- 变量清理严格跟随"本轴是否写入"：**只清写入了偏移量的轴**，未写入的轴（无 Y 时的 Y）连变量一并保留，避免误伤玩家原有设置。
- 维度**只做提示**：同维度显示一行普通标签；不同维度显示警示色标签「维度：xxx（与当前维度不同，仅填入坐标）」，**不换算、不改配置维度**，飞控学原有 `WRONG_DIMENSION` 校验照常生效。

---

## 6. 六类导航源解析器规格

接口签名：

```java
public interface NavigationSource {
    boolean accepts(ItemStack stack);
    @Nullable NavigationFix resolve(ItemStack stack, Player player, Level level);
}
```

注册表按以下顺序尝试（先具体后泛化，避免原版指南针规则误吃其他指南针）：

| 顺序 | 导航源 | `accepts` 判定 | 坐标来源 | X/Z | Y | 维度 |
|---|---|---|---|---|---|---|
| 1 | 探险家指南针 | 物品为 `ExplorersCompass` 注册物 | `getState()==FOUND` → `getFoundStructureX/Z()` | ✅ | ❌ | — |
| 2 | 自然罗盘 | 物品为 `NaturesCompass` 注册物 | `getState()==FOUND` → `getFoundBiomeX/Z()` | ✅ | ❌ | — |
| 3 | 磁石指南针 | `stack.is(Items.COMPASS)` 且含 `LODESTONE_TRACKER` | `GlobalPos.pos()` | ✅ | ✅ | ✅ |
| 4 | 追溯指南针 | `stack.is(Items.RECOVERY_COMPASS)` | 玩家 `LastDeathLocation`（**非物品组件**）的 `GlobalPos.pos()` | ✅ | ✅ | ✅ |
| 5 | 原版指南针 | `stack.is(Items.COMPASS)` 且无磁石组件 | `level.getSharedSpawnPos()` | ✅ | ✅ | 当前维度 |
| 6 | 旗帜地图 | `stack.is(Items.MAP)` 且含 `MAP_ID` | `ClientLevel.getMapData(id)` → decorations 中 `BANNER` 标记 | ✅ | ❌ | 见下 |

### 6.1 需要特别处理的两类

**追溯指南针（Recovery Compass）**：原版物品本身**不存坐标**，读的是玩家实体上的 `LastDeathLocation`（`GlobalPos`，含 X/Y/Z + 维度）。若实测客户端实体数据未同步该字段，仅为这一处补一个极小的服务端 payload 把死亡点发给客户端——其余五类仍纯客户端读取。

**旗帜地图**：装饰物 `getX()/getY()` 是 0–127 的地图坐标，换算：

```
worldX = centerX + (decoX - 64) * (1 << scale)
worldZ = centerZ + (decoY - 64) * (1 << scale)
```

精度受地图缩放限制。原版 `MapData` 通常不携带维度字段，按当前维度处理；若来源模组附带维度信息则读取并用于提示。

### 6.2 无目标时的行为

- 探险家指南针 / 自然罗盘：`SEARCHING` 或 `NOT_FOUND` → 返回 `null`，只标记、不写入、显示「尚未找到目标」。
- 追溯指南针：玩家无死亡记录 → 同上。
- 旗帜地图：无 BANNER 装饰 → 同上。

---

## 7. UI 交互实现

### 7.1 幽灵格布局（最终位置推荐）

**推荐位置：`x≈305, y≈113`，紧贴 Z 输入框右缘——这是不改飞控学任何现有控件的最优落点。** 依据实际渲染坐标：

- 第一行输入框：X `26..97`、Y `120..191`、Z `214..294`，y `114..132`（`createNumberBox` 内部 `+2/+1` 后）。
- 第二行变量选择器：y `144..164`（`this.topPos + 144`）。
- 分隔线在 `x≈304`，右侧是"可用变量"列表。**幽灵格放 `x=305, y=113`（18px）恰好在分隔线右侧、变量列表第一个条目的上方空白区**，与输入框同一水平线，语义上"贴着坐标行"，视觉上不遮挡任何现有控件。

为什么不放别处：
- 放变量行右侧同一位置 → 与 `< 0 >` 选择器视觉拥挤，且该行是"变量"语义，物品格放这里会误导玩家以为它是变量。
- 放输入行内部（如替换某个框）→ 要改飞控学控件布局，违反硬约束。
- 放界面顶部/底部 → 离坐标行太远，操作关联弱。

实现细节：
- 绘制 `GuiGraphics.renderItem(stack, 305, 113)` + 边框，`renderLabels` 之后画、置顶；若实测与变量列表重叠 1–3px，用 `graphics.fill` 画一个不透明底再 renderItem，或把列表整体右移 20px。
- Tooltip 写明：「仅标记，不消耗；关闭页面即清空」。
- 点击命中区用 `adaptiveMouseX/Y` 换算后的逻辑坐标，命中框取 `x 303..325, y 111..135`（比绘制格略大，便于点击）。

### 7.1.1 放入导航物品时是否自动清空第二行变量 —— 推荐：是，且按轴独立

**结论：放入并成功写入时，只把"实际写入了偏移量的那些轴"的第二行变量选择器重置为 `0`。** 哪根轴没写偏移量，它那根轴的变量选择器也保持原样。理由与实现：

- 理由：公式是 `最终坐标 = 第一行偏移量 + 第二行变量`。幽灵格写入的是**绝对坐标**，若被写入的轴第二行残留变量（如 `self.x` 或 `fcmap.x`），最终会变成"绝对坐标 + 变量"，与玩家预期不符——这正是上一轮"叠加翻倍"风险的现实场景。清掉被写入轴的变量，能让这些轴的语义保持纯粹："我放进去，坐标就是这里"。
- **按轴独立**（本次调整的关键）：
  - `hasY == true`（磁石指南针 / 追溯 / 原版出生点 / 地图旗帜）：写 X/Y/Z 偏移量，**同时清 X/Y/Z 三轴变量**。
  - `hasY == false`（探险家指南针 / 自然罗盘 / 地图装饰）：只写 X/Z 偏移量，**只清 X/Z 两轴变量**；**Y 轴偏移量和 Y 轴变量都不动**，玩家原来在 Y 轴选的变量（如巡航高度相关）原样保留。
  - 这样"没读到 Y 就不动 Y"贯彻到底：偏移量不动、变量也不动，彻底避免误伤。
- 实现：一次 `setCurrentPathValue` 调用里同时做两件事——写 `path.x/y/z` 偏移量字符串，并对**被写入的轴**把 `path.xReference/yReference/zReference` 设为 `Optional.empty()`；再对**被写入的轴**调用 `refreshCoordinateVariableInput(...)` 刷新下拉显示为 `0`。这些字段都是 `UiPathDraft` 的既有字段（源码第 1608–1610 行），访问器 mixin 一并暴露 setter 即可。
- 边界：若放入的是**无目标**物品（解析返回空），第一行不写、第二行也不动——清理属于"写入成功"的一部分，不应在无写入时发生。
- 玩家已设置的变量可能被清掉（仅限被写入的轴）：这是有意的取舍。tooltip 补一句「放入导航物品会清空被写入坐标轴的变量选择」，避免玩家困惑；玩家仍可在放入后重新选变量（那时是"绝对坐标 + 变量"的主动微调，符合飞控学语义）。

### 7.2 点击行为

拦截 `mouseClicked`，先做幽灵格命中判断（用 `adaptiveMouseX/Y` 后的逻辑坐标）：

- **左键**：读取 `menu.getCarried()`：
  - 若 `NavigationSourceRegistry` 能解析 → 复制一份存入 `compassMarker` 字段，并执行一次性写入。
  - 若不能解析 → 不标记，提示「不支持的导航物品」。
  - **消费点击但不清空手中物品**（标记语义）。
- **右键**：清空 `compassMarker`。
- 未命中则原样 `super.mouseClicked(...)`。

### 7.3 写入实现的技术难点与对策

`UiPathDraft` 是 private 内部类，`x/y/z` 是私有字符串字段，Screen mixin 编译期无法直接引用其类型。推荐做法：

1. 给 `UiPathDraft` 写独立 mixin（`@Mixin(targets = "...$UiPathDraft")`），暴露三个 public 方法 `compass$setX/setY/setZ`。
2. 在 Screen mixin 中用 raw `Consumer`（泛型擦除后 JVM 签名即 `Consumer`）shadow `setCurrentPathValue`，回调里把参数转成访问器接口调用 setter。
3. 同时 `xBox.setValue(...)` / `yBox.setValue(...)` / `zBox.setValue(...)` 刷新显示。
4. 数值用 `UiPathDraft.format(double)` 的等效逻辑转字符串，避免格式不一致。

备选方案（更简单但略脆弱）：只 `setValue()` 三个输入框 + `@Shadow onDraftEdited()`，依赖 `preserveWidgetDraft()` 在 Apply 时读取 EditBox 值。需在联调时确认切页/切路径不会丢草稿，若丢失则回退到主方案。

### 7.4 关于界面两行输入与"暴露偏移量"的决策

用户观察到的界面结构（截图确认）：每个轴有**两行**——

```
X [ 0.0 ]        ← 第一行：字面偏移量（EditBox）
     +
X [ < 0 > ]      ← 第二行：变量选择器（默认 "0" 表示无变量）
     ↓
[ 偏移参考系：世界坐标系 ]
```

飞控学的实际语义（源码实证）：`最终坐标 = 第一行偏移量（经"偏移参考系"旋转） + 第二行变量采样值`。`NavigationAfnRouteResolver.resolveCoordinate` 第 183 行 `literal + sampled`、`NavigationFcMapRouteResolver.resolve` 第 46 行 `offset + point.x/z` 都是这个公式。所以**第一行的准确称呼就是"偏移量"**，第二行的 `0` 就是"不加变量"。

**决策 1：暴露偏移量的作用 —— 可行且应该做。** 给 xBox/yBox/zBox 加 tooltip，文案说明「最终坐标 = 本行数值 + 下方变量；下方为 0 时本行即绝对坐标」。这是纯客户端、低风险，且能顺带解释"幽灵格为什么要写这一行"。

**决策 2：能不能在第二行（变量行）做文章 —— 分三种情况：**

| 做法 | 可行性 | 说明 |
|---|---|---|
| 把幽灵格结果伪装成现有变量 | ❌ | 第二行只接受 sealed `CoordinateVariableReference` 的四种实现（AFN/self/self_static/fcmap）。幽灵格是物品快照，不是这些类型；伪装成 AFN 违反硬约束，伪装成 fcmap 需要绑定方块源，语义不符 |
| 新增一种 `compass` 变量类型 | ❌ | 要改 sealed 接口的 `permits`、编解码器、UI 变量列表、三个 RouteResolver，违反硬约束且飞控学升级易碎 |
| 复用 fcmap 变量做外部坐标源 | ✅ | 这正是另一份文档《导航台实时绑定方案》的做法——把导航台伪装成 fcmap 源。但那是**方块绑定 + 运行时采样**，不是本方案的"物品一次性快照" |

**决策 3：多添加几组变量行 —— 不推荐。** 技术上能 mixin 出更多变量选择器，但每个变量最终仍要落进 `PathEntry` 的三个 `Optional<CoordinateVariableReference>` 字段（源码第 542 行），**字段数量固定**。多加的行无处存储，除非改 record 结构 + 编解码器 + 三个 RouteResolver，等于重写飞控学导航核心，违反硬约束。多组变量的唯一收益是"同时叠加多个外部源"，而本方案的需求是"一次性快照"，用不到。

**结论：本方案（幽灵格）只写第一行偏移量，这是架构决定的正确落点，不需要改。** 与第二行变量的关系通过 tooltip 讲清楚即可；两者同用时"偏移量 + 变量"的叠加是飞控学的既定语义，玩家可自行决定把幽灵格值当绝对坐标（第二行留 0）还是当微调（第二行选变量）。

---

## 8. 工程结构

独立 NeoForge 1.21.1 Mod，建议目录：

```
navigation-source-adapter/
├── build.gradle
├── gradle.properties
├── settings.gradle
└── src/main/
    ├── java/com/example/navsource/
    │   ├── NavSourceMod.java
    │   ├── nav/
    │   │   ├── NavigationFix.java
    │   │   ├── NavigationSource.java
    │   │   ├── NavigationSourceRegistry.java
    │   │   └── sources/
    │   │       ├── ExplorersCompassSource.java
    │   │       ├── NaturesCompassSource.java
    │   │       ├── LodestoneCompassSource.java
    │   │       ├── RecoveryCompassSource.java
    │   │       ├── VanillaCompassSource.java
    │   │       └── MapBannerSource.java
    │   └── mixin/
    │       ├── NavigationProfileBuilderScreenMixin.java
    │       └── UiPathDraftMixin.java
    └── resources/
        ├── META-INF/neoforge.mods.toml
        ├── navsource.mixins.json
        └── assets/navsource/lang/zh_cn.json / en_us.json
```

`mods.toml` 依赖：`create_flight_control`（required，`AFTER`）、`explorerscompass`（可选，软依赖）、`naturescompass`（可选，软依赖）。**不声明 `create_afn`**。

可选依赖用 `@Mod.EventBusSubscriber(modid = ..., checkForMod = ...)` 或按类名注册表项，保证未安装对应指南针模组时游戏仍能启动。

---

## 9. 实施阶段

| 阶段 | 内容 | 完成标准 |
|---|---|---|
| P0 工程骨架 | Gradle 工程、mods.toml、mixin 配置、空界面按钮/格子渲染 | 能进游戏、生成器界面出现幽灵格 |
| P1 探险家指南针闭环 | 解析器 1 + 一次性写入 + 草稿刷新 + Tooltip | 放入已 FOUND 指南针，X/Z 自动出现，Apply 后配置卡生效 |
| P2 其余五类解析器 | 解析器 2–6 + 维度提示 + Y 规则 | 六类物品逐项验证通过 |
| P3 健壮性 | 无目标提示、不支持物品提示、软依赖缺失、切页/切路径草稿保持 | 边界场景无崩溃、无坐标污染 |
| P4 交付 | 语言文件、README、许可证说明、构建产物 | 可发布的 jar |

---

## 10. 风险与对策

| 风险 | 等级 | 对策 |
|---|---|---|
| `resolveRouteInputs` 等私有成员在飞控学升级后签名变化 | 中 | 本方案只依赖 Screen/UiPathDraft，面更小；仍锁定 0.8.5，升级后回归 |
| `UiPathDraft` private 内部类的编译期不可见 | 中 | 见 7.3，主/备两套方案 |
| 追溯指南针死亡点客户端未同步 | 中 | 实测确认；必要时补最小 payload，仅此一处破例 |
| 地图装饰坐标精度受缩放影响 | 低 | 界面提示「地图标点为近似位置」 |
| 指南针结构定位点不等于入口 | 低 | 导航容差由用户自行设置，本 Mod 不干预 |
| 许可证合规 | 高 | 飞控学 GPL-3.0-only、指南针与罗盘 CC BY-NC-SA 4.0；仅编译依赖公开类，发布时处理署名与授权 |

---

## 11. 验证清单

- [ ] 放入已 FOUND 探险家指南针 → X/Z 正确写入，X/Z 变量清为 0；**Y 偏移量与 Y 变量均不变**
- [ ] Y 轴预选了变量（如 self.y）后放入无 Y 的指南针 → Y 变量仍保留，未被误清
- [ ] 放入 SEARCHING / NOT_FOUND 指南针 → 不写入，有提示，标记仍存在
- [ ] 放入磁石指南针 → X/Y/Z 全部写入，显示维度标签
- [ ] 放入追溯指南针（有死亡记录）→ X/Y/Z + 维度写入
- [ ] 放入原版指南针 → 出生点 X/Y/Z 写入
- [ ] 放入自然罗盘 FOUND / 未 FOUND → 同上行为
- [ ] 放入带旗帜地图 / 无旗帜地图 → 分别写入与提示
- [ ] 放入后手动改 X/Z → 不被覆盖，Apply 保存手改值
- [ ] 关闭界面再打开 → 标记为空
- [ ] 右键幽灵格 → 标记清空，手中物品不受影响
- [ ] 未安装探险家指南针 / 自然罗盘模组 → 游戏正常启动，其余源可用
- [ ] 装了 AFN 的情况下 → 两套系统互不干扰

---

## 12. 待确认事项

1. 追溯指南针的 `LastDeathLocation` 在 1.21.1 客户端是否已同步——需在 P2 实测，决定是否需要补 payload。
2. 旗帜地图是否需要从来源模组读取维度——需确认用户常用的地图来源。
3. Mod ID / 包名 / 显示名称——需要一个正式名称。
4. 是否要发布（决定许可证处理深度）。
