package com.create_flight_control.navigation_extension.mixin.common;

import ace.flight.block.NavigationTerminalBlockEntity;
import ace.flight.navigation.FcMapSource;
import ace.flight.navigation.NavigationProfileDefinition.FcMapVariableReference;
import ace.flight.navigation.NavigationFcMapRouteResolver;
import ace.flight.navigation.NavigationProfileDefinition;
import ace.flight.navigation.NavigationProfileDefinition.PathEntry;
import ace.flight.navigation.NavigationProfileDefinition.Waypoint;
import ace.flight.navigation.NavigationProfileDefinition.WaypointRoute;
import ace.flight.navigation.NavigationVehicleStateSnapshot;
import com.create_flight_control.navigation_extension.NavExtensionMod;
import com.create_flight_control.navigation_extension.nav.NavFixCache;
import com.create_flight_control.navigation_extension.nav.NavYLogic;
import com.create_flight_control.navigation_extension.network.NavBaseYStore;
import com.create_flight_control.navigation_extension.util.NavStructure;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.Function;

/**
 * 导航台 Y 覆盖链。
 *
 * <p>飞控学的 {@code resolveRouteInputs} 用一条 {@code Function<FcMapSource, Vec3>} 把变量引用采样成坐标，
 * 而这个 sampler 对导航台源会走进"只认火控显示器"的硬编码里抛异常。这里做三件事：</p>
 * <ol>
 *   <li>HEAD：缓存解析<b>前</b>的原始航线（解析会把 fcmap 引用清掉，事后无法再判断哪个点用了导航台）；</li>
 *   <li>INVOKE 处替换 sampler：导航台源改成自己调 {@code getTargetPosition(true)}，并顺手记下"有没有真实 Y"；</li>
 *   <li>RETURN：按索引逐点把 Y 换成 {@code 基准 + 该点 Y 偏移}，其余字段逐字段原样复制。</li>
 * </ol>
 *
 * <p>本模组只负责"目标点"：这里改的是路径点的目标坐标，姿态控制、油门、稳定全部仍由飞控学自己完成。</p>
 */
@Mixin(NavigationTerminalBlockEntity.class)
public abstract class TerminalYOverrideMixin {

    @Unique
    private static final String FCNav$RESOLVE_ROUTE_INPUTS =
            "resolveRouteInputs(Lace/flight/navigation/NavigationProfileDefinition$WaypointRoute;"
                    + "Lace/flight/navigation/NavigationVehicleStateSnapshot;Z)"
                    + "Lace/flight/navigation/NavigationProfileDefinition$WaypointRoute;";

    @Unique
    private static final String FCNav$RESOLVER_CALL =
            "Lace/flight/navigation/NavigationFcMapRouteResolver;resolve("
                    + "Lace/flight/navigation/NavigationProfileDefinition$WaypointRoute;"
                    + "Ljava/util/function/Function;)"
                    + "Lace/flight/navigation/NavigationProfileDefinition$WaypointRoute;";

    @Unique
    private WaypointRoute fcnav$rawRoute;

    @Unique
    @Nullable
    private NavFixCache fcnav$navFix;

    @Inject(method = FCNav$RESOLVE_ROUTE_INPUTS, at = @At("HEAD"))
    private void fcnav$captureRawRoute(WaypointRoute route, NavigationVehicleStateSnapshot snapshot, boolean flag,
                                       CallbackInfoReturnable<WaypointRoute> cir) {
        this.fcnav$rawRoute = route;
        this.fcnav$navFix = null;
    }

    /**
     * 直接拦掉对 {@code NavigationFcMapRouteResolver.resolve(route, sampler)} 的调用。
     *
     * <p>原本想用 {@code @ModifyVariable(argsOnly = true, at = INVOKE)} 去改那个 sampler 局部变量，
     * 但实测会抛 {@code InvalidImplicitDiscriminatorException: Found 0 candidate variables but exactly 1 is required}
     * —— 那条 INVOKE 加载的是"刚创建的 lambda 局部变量"，不是方法参数，隐式判别器选不中。
     * 改成 {@code @Redirect} 后不再依赖局部变量表，还能同时拿到 route 与原始 sampler。</p>
     */
    @Redirect(method = FCNav$RESOLVE_ROUTE_INPUTS,
            at = @At(value = "INVOKE", target = FCNav$RESOLVER_CALL))
    private WaypointRoute fcnav$redirectResolve(WaypointRoute route, Function<FcMapSource, Vec3> sampler) {
        NavigationTerminalBlockEntity self = (NavigationTerminalBlockEntity) (Object) this;
        return NavigationFcMapRouteResolver.resolve(route, source -> {
            if (!NavTableUtil.looksLikeNavTable(source)) {
                return sampler.apply(source);
            }
            // getLevel() 声明在 Create 的 SmartBlockEntity 上，而它的类型层级里引用了 Ponder 的
            // VirtualBlockEntity（不在编译依赖里）→ 直接调会报"找不到 net.createmod.ponder.api.VirtualBlockEntity"。
            // 走 vanilla BlockEntity 的接口即可绕开：终端的父类链里必然有它。
            var level = ((net.minecraft.world.level.block.entity.BlockEntity) self).getLevel();
            if (level == null) {
                return sampler.apply(source);
            }
            if (!(level.getBlockEntity(source.position()) instanceof NavTableBlockEntity nav)) {
                // 源指向的位置已经没有导航台了：沿用上游"无有效目标"的语义，让它阻塞而不是静默乱飞
                // （区块没加载时这里也是 null，但那种情况先说清楚是"没加载"）
                if (level instanceof net.minecraft.server.level.ServerLevel server
                        && !server.hasChunkAt(source.position())) {
                    throw new IllegalStateException("navtable_unloaded: 导航台所在区块未加载");
                }
                throw new IllegalStateException("navtable_no_target: 导航台没有有效目标（请先在导航台上锁定目标）");
            }
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                fcnav$verifyStructure(server, nav, source);
            }
            Vec3 target = nav.getTargetPosition(true);
            if (target == null) {
                throw new IllegalStateException("navtable_no_target: 导航台没有有效目标（请先在导航台上锁定目标）");
            }
            this.fcnav$navFix = new NavFixCache(target, NavYLogic.hasRealY(nav, target));
            return target;
        });
    }

    @Inject(method = FCNav$RESOLVE_ROUTE_INPUTS, at = @At("RETURN"), cancellable = true)
    private void fcnav$overrideY(WaypointRoute route, NavigationVehicleStateSnapshot snapshot, boolean flag,
                                 CallbackInfoReturnable<WaypointRoute> cir) {
        WaypointRoute resolved = cir.getReturnValue();
        WaypointRoute raw = this.fcnav$rawRoute;
        NavFixCache fix = this.fcnav$navFix;
        if (resolved == null || fix == null || raw == null) {
            return;
        }
        List<PathEntry> rawPaths = raw.paths();
        List<PathEntry> outPaths = resolved.paths();
        if (rawPaths.size() != outPaths.size()) {
            // 上游有"接受/拒绝采样"的语义，长度一旦变了，索引就不再对齐；宁可明确失败也不要错位一格
            NavExtensionMod.LOGGER.error("[fc_nav_ext] 解析前后路径点数不一致：{} -> {}，拒绝覆盖 Y",
                    rawPaths.size(), outPaths.size());
            throw new IllegalStateException("navtable_align_failed: 航线点数在解析前后不一致，已中止覆盖");
        }

        ItemStack card = ((NavigationTerminalBlockEntity) (Object) this).getHeldItem();
        boolean changed = false;
        List<PathEntry> patched = new ArrayList<>(outPaths.size());
        for (int i = 0; i < outPaths.size(); i++) {
            PathEntry entry = outPaths.get(i);
            double y = entry.waypoint().y();

            if (fcnav$isNavReference(entry.xReference()) || fcnav$isNavReference(entry.zReference())) {
                double base;
                if (fix.hasRealY()) {
                    base = fix.target().y;
                } else {
                    OptionalDouble stored = NavBaseYStore.effective(card, i);
                    if (stored.isEmpty()) {
                        // 缺省不是 0：没有设定高度就明确阻塞，不要让飞机"以为地面在 0 层"
                        NavExtensionMod.LOGGER.warn("[fc_nav_ext] 第 {} 个路径点缺少设定高度（表：{}）",
                                i + 1, NavBaseYStore.describe(card));
                        throw new IllegalStateException("navtable_no_base_y: 第 " + (i + 1) + " 个路径点缺少设定高度");
                    }
                    base = stored.getAsDouble();
                }
                y = base + entry.waypoint().y();
            }

            if (y == entry.waypoint().y()) {
                patched.add(entry);
                continue;
            }
            Waypoint waypoint = entry.waypoint();
            patched.add(new PathEntry(
                    new Waypoint(waypoint.x(), y, waypoint.z()),
                    entry.pitch(),
                    entry.roll(),
                    entry.yaw(),
                    entry.linearVelocityThrottle(),
                    entry.angularVelocityThrottle(),
                    entry.xReference(),
                    entry.yReference(),
                    entry.zReference(),
                    entry.flightPreset(),
                    entry.offsetFrame(),
                    entry.attitudeControl(),
                    entry.selfOffsetFrame()));
            changed = true;
        }
        if (!changed) {
            return;
        }
        cir.setReturnValue(new WaypointRoute(
                resolved.profileName(),
                resolved.dimension(),
                patched,
                resolved.endBehavior(),
                resolved.hoverAttitude(),
                resolved.afnChannels(),
                resolved.terminalSlowdown()));
    }

    @Unique
    private static boolean fcnav$isNavReference(Optional<NavigationProfileDefinition.CoordinateVariableReference> ref) {
        return ref != null && ref.isPresent()
                && ref.get() instanceof FcMapVariableReference fcMap
                && NavTableUtil.looksLikeNavTable(fcMap.source());
    }

    /**
     * 结构与绑定时刻的一致性检查 —— 与上游 {@code FireControlMapCompat.resolve} 同语义。
     *
     * <p>导航台可以在地面上，也可以被装上飞行器（子空间 / SubLevel）。子空间的方块实体仍然
     * 挂在同一个 {@code ServerLevel} 上，所以 {@code level.getBlockEntity(source.position())}
     * 两种情况都找得到它 —— 这正是上游对火控显示器做的取法。真正需要校验的是
     * <b>它此刻还在不是绑定它时的那台飞行器上</b>：结构 UUID 对不上就说明这台导航台
     * 被拆走/搬到了另一台载具，此时继续用旧坐标会把飞机导向错误的位置，因此明确阻塞。</p>
     *
     * <p>地面导航台：绑定与采样两侧的结构都是 {@code null}，{@code Objects.equals(null, null)}
     * 通过，所以地面玩法不受影响。</p>
     */
    @Unique
    private static void fcnav$verifyStructure(net.minecraft.server.level.ServerLevel level,
                                              NavTableBlockEntity nav,
                                              FcMapSource source) {
        Object subLevel = NavStructure.containingSubLevel(level, nav);
        UUID current = NavStructure.structureIdOf(subLevel);
        if (subLevel != null && current == null) {
            // 在载具上但读不出结构 id：当成结构对不上，绝不拿旧坐标当有效目标
            throw new IllegalStateException("navtable_structure_changed: 导航台已不在绑定时的那台载具上，请重新绑定");
        }
        if (!java.util.Objects.equals(current, source.structureId())) {
            throw new IllegalStateException("navtable_structure_changed: 导航台已不在绑定时的那台载具上，请重新绑定");
        }
    }
}
