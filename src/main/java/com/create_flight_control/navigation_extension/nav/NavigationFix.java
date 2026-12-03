package com.create_flight_control.navigation_extension.nav;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 幽灵格解析出来的一个导航目标。
 *
 * <p>{@code hasY == false} 时 {@link #y} 无意义，调用方必须<b>一个字节都不动</b>路径点的 Y 值与 Y 变量引用。
 * 这是整套设计的核心契约：填充值（0 / 角色 Y / 导航台 Y）永远不能当成真实高度写进卡里，
 * 否则飞机要么撞地要么自我追逐。</p>
 */
public record NavigationFix(double x, double y, double z,
                            boolean hasY,
                            @Nullable ResourceLocation dimension,
                            String label,
                            SourceKind kind) {

    /** 导航源种类。排序即提示文案的选择顺序。 */
    public enum SourceKind {
        /** 探险家指南针：结构。 */
        STRUCTURE,
        /** 自然罗盘：生物群系。 */
        BIOME,
        /** 原版指南针：世界出生点。 */
        SPAWN,
        /** 磁石指南针：磁石。 */
        LODESTONE,
        /** 追溯指南针：上次死亡点。 */
        DEATH,
        /** 地图上的旗帜标记。 */
        MAP_BANNER,
        /** 末影指南针（aero_reformation，反射访问）。 */
        ENDER
    }

    public static NavigationFix noY(double x, double z, String label, SourceKind kind) {
        return new NavigationFix(x, 0.0D, z, false, null, label, kind);
    }
}
