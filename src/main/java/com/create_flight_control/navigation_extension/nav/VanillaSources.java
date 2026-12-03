package com.create_flight_control.navigation_extension.nav;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 原版物品的导航源。
 *
 * <p>指南针家族按组件区分用途：磁石跟踪器 > 追溯（读玩家）> 出生点兜底。
 * 地图只认<b>旗帜</b>（{@code MapBanner} 带真实方块坐标）；装饰点（玩家/图案）没有高度，
 * 按 M3 决策推到 1.1，这里不解析。</p>
 */
public final class VanillaSources {

    private VanillaSources() {
    }

    /** 磁石指南针：LODESTONE_TRACKER 里带维度 + 精确方块坐标。 */
    public static final class Lodestone implements NavigationSource {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(Items.COMPASS) && stack.has(DataComponents.LODESTONE_TRACKER);
        }

        @Nullable
        @Override
        public NavigationFix resolve(ItemStack stack, Player player, Level level) {
            // 1.21.1 的 LODESTONE_TRACKER 是 LodestoneTracker 组件（里面才是 Optional<GlobalPos>），
            // 不是直接存 GlobalPos —— 原写法 `GlobalPos x = stack.get(...)` 编译不过。
            LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
            if (tracker == null || tracker.target().isEmpty()) {
                return null;
            }
            GlobalPos target = tracker.target().get();
            var center = target.pos().getCenter();
            return new NavigationFix(center.x, center.y, center.z, true,
                    target.dimension().location(), "lodestone", NavigationFix.SourceKind.LODESTONE);
        }
    }

    /** 追溯指南针：坐标来自玩家自己的上次死亡点，不在物品上。 */
    public static final class Recovery implements NavigationSource {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(Items.RECOVERY_COMPASS);
        }

        @Nullable
        @Override
        public NavigationFix resolve(ItemStack stack, Player player, Level level) {
            GlobalPos death = player.getLastDeathLocation().orElse(null);
            if (death == null) {
                return null;
            }
            var center = death.pos().getCenter();
            return new NavigationFix(center.x, center.y, center.z, true,
                    death.dimension().location(), "death", NavigationFix.SourceKind.DEATH);
        }
    }

    /** 原版指南针：看的是世界出生点（维度内恒定，所以有真实 Y）。 */
    public static final class Spawn implements NavigationSource {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(Items.COMPASS) && !stack.has(DataComponents.LODESTONE_TRACKER);
        }

        @Nullable
        @Override
        public NavigationFix resolve(ItemStack stack, Player player, Level level) {
            var spawn = level.getSharedSpawnPos().getCenter();
            return new NavigationFix(spawn.x, spawn.y, spawn.z, true,
                    level.dimension().location(), "spawn", NavigationFix.SourceKind.SPAWN);
        }
    }

    /**
     * 地图：只取旗帜。{@code MapBanner} 记录的是真实方块坐标，因此带真实 Y。
     * 多个旗帜时取距玩家水平距离最近的一个。
     */
    public static final class BannerMap implements NavigationSource {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(Items.MAP) && stack.has(DataComponents.MAP_ID);
        }

        @Nullable
        @Override
        public NavigationFix resolve(ItemStack stack, Player player, Level level) {
            MapId mapId = stack.get(DataComponents.MAP_ID);
            if (mapId == null) {
                return null;
            }
            MapItemSavedData data = MapItem.getSavedData(mapId, level);
            if (data == null) {
                return null;
            }
            List<MapBanner> banners = new ArrayList<>(data.getBanners());
            if (banners.isEmpty()) {
                return null;
            }
            MapBanner nearest = null;
            double best = Double.MAX_VALUE;
            for (MapBanner banner : banners) {
                double dx = banner.pos().getX() + 0.5D - player.getX();
                double dz = banner.pos().getZ() + 0.5D - player.getZ();
                double d = dx * dx + dz * dz;
                if (d < best) {
                    best = d;
                    nearest = banner;
                }
            }
            if (nearest == null) {
                return null;
            }
            var center = nearest.pos().getCenter();
            return new NavigationFix(center.x, center.y, center.z, true,
                    level.dimension().location(), "banner", NavigationFix.SourceKind.MAP_BANNER);
        }
    }
}
