package com.create_flight_control.navigation_extension.util;

import ace.flight.navigation.FcMapSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 区分"我们的导航台源"和"真火控显示器源"。
 *
 * <p>手法：把 sourceId 的 UUID version 位强制成 7。飞控学只会把 sourceId 当不透明标识
 * 存进卡里/比对，不会解析版本位，所以这是纯加法；客户端也能判断，<b>不需要加载区块</b>。</p>
 *
 * <p>导航台源用"维度 + 方块坐标"派生确定性 UUID：同一个导航台每次绑定都得到同一个 id，
 * 因此不需要往方块实体里写任何持久数据（导航台的 API 里也没有可用的持久数据入口）。</p>
 */
public final class NavTableUtil {

    /** 我们自己用的 UUID 版本号。飞控学/航空气械都不会产生 7 号版本。 */
    public static final int NAV_TABLE_VERSION = 7;

    private NavTableUtil() {
    }

    public static UUID sourceIdFor(ResourceLocation dimension, BlockPos pos) {
        return sourceIdFor(dimension.toString(), pos.asLong());
    }

    /**
     * 纯参数版本（单元测试用）：不碰任何 Minecraft 类，只做 UUID 派生 + 版本位改写。
     */
    public static UUID sourceIdFor(String dimensionId, long packedPos) {
        String seed = "fc_nav_extension:" + dimensionId + "@" + packedPos;
        UUID base = UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
        long msb = (base.getMostSignificantBits() & 0xFFFF_FFFF_FFFF_0FFFL) | 0x0000_0000_0000_7000L;
        long lsb = (base.getLeastSignificantBits() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(msb, lsb);
    }

    public static boolean looksLikeNavTable(@Nullable FcMapSource source) {
        return source != null && source.sourceId() != null && source.sourceId().version() == NAV_TABLE_VERSION;
    }
}
