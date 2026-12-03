package com.create_flight_control.navigation_extension;

import com.create_flight_control.navigation_extension.network.NavBaseYStore;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 路径点专属"设定高度"的存储规则。
 *
 * <p>这一层是 M2 决策（按路径点存 + 未填阻塞）的唯一实现点，规则错一个点就会让整条航线的
 * Y 落到别的点上，所以用纯 NBT 把它钉死，不依赖游戏引导。</p>
 */
class NavBaseYStoreTest {

    @Test
    @DisplayName("写入两个点，读回来一一对应")
    void writesTwoPoints() {
        CompoundTag root = new CompoundTag();
        NavBaseYStore.writeTag(root, 0, 64.0D);
        NavBaseYStore.writeTag(root, 1, 72.5D);

        double[] all = NavBaseYStore.readTag(root);

        assertEquals(2, all.length);
        assertEquals(64.0D, all[0]);
        assertEquals(72.5D, all[1]);
    }

    @Test
    @DisplayName("先写后面的点，中间的空洞是 NaN（未设置），不是 0")
    void gapIsNotZero() {
        CompoundTag root = new CompoundTag();
        NavBaseYStore.writeTag(root, 2, 90.0D);

        double[] all = NavBaseYStore.readTag(root);

        assertEquals(3, all.length);
        assertTrue(Double.isNaN(all[0]));
        assertTrue(Double.isNaN(all[1]));
        assertEquals(90.0D, all[2]);
        assertFalse(NavBaseYStore.effectiveOf(all, 0).isPresent());
        assertEquals(90.0D, NavBaseYStore.effectiveOf(all, 2).orElseThrow());
    }

    @Test
    @DisplayName("同一个点重复写以最后一次为准，不会串到别的点")
    void overwriteSamePoint() {
        CompoundTag root = new CompoundTag();
        NavBaseYStore.writeTag(root, 0, 10.0D);
        NavBaseYStore.writeTag(root, 1, 20.0D);
        NavBaseYStore.writeTag(root, 1, 21.0D);

        double[] all = NavBaseYStore.readTag(root);

        assertEquals(2, all.length);
        assertEquals(10.0D, all[0]);
        assertEquals(21.0D, all[1]);
    }

    @Test
    @DisplayName("空卡没有任何设定高度（缺省即阻塞，不是 0）")
    void emptyCardHasNoBaseY() {
        assertEquals(0, NavBaseYStore.readTag(new CompoundTag()).length);
        OptionalDouble value = NavBaseYStore.effectiveOf(new double[0], 0);
        assertFalse(value.isPresent());
    }

    @Test
    @DisplayName("兼容上一轮『整卡一个数』的旧存档")
    void legacySingleValue() {
        CompoundTag root = new CompoundTag();
        root.putDouble(NavBaseYStore.KEY, 12.5D);

        double[] all = NavBaseYStore.readTag(root);

        assertEquals(1, all.length);
        assertEquals(12.5D, all[0]);
        // 旧格式只有一个数：任意点都能沿用这个基准
        assertEquals(12.5D, NavBaseYStore.effectiveOf(all, 7).orElseThrow());
    }

    @Test
    @DisplayName("负高度也要能存（地下/水下航线）")
    void negativeHeight() {
        CompoundTag root = new CompoundTag();
        NavBaseYStore.writeTag(root, 0, -12.25D);

        assertEquals(-12.25D, NavBaseYStore.readTag(root)[0]);
    }
}
