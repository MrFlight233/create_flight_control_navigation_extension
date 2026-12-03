package com.create_flight_control.navigation_extension.nav;

import com.create_flight_control.navigation_extension.NavExtensionMod;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * 末影指南针（aero_reformation）的幽灵格解析。
 *
 * <p>该模组是<b>可选依赖</b>，本类全程反射，绝不 import 它的任何类型：没有装它的时候，
 * {@link #accepts} 因为物品 id 不存在而恒为 false，类可以安全加载。</p>
 *
 * <p>高度口径（M5 决策）：幽灵格侧用 <b>方块中心</b>（+0.5），与导航台链路
 * {@code NavTableChannelCacheMixin} 的 {@code (x+0.5, y+0.5, z+0.5)} 对齐，
 * 避免两条链路差半格。</p>
 */
public final class AeroEnderCompassSource implements NavigationSource {

    private static final ResourceLocation ENDER_COMPASS_ID =
            ResourceLocation.fromNamespaceAndPath("aero_reformation", "ender_compass");
    private static final String COMPONENTS_CLASS = "dev.simulated_team.aero_reformation.registrate.AeroDataComponents";
    private static final String COMPONENT_FIELD = "ENDER_COMPASS";

    private static boolean warned;

    @Override
    public boolean accepts(ItemStack stack) {
        return ENDER_COMPASS_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    @Nullable
    @Override
    public NavigationFix resolve(ItemStack stack, Player player, Level level) {
        Object data = readData(stack);
        if (data == null) {
            return null;
        }
        Optional<GlobalPos> target = readTarget(data);
        if (target == null || target.isEmpty()) {
            return null;
        }
        GlobalPos pos = target.get();
        return new NavigationFix(
                pos.pos().getX() + 0.5D,
                pos.pos().getY() + 0.5D,
                pos.pos().getZ() + 0.5D,
                true,
                pos.dimension().location(),
                "ender",
                NavigationFix.SourceKind.ENDER);
    }

    @Nullable
    private static Object readData(ItemStack stack) {
        DataComponentType<?> type = componentType();
        if (type == null) {
            return null;
        }
        @SuppressWarnings("unchecked")
        DataComponentType<Object> unsafe = (DataComponentType<Object>) type;
        return stack.get(unsafe);
    }

    /** 反射拿 {@code AeroDataComponents.ENDER_COMPASS}；契约变了只警告一次，不要静默吞掉。 */
    @Nullable
    private static DataComponentType<?> componentType() {
        try {
            Field field = Class.forName(COMPONENTS_CLASS).getField(COMPONENT_FIELD);
            Object value = field.get(null);
            if (value instanceof DataComponentType<?> type) {
                return type;
            }
            if (value instanceof java.util.function.Supplier<?> supplier
                    && supplier.get() instanceof DataComponentType<?> type) {
                return type;
            }
            warnOnce("ENDER_COMPASS 字段不是 DataComponentType/Supplier，实际类型：" + value);
        } catch (ReflectiveOperationException | LinkageError e) {
            warnOnce("读取 " + COMPONENTS_CLASS + "#" + COMPONENT_FIELD + " 失败：" + e);
        }
        return null;
    }

    /** {@code EnderCompassData(String channel, Optional<GlobalPos> target)}，只用到 target()。 */
    @SuppressWarnings("unchecked")
    @Nullable
    private static Optional<GlobalPos> readTarget(Object data) {
        try {
            Method target = data.getClass().getMethod("target");
            Object value = target.invoke(data);
            if (value instanceof Optional<?> optional) {
                return (Optional<GlobalPos>) optional;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce("读取末影指南针目标失败：" + e);
        }
        return null;
    }

    private static void warnOnce(String message) {
        if (!warned) {
            warned = true;
            NavExtensionMod.LOGGER.warn("[fc_nav_ext] 末影指南针反射降级：{}", message);
        }
    }
}
