package com.create_flight_control.navigation_extension.nav;

import net.minecraft.world.phys.Vec3;

/**
 * 一次采样得到的导航台目标快照。
 *
 * <p>{@code target} 是导航台自己算好的三维坐标（已经投影到主世界口径），
 * {@code hasRealY} 表示这个 Y 是"真高度"还是"填充值"。</p>
 */
public record NavFixCache(Vec3 target, boolean hasRealY) {
}
