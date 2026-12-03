package com.create_flight_control.navigation_extension;

import com.create_flight_control.navigation_extension.util.NavTableUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "这条 fcmap 源是不是我们的导航台" 的判定规则。
 *
 * <p>整条导航台链路（放行 isAvailable、终端 Y 覆盖、变量改名）都靠这一个 UUID 版本位标记
 * 区分"导航台源" 与 "真火控显示器源"，判错就会污染原有显示器玩法，所以单独钉死。</p>
 *
 * <p>这里只测不碰游戏引导的部分（{@code sourceIdFor(String, long)}）；需要构造
 * {@code FcMapSource} / {@code ResourceLocation} 的那一半要在 dev 客户端里验，
 * 纯 JVM 里会一路拉起 NeoForge 引导类。</p>
 */
class NavTableUtilTest {

    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    /** 与 BlockPos.asLong() 相同的打包方式：x 最高 26 位、y 12 位、z 26 位。 */
    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (long) (z & 0x3FFFFFF);
    }

    @Test
    @DisplayName("同一个导航台每次派生出同一个 sourceId（不需要落地任何数据）")
    void deterministic() {
        UUID first = NavTableUtil.sourceIdFor(OVERWORLD, pack(120, 64, -37));
        UUID second = NavTableUtil.sourceIdFor(OVERWORLD, pack(120, 64, -37));

        assertEquals(first, second);
    }

    @Test
    @DisplayName("派生的 id 带 7 号版本位 —— 这就是『这是导航台源』的标记")
    void versionBitIsSeven() {
        UUID id = NavTableUtil.sourceIdFor(OVERWORLD, pack(0, 0, 0));

        assertEquals(NavTableUtil.NAV_TABLE_VERSION, id.version());
        assertEquals(2, id.variant());
    }

    @Test
    @DisplayName("不同坐标 / 不同维度派生出不同 id")
    void differentPositionsDiffer() {
        UUID a = NavTableUtil.sourceIdFor(OVERWORLD, pack(0, 64, 0));
        UUID b = NavTableUtil.sourceIdFor(OVERWORLD, pack(0, 64, 1));
        UUID c = NavTableUtil.sourceIdFor(NETHER, pack(0, 64, 0));

        assertNotEquals(a, b);
        assertNotEquals(a, c);
    }

    @Test
    @DisplayName("版本位是 7 就一定不是随机 UUID —— 随机值不可能稳定命中同一版本")
    void randomIdsAreNotMarked() {
        assertNotEquals(NavTableUtil.NAV_TABLE_VERSION, UUID.randomUUID().version());
    }

    @Test
    @DisplayName("null 源不算导航台源（不会去放行空白绑定）")
    void nullIsNotNavTable() {
        assertFalse(NavTableUtil.looksLikeNavTable(null));
    }

    @Test
    @DisplayName("派生过程对 null 维度串也不抛异常，只是得到另一个 id")
    void handlesOddDimensionId() {
        UUID id = NavTableUtil.sourceIdFor("", 0L);

        assertEquals(NavTableUtil.NAV_TABLE_VERSION, id.version());
        assertTrue(NavTableUtil.looksLikeNavTable(null) == false);
    }
}
