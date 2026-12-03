package com.create_flight_control.navigation_extension.mixin.client;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读 vanilla {@code AbstractContainerScreen} 的保护成员。
 *
 * <p>这些字段声明在父类上，对 {@code NavigationProfileBuilderScreen} 做 {@code @Shadow} 会抛
 * "field was not located in the target class ... No refMap loaded"，所以给声明者加访问器。</p>
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {

    @Accessor("leftPos")
    int fcnav$leftPos();

    @Accessor("topPos")
    int fcnav$topPos();

    @Accessor("menu")
    AbstractContainerMenu fcnav$menu();

    /**
     * 鼠标当前悬停的容器格子（每帧由 {@code render} 更新）。
     *
     * <p>"从背包拖一件物品到幽灵格"就是靠它实现的：按下时记住这个格子，物品始终留在背包里，
     * 既不经过容器点击，也不会被真的拿走。</p>
     */
    @Accessor("hoveredSlot")
    Slot fcnav$hoveredSlot();
}
