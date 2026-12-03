package com.create_flight_control.navigation_extension.nav;

import com.chaosthedude.explorerscompass.ExplorersCompass;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 探险家指南针：只给结构的 X/Z。
 *
 * <p>结构高度不是一个确定值（地表/地下/悬空都可能），所以 {@code hasY=false}。</p>
 */
public final class ExplorersCompassSource implements NavigationSource {

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(ExplorersCompass.explorersCompass);
    }

    @Nullable
    @Override
    public NavigationFix resolve(ItemStack stack, Player player, Level level) {
        Integer state = stack.get(ExplorersCompass.COMPASS_STATE_COMPONENT);
        // 2 = FOUND：只有搜到结构之后才有坐标可用
        if (state == null || state != 2) {
            return null;
        }
        Integer x = stack.get(ExplorersCompass.FOUND_X_COMPONENT);
        Integer z = stack.get(ExplorersCompass.FOUND_Z_COMPONENT);
        if (x == null || z == null) {
            return null;
        }
        return NavigationFix.noY(x, z, "structure", NavigationFix.SourceKind.STRUCTURE);
    }
}
