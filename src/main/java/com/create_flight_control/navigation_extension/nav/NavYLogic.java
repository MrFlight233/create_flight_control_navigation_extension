package com.create_flight_control.navigation_extension.nav;

import dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity;
import dev.simulated_team.simulated.content.blocks.nav_table.navigation_target.NavigationTarget;
import dev.simulated_team.simulated.content.navigation_targets.CompassNavigationTarget;
import dev.simulated_team.simulated.content.navigation_targets.MapNavigationTarget;
import dev.simulated_team.simulated.content.navigation_targets.RecoveryCompassNavigationTarget;
import net.minecraft.world.phys.Vec3;

/**
 * 判断导航台当前目标有没有"真实高度"。
 *
 * <p>这是整套 Y 覆盖链的判据核心：只有真实高度才能当 Y 基准，
 * 填充值当基准会让飞机追着自己飞（目标永远在动）。双判据：</p>
 * <ol>
 *   <li>类型判据 —— 目标类本身决定有没有 Y；</li>
 *   <li>数值兜底 —— 地图目标的旗帜高度是否明显偏离本机所在平面（±0.5 格）。</li>
 * </ol>
 */
public final class NavYLogic {

    /** 末影指南针的目标类：可选依赖，只比类名，不 import。 */
    private static final String ENDER_TARGET_CLASS =
            "dev.simulated_team.aero_reformation.content.items.ender_compass.EnderCompassNavigationTarget";

    private NavYLogic() {
    }

    public static boolean hasRealY(NavTableBlockEntity nav, Vec3 target) {
        NavigationTarget navTarget = nav.getNavTableItem();
        if (navTarget == null || target == null) {
            return false;
        }
        if (navTarget instanceof RecoveryCompassNavigationTarget) {
            return true;
        }
        if (navTarget instanceof CompassNavigationTarget) {
            return true;
        }
        if (ENDER_TARGET_CLASS.equals(navTarget.getClass().getName())) {
            return true;
        }
        if (navTarget instanceof MapNavigationTarget) {
            // 地图目标的高度是"最近旗帜的高度"或导航台自身平面：偏离不足半格就当作没有真实高度
            return Math.abs(target.y - nav.getProjectedSelfPos().y) >= 0.5D;
        }
        return false;
    }
}
