package com.create_flight_control.navigation_extension.util;

import ace.flight.physics.AttitudeTargetUtil;
import ace.flight.physics.PhysicsStructureIdentity;
import dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.UUID;

/**
 * 导航台"属于哪台载具"的解析。
 *
 * <p>导航台可以放在地上，也可以被装上飞行器。装上飞行器时它属于某个 {@code SubLevel}
 * （Sable 的子空间）：方块实体仍然挂在同一个 {@code ServerLevel} 上，所以
 * {@code level.getBlockEntity(导航台.getBlockPos())} 两种情况都能取到 —— 这与飞控学
 * 自己在 {@code FireControlMapCompat.resolve} 里取火控显示器的方式完全一致。</p>
 *
 * <p>因此需要记录的只是"绑定时刻它在哪台载具上"，用来在之后判断这台导航台有没有被拆走
 * 或搬到另一台飞行器上。结构 UUID 由 {@link PhysicsStructureIdentity#getUuid} 给出。</p>
 */
public final class NavStructure {

    /** 导航台自带一个 public 的 {@code subLevel} 字段，优先读它；读不到再问几何工具。 */
    @Nullable
    private static final Field SUB_LEVEL_FIELD = fcnav$findSubLevelField();

    private NavStructure() {
    }

    @Nullable
    private static Field fcnav$findSubLevelField() {
        try {
            Field field = NavTableBlockEntity.class.getField("subLevel");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException absent) {
            return null;
        }
    }

    /**
     * 导航台当前所在的子空间（地面返回 {@code null}）。
     */
    @Nullable
    public static Object containingSubLevel(ServerLevel level, NavTableBlockEntity nav) {
        if (SUB_LEVEL_FIELD != null) {
            try {
                Object subLevel = SUB_LEVEL_FIELD.get(nav);
                if (subLevel != null) {
                    return subLevel;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // 字段读不到就退回几何工具
            }
        }
        try {
            return AttitudeTargetUtil.getContainingSubLevel(level, nav.getBlockPos(), nav);
        } catch (Exception notReady) {
            return null;
        }
    }

    @Nullable
    public static UUID structureIdOf(@Nullable Object subLevel) {
        if (subLevel == null) {
            return null;
        }
        try {
            return PhysicsStructureIdentity.getUuid(subLevel);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** 便捷写法：导航台当前所在载具的 UUID（地面为 {@code null}）。 */
    @Nullable
    public static UUID structureId(ServerLevel level, NavTableBlockEntity nav) {
        return structureIdOf(containingSubLevel(level, nav));
    }
}
