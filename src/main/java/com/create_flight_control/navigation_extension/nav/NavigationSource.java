package com.create_flight_control.navigation_extension.nav;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 一类能被幽灵格识别的导航物品。实现必须无副作用：不消耗物品、不发包、不写 NBT。 */
public interface NavigationSource {

    boolean accepts(ItemStack stack);

    /** 解析失败返回 {@code null}（例如指南针还没搜到结构）。 */
    @Nullable
    NavigationFix resolve(ItemStack stack, Player player, Level level);
}
