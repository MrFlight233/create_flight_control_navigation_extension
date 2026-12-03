package com.create_flight_control.navigation_extension.nav;

import com.create_flight_control.navigation_extension.NavExtensionMod;
import net.neoforged.fml.ModList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 幽灵格的解析入口。
 *
 * <p>顺序即优先级：越具体的源越靠前（磁石/追溯优先于"出生点兜底指南针"，末影指南针优先于原版指南针）。</p>
 */
public final class NavigationSourceRegistry {

    private static final List<NavigationSource> SOURCES = new ArrayList<>();

    static {
        if (ModList.get().isLoaded("explorerscompass")) {
            SOURCES.add(new ExplorersCompassSource());
        }
        if (ModList.get().isLoaded("naturescompass")) {
            SOURCES.add(new NaturesCompassSource());
        }
        // 末影指南针是可选依赖：物品不存在时 accepts 恒 false，实例化本身没有副作用
        SOURCES.add(new AeroEnderCompassSource());
        SOURCES.add(new VanillaSources.Lodestone());
        SOURCES.add(new VanillaSources.Recovery());
        SOURCES.add(new VanillaSources.Spawn());
        SOURCES.add(new VanillaSources.BannerMap());
    }

    private NavigationSourceRegistry() {
    }

    /** 解析手里的导航物品；识别不出、或还没搜到目标时返回 {@code null}。 */
    @Nullable
    public static NavigationFix resolve(ItemStack stack, Player player, Level level) {
        if (stack == null || stack.isEmpty() || player == null || level == null) {
            return null;
        }
        for (NavigationSource source : SOURCES) {
            if (!source.accepts(stack)) {
                continue;
            }
            try {
                return source.resolve(stack, player, level);
            } catch (RuntimeException | LinkageError unavailable) {
                // 软依赖被卸载/内部结构变化：当作"这类源不可用"，不要让界面崩
                NavExtensionMod.LOGGER.warn("[fc_nav_ext] 导航源解析失败，忽略：{}", unavailable.toString());
                return null;
            }
        }
        return null;
    }

    /** 物品形状上像不像一个导航源（用于"不支持"提示的区分：真的认出来了但没目标 vs 完全不认识）。 */
    public static boolean recognized(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (NavigationSource source : SOURCES) {
            if (source.accepts(stack)) {
                return true;
            }
        }
        return false;
    }
}
