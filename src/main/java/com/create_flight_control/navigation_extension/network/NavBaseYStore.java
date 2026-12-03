package com.create_flight_control.navigation_extension.network;

import ace.flight.block.NavigationProfileBuilderBlockEntity;
import ace.flight.block.NavigationProfileBuilderMenu;
import ace.flight.item.NavigationProfileItem;
import com.create_flight_control.navigation_extension.NavExtensionMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.OptionalDouble;

/**
 * 每个路径点的"设定高度"（无真实 Y 时使用的基准）。
 *
 * <p>存法：配置卡 {@code CUSTOM_DATA} 里的<b>兄弟键</b> {@code fc_nav_ext:base_y}，
 * 内部是 {@code {v:1, p:[double...]}}，下标与卡里的路径点一一对应。飞控学自己的
 * profile 子键完全不动，因此 codec / 规范哈希 / sealed 层级一个都不需要改。</p>
 *
 * <p>读不出来的点返回 {@link OptionalDouble#empty()} —— <b>缺省不是 0</b>，缺省要阻塞，
 * 否则新玩家第一次用导航台就会直线撞地。</p>
 */
public final class NavBaseYStore {

    public static final String KEY = "fc_nav_ext:base_y";
    private static final String VERSION_KEY = "v";
    private static final String POINTS_KEY = "p";
    private static final int VERSION = 1;
    private static final int TAG_DOUBLE = 6;
    private static final int TAG_COMPOUND = 10;
    private static final int TAG_LIST = 9;

    private NavBaseYStore() {
    }

    /** 客户端 payload 的落点：服务端权威写入。 */
    public static void record(ServerPlayer player, int containerId, int pointIndex, double baseY) {
        if (pointIndex < 0) {
            return;
        }
        if (!Double.isFinite(baseY) || Math.abs(baseY) > 30_000_000.0D) {
            return;
        }
        if (!(player.containerMenu instanceof NavigationProfileBuilderMenu menu) || menu.containerId != containerId) {
            return;
        }
        NavigationProfileBuilderBlockEntity builder = menu.getServerBlockEntity();
        if (builder == null) {
            return;
        }
        ItemStack card = builder.getHeldItem();
        if (!NavigationProfileItem.isNavigationProfile(card)) {
            return;
        }
        CompoundTag root = card.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        writeTag(root, pointIndex, baseY);
        card.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        // 卡在方块实体的槽位里，外部改完必须让方块实体自己感知（存档 + 同步）
        builder.notifyExternalProfileSlotMutation();
    }

    public static OptionalDouble read(ItemStack card, int pointIndex) {
        double[] all = readAll(card);
        if (pointIndex < 0 || pointIndex >= all.length) {
            return OptionalDouble.empty();
        }
        double value = all[pointIndex];
        return Double.isNaN(value) ? OptionalDouble.empty() : OptionalDouble.of(value);
    }

    /** 全点位读取，未设置的点为 {@link Double#NaN}。 */
    public static double[] readAll(ItemStack card) {
        if (card == null || card.isEmpty()) {
            return new double[0];
        }
        CustomData data = card.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return new double[0];
        }
        CompoundTag root = data.copyTag();
        return readTag(root);
    }

    /**
     * 纯 NBT 写入：把某个点的设定高度写进 {@code root} 的兄弟键。
     *
     * <p>与 {@link ItemStack} 解耦，便于单元测试（不需要引导游戏注册表）。</p>
     */
    public static void writeTag(CompoundTag root, int pointIndex, double baseY) {
        if (pointIndex < 0) {
            return;
        }
        CompoundTag section = root.contains(KEY, TAG_COMPOUND) ? root.getCompound(KEY) : new CompoundTag();
        ListTag points = section.contains(POINTS_KEY, TAG_LIST)
                ? section.getList(POINTS_KEY, TAG_DOUBLE)
                : new ListTag();
        while (points.size() <= pointIndex) {
            points.add(DoubleTag.valueOf(Double.NaN));
        }
        points.set(pointIndex, DoubleTag.valueOf(baseY));
        section.putInt(VERSION_KEY, VERSION);
        section.put(POINTS_KEY, points);
        root.put(KEY, section);
    }

    /**
     * 纯 NBT 读取：未设置的点是 {@link Double#NaN}。
     *
     * <p>兼容上一轮的"整卡一个数"写法（该键直接是 double 时整卡当默认值）。</p>
     */
    public static double[] readTag(CompoundTag root) {
        if (root == null || !root.contains(KEY)) {
            return new double[0];
        }
        // 兼容上一轮的"整卡一个数"写法：整体作为所有点的默认值
        if (root.contains(KEY, TAG_DOUBLE)) {
            return new double[]{root.getDouble(KEY)};
        }
        CompoundTag section = root.getCompound(KEY);
        if (!section.contains(POINTS_KEY, TAG_LIST)) {
            return new double[0];
        }
        ListTag points = section.getList(POINTS_KEY, TAG_DOUBLE);
        double[] out = new double[points.size()];
        for (int i = 0; i < points.size(); i++) {
            Tag tag = points.get(i);
            out[i] = tag instanceof DoubleTag d ? d.getAsDouble() : Double.NaN;
        }
        return out;
    }

    /** 某个点生效的设定高度：优先该点自己的值，其次沿用卡上唯一的历史单值。 */
    public static OptionalDouble effective(ItemStack card, int pointIndex) {
        return effectiveOf(readAll(card), pointIndex);
    }

    /** {@link #effective} 的纯数组版本（单元测试用）。 */
    public static OptionalDouble effectiveOf(double[] all, int pointIndex) {
        if (all.length == 0) {
            return OptionalDouble.empty();
        }
        if (pointIndex >= 0 && pointIndex < all.length && !Double.isNaN(all[pointIndex])) {
            return OptionalDouble.of(all[pointIndex]);
        }
        if (all.length == 1 && !Double.isNaN(all[0])) {
            return OptionalDouble.of(all[0]);
        }
        return OptionalDouble.empty();
    }

    /** 排查用：把一条卡的高度表打成字符串（日志里能看出是不是写到了别的点上）。 */
    public static String describe(ItemStack card) {
        double[] all = readAll(card);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < all.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(Double.isNaN(all[i]) ? "unset" : String.format(java.util.Locale.ROOT, "%.2f", all[i]));
        }
        return sb.append(']').toString();
    }
}
