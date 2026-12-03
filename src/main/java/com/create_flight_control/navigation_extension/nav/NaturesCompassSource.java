package com.create_flight_control.navigation_extension.nav;

import com.chaosthedude.naturescompass.NaturesCompass;
import com.chaosthedude.naturescompass.items.NaturesCompassItem;
import com.chaosthedude.naturescompass.util.CompassState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 自然罗盘：只给生物群系命中的 X/Z（生物群系是二维概念，没有高度）。 */
public final class NaturesCompassSource implements NavigationSource {

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(NaturesCompass.naturesCompass);
    }

    @Nullable
    @Override
    public NavigationFix resolve(ItemStack stack, Player player, Level level) {
        if (!(stack.getItem() instanceof NaturesCompassItem item)) {
            return null;
        }
        if (item.getState(stack) != CompassState.FOUND) {
            return null;
        }
        int x = item.getFoundBiomeX(stack);
        int z = item.getFoundBiomeZ(stack);
        return NavigationFix.noY(x, z, "biome", NavigationFix.SourceKind.BIOME);
    }
}
