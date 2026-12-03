package com.create_flight_control.navigation_extension.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * 读 vanilla {@code Screen} 的保护成员。
 *
 * <p>为什么不直接 {@code @Shadow} / {@code @Invoker}：这些成员声明在父类 {@code Screen} 上，
 * 而我们的 Mixin 目标是 {@code NavigationProfileBuilderScreen} —— Mixin 只在<b>目标类自身</b>里找成员，
 * 找不到就抛 {@code @Shadow field leftPos was not located in the target class ... No refMap loaded}
 * 或 {@code could not find any targets matching 'removed'}。
 * 改成给声明者（vanilla 基类）加 {@code @Accessor}/{@code @Invoker}，再用强转访问。</p>
 */
@Mixin(Screen.class)
public interface ScreenAccess {

    @Accessor("font")
    Font fcnav$font();

    @Accessor("minecraft")
    Minecraft fcnav$minecraft();

    /** {@code addRenderableWidget} 擦除后的签名是 {@code (GuiEventListener) -> GuiEventListener}。 */
    @Invoker("addRenderableWidget")
    GuiEventListener fcnav$addRenderableWidget(GuiEventListener widget);

    /** 屏幕上的所有控件 —— 打开模态时逐个隐藏，避免底下的按钮/输入框被点到。 */
    @Accessor("children")
    List<GuiEventListener> fcnav$children();
}
