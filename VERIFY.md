# 验证记录（VERIFY）

工程：`E:\EMAG\MC\mod`（NeoForge 1.21.1 / 21.1.268 / Java 21）
本文件只记录**真跑过**的结果；没跑过的写"未验证"，不写"应该没问题"。

## 1. 构建

| 时间 | 任务 | 结果 | 证据 |
| --- | --- | --- | --- |
| 2026-12-02 15:21 | `gradlew build`（子空间修正后） | **BUILD SUCCESSFUL in 36s** | `build/libs/create_flight_control_navigation_extension-0.1.0.jar` |
| 2026-12-02 15:21 | `gradlew test`（同上代码） | **BUILD SUCCESSFUL in 16s，12/12 用例通过** | `NavTableUtilTest` 6/6、`NavBaseYStoreTest` 6/6，`failures=0 errors=0` |
| 2026-12-02 15:04 | `gradlew build` | **BUILD SUCCESSFUL in 20s** | 56,431 字节 |
| 2026-12-02 15:03 | `gradlew test` | **BUILD SUCCESSFUL in 25s，12/12 用例通过** | `build/test-results/test/*.xml`、`build/reports/tests/test/index.html` |

jar 内容抽查：`mixin/client/{BaseYInputMixin,BuilderScreenAccess,ContainerScreenAccess,GhostSlotScreenMixin,ScreenAccess,UiPathDraftAccess}.class`、
`mixin/common/{FireControlCompatMixin,TerminalYOverrideMixin,ToolGunNavTableMixin,VarsMixin}.class`、
`nav/*`（七个解析器）、`network/*`、`util/NavTableUtil`、`create_flight_control_navigation_extension.mixins.json`、
`assets/.../lang/{zh_cn,en_us}.json`、`META-INF/neoforge.mods.toml`。

## 2. 单元测试（12 个，全部通过）

`NavBaseYStoreTest`（M2 决策的唯一实现点）：

- 写入两个点，读回来一一对应
- 先写后面的点，中间的空洞是 NaN（未设置），**不是 0**
- 同一个点重复写以最后一次为准，不会串到别的点
- 空卡没有任何设定高度（缺省即阻塞）
- 兼容上一轮「整卡一个数」的旧存档
- 负高度也要能存（地下 / 水下航线）

`NavTableUtilTest`（"这是导航台源" 的唯一标记）：

- 同一个导航台每次派生出同一个 sourceId
- 派生的 id 带 7 号版本位（`version()==7`、`variant()==2`）
- 不同坐标 / 不同维度派生出不同 id
- 随机 UUID 不会被误判成导航台源
- `null` 源不算导航台源

## 3. 真机启动（开发客户端）

| 时间 | NeoForge | 结果 |
| --- | --- | --- |
| 15:23 | 21.1.268 | **子空间修正版进到标题画面**：15:23:36 `[fc_nav_ext] 飞控学导航拓展已加载`，15:24:01 `Sound engine started`，无 mixin 失败（日志 `mod-1796196148976.log`） |
| 15:05 | 21.1.268 | **当前这版 jar 再启动一次进到标题画面**：15:05:36 `[fc_nav_ext] 飞控学导航拓展已加载`，15:06:06 `Sound engine started`，无 mixin 失败（日志 `mod-1796195069169.log`） |
| 14:29 | 21.1.268 | **进到标题画面**：`[fc_nav_ext] 飞控学导航拓展已加载（幽灵格 + 导航台绑定）`，Mod List 含 `飞控学导航拓展 0.1.0`，资源包列表含本模组，全部 10 个混入（common 4 + client 6）零报错 |
| 13:59 | 21.1.268 | 失败：`@ModifyVariable` 找不到隐式变量（已改 `@Redirect`） |
| 14:20 | 21.1.268 | 失败：`@Shadow leftPos` 在目标类里找不到（已改由 `ScreenAccess`/`ContainerScreenAccess` 从 vanilla 基类取） |
| 13:41 | 21.1.80 | 失败：外部前置版本不满足（geckolib / sable / neoforge） |

日志：`C:\Users\Administrator\mcstudio\.mcstudio\logs\mod-1796192906943.log`（14:29 那次成功启动）。

## 4. 未验证 / 需要真机手感的部分

- **游戏内交互**（摆导航配置生成器、点幽灵格、看 `navtable.x/z` 下拉、改设定高度、Apply 后重启仍保留）
  **没有做**：工坊的 NeoForge 探针工程在本机不存在（`C:\Users\Administrator\mcstudio\projects\probe-mod-neoforge`
  不存在，磁盘上没有任何 `mcdev_probe-*.jar`），没有探针就无法点击 / 发按键 / 截图。
  启动日志能证明"模组与全部混入在 1.21.1 里加载成功、界面类被成功转换"，但**不能**证明界面像素与交互符合预期。
- 飞行器（子空间）上的导航台：代码路径已按上游语义改对（见第 6 节），但**没有在真实飞行器上实测**；
  被拆走 / 换载具时会走 `navtable_structure_changed` 阻塞。
- 末影指南针（`aero_reformation`）反射链路：未装该模组，未实测。
- 专用服务端：未启动验证（客户端已能进，双端逻辑本身都在服务端侧，但没跑过 dedicated server）。

## 5. 复现命令

```powershell
cd E:\EMAG\MC\mod
.\gradlew.bat test      # 12 个单元测试
.\gradlew.bat build     # 产出 build/libs/*.jar
```

## 6. 飞行器（子空间）上的导航台：为什么可用（字节码证据）

之前 README 写过"飞行器上的导航台不可用"，那是**错的**，已修正。依据是对着 jar 反汇编出来的上游实现，
不是推测：

`javap -p -c -classpath libs\create_flight_control.jar ace.flight.compat.firecontrol.FireControlMapCompat`
（输出存档 `.research/javap-fcmapcompat.txt`）里 `private static BlockEntity resolve(ServerLevel, FcMapSource)`：

1. 线程 / 维度 / 区块加载检查：`fcmap_not_server_thread`、`fcmap_wrong_dimension`、`fcmap_source_unloaded`；
2. **`level.getBlockEntity(source.position())`** —— 直接在主 `ServerLevel` 上按坐标取方块实体；
3. 角色检查：不是 `ConnectedDisplayBlockEntity` → `fcmap_source_unavailable`；
4. 结构检查：`AttitudeTargetUtil.getContainingSubLevel(level, be.getBlockPos(), be)` +
   `PhysicsStructureIdentity.getUuid(subLevel)`，必须等于 `source.structureId()` → 否则 `fcmap_structure_changed`；
5. 身份检查：方块实体持久 NBT 的 `create_flight_control_fcmap_source_id` 必须等于 `source.sourceId()` → 否则 `fcmap_source_replaced`。

第 2 步是关键：飞控学对**装在自己飞行器上的火控显示器**也是这么取的，说明子空间里的方块实体仍然挂在
同一个 `ServerLevel` 上，`source.position()` 就是它在主世界里的位置。导航台同理 ——
`dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity` 有
`public SubLevel subLevel` 字段，`getProjectedSelfPos()` 也是用 `subLevel.logicalPose()` +
`projectOutOfSubLevel(level, vec)` 投影到世界坐标，`getBlockPos()` 本身就是世界坐标。

所以本模组的实现改成与上游一致：`sourceId` 用确定性派生（版本位 7 标记"这是导航台源"），
`structureId` 记录绑定时刻所在载具，采样时再比一次 `structureId` —— 对不上才阻塞。
地面（两侧都是 null）与飞行器上都走同一条路径。

另一个取证：`NavigationTerminalBlockEntity.resolveRouteInputs` 的异常表把
`NavigationFcMapRouteResolver.resolve(route, Function)` 调用点包在 catch 里，handler 是
`blockAndRelease(NavigationTaskBlockReason.FCMAP_INPUT_UNAVAILABLE, <异常消息>)` 后返回 null ——
我们从采样器抛 `IllegalStateException` 是"终端进入阻塞态并在界面上显示原因"，**不会崩服**。

---

## 7. 界面三项修改（用户 2026-12-02 反馈）

### 7.1 设定高度框接管 Y 变量槽

- 位置与原生 Y 变量下拉**完全重合**：`leftPos + 118, topPos + 144, 73 × 20`
  （`COORDINATE_VARIABLE_Y = 144`、`COORDINATE_FIELD_WIDTH = 73`）。
- 出现条件：**当前路径点的第一行 X 或 Z 选中了导航台变量**
  （`xReference`/`zReference` 里有 `FcMapVariableReference` 且 `NavTableUtil.looksLikeNavTable(source)`）。
- 出现时原生 `yVariableInput` 被隐藏（`visible = false; active = false`），只留输入框的 tooltip；
  条件不再成立时两者对调。
- 应用时会把该点的 `yReference` 清空 —— Y 已由设定高度接管，留着变量会让玩家以为还在生效。

### 7.2 工具枪选中导航台的高亮框

- 上游 `ace.flight.neoforge.client.ToolGunLinkVisualization` 只给火控显示器画框，导航台源不在其识别范围。
- 新增 `client/NavTableLightRenderer`：`RenderLevelStageEvent` 的 `AFTER_TRANSLUCENT_BLOCKS` 阶段，
  判据 = 主/副手拿 `FlightControlToolGunItem` + `CUSTOM_DATA` 里的 `SELECTION_TAG` 能解析成
  `FcMapSource` 且 `looksLikeNavTable` + 维度一致 → `LevelRenderer.renderLineBox(...)`，
  颜色 `(0.45, 0.92, 1.0)` 青色，与上游火控显示器的选中色区分。

### 7.3 幽灵格 → 「导航物品」按钮 + 同屏模态

- 打开配置界面后**物品栏可以正常操作**（容器界面不再需要"先把物品拿到手上"）。
- 右上角「导航物品」按钮（屏幕绝对坐标 `width - 112, 8, 104 × 18`）打开居中模态（244 × 168），
  模态**不另开 Menu/Screen**，草稿与容器状态都保留。
- **从背包拖**一件导航物品到左上角幽灵格：物品始终留在背包，不经过容器点击 —— 不会被拿走也不会复制。
- 格子右侧显示：类型（如 `structure / STRUCTURE`）、物品名、坐标 `X / Y / Z`、
  维度、真实高度（有 / 无（用设定高度））。
- 解析不出来分三种说法：地图 → 「地图只认旗帜标点」；认得出但没目标 → 「还没搜索到目标」；
  其它 → 「不支持这个物品」。
- **点「应用」才写进当前路径点**（按轴写、按轴清变量的原契约）；ESC / E 只关模态，不关整个界面。

### 7.4 本轮验证边界（说实话）

- 已证实：`gradlew build` 成功（22s），12 个单元测试全绿，jar **71,121 字节**；
  开发客户端启动到标题画面，开机自检的 7 个混入目标类**零报错** ——
  其中 `ace.flight.neoforge.client.NavigationProfileBuilderScreen` 的注入全部应用成功
  （`Class.forName(name, false, loader)` 会触发混入应用，失败会被自检捕获）。
- **未证实**：模态的视觉效果、拖拽取物、"Y 槽切换"的观感 —— 本机没有客户端探针
  （`probe-mod-neoforge` 从未构建），我无法截图或注入按键。这三项需要你在游戏里过一眼。
- 曾经踩到的两个坑（写在这里备查）：`@Accessor` 按**返回类型**拼字段描述符，
  `yVariableInput` 的真实类型是私有内部类 `ConsumingSelectionScrollInput`，用 `AbstractWidget`
  声明会 `InvalidAccessorException` → 已改成一次反射；`@Inject` 只在**目标类自己声明**的方法里找，
  配置屏幕没覆写 `render` → 模态绘制挂到 `AbstractContainerScreen.render` 的 TAIL 上。
### 7.5 反馈第二轮（用户 m02116 的三张截图）

| 问题 | 根因 | 修法 |
|---|---|---|
| Y 变量行变成输入框后，底下还能看到选择框 | 原生屏幕是**手动**调 `xVariableInput.render(...)` 的，不检查 `visible`，所以 `visible=false` 挡不住 | 除 `visible/active=false` 外，把该控件 `setX(-10000)/setY(-10000)` 挪出屏幕，离开 nav 模式时按记录的原位置挪回；再在 `renderBg` 里给输入框位置铺一层不透明底板（`0xFF1E1E1E`），确保是"替换"而非"叠加" |
| 「导航物品」按钮在右上角太偏 | 我按屏幕绝对坐标放在了 `width-112` | 改到主面板内「路径点」这一行右侧：`leftPos + 120, topPos + 78, 150 × 18`（X/Y/Z 输入行正上方），并对窗口尺寸做夹取 |
| 弹窗背后界面透出来、还压着底层 tooltip | 遮罩只有 `0x90` 透明度；且绘制挂在容器屏幕 `render` 的 TAIL，而 1.21.1 的 tooltip 是延迟渲染的，在 `render` 之后才画 | 遮罩加深到 `0xE6000000`；绘制改挂 `Screen.renderWithTooltip` 的 TAIL（`ScreenRenderMixin`），排在 tooltip 之后 |
| 弹窗里看不到背包，没法放物品 | 配置面板 500×498 比视口还大，玩家的物品栏本来就不在可见范围 | 模态**自带一份只读背包**（3 行 + 快捷栏，`player.getInventory().getItem(...)` 只读渲染）：点选即选中，按住左键拖到幽灵格同样生效；物品始终留在背包 |
| 没有物品时显示占位数据 | 我原来显示"还没有放入物品" | 改成 4 行使用说明（`picker.help.1..4`）：点选/拖拽/这里显示什么/点应用才写入 |

本轮验证：`gradlew build` 成功（26s），12 个单测全绿，jar 72,041 字节；
开发客户端 17:45:54 加载模组、17:46:09 `Sound engine started`，**7 个混入目标类自检零报错**
（`Screen.renderWithTooltip` 的注入在 `Screen` 类加载时就应用，失败会直接崩在这一步，因此"注入点有效"是被证实的）。