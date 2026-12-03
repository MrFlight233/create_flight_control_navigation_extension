package com.create_flight_control.navigation_extension.mixin.client;

import ace.flight.neoforge.client.NavigationProfileBuilderScreen;
import com.create_flight_control.navigation_extension.client.NavPickerOverlay;
import com.create_flight_control.navigation_extension.client.NavPickerState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 配置界面上的「导航物品」入口（用户 m02116 的反馈：按钮要放在路径点区域旁边，别扔到右上角）。
 *
 * <p>按钮位置：主面板内「路径点」这一行的右侧空白处（`leftPos + 120, topPos + 78, 150×18`），
 * 就是 X/Y/Z 输入行正上方；窗口太窄时夹到屏幕内。</p>
 *
 * <p>模态的绘制与状态都不在这里：绘制挂在 {@code Screen.renderWithTooltip}（{@link ScreenRenderMixin}），
 * 状态在 {@link NavPickerState}。本类只负责"按钮 + 把输入转给模态"。</p>
 */
@Mixin(NavigationProfileBuilderScreen.class)
public abstract class GhostSlotScreenMixin {

    @Unique
    @Nullable
    private Button fcnav$openButton;

    @Unique
    private Screen fcnav$screen() {
        return (Screen) (Object) this;
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void fcnav$resetState(CallbackInfo ci) {
        NavPickerState.reset();
        this.fcnav$openButton = null;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void fcnav$addOpenButton(CallbackInfo ci) {
        ContainerScreenAccess container = (ContainerScreenAccess) (Object) this;
        int x = container.fcnav$leftPos() + 120;
        int y = container.fcnav$topPos() + 78;
        int width = 150;
        // 面板比视口还大时 leftPos 可能是负数，这里夹一下保证按钮始终点得到
        x = Math.max(4, Math.min(x, Math.max(4, fcnav$screen().width - width - 4)));
        y = Math.max(4, Math.min(y, Math.max(4, fcnav$screen().height - 22)));
        Button button = Button.builder(
                        Component.translatable("fc_nav_extension.picker.open"),
                        b -> NavPickerOverlay.setOpen(true))
                .bounds(x, y, width, 18)
                .tooltip(Tooltip.create(Component.translatable("fc_nav_extension.picker.open.tip")))
                .build();
        ((ScreenAccess) (Object) this).fcnav$addRenderableWidget(button);
        this.fcnav$openButton = button;
    }

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void fcnav$syncButton(GuiGraphics graphics, float partialTick, int mouseX, int mouseY,
                                  CallbackInfo ci) {
        if (this.fcnav$openButton != null) {
            this.fcnav$openButton.visible = !NavPickerState.open;
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void fcnav$onClick(double mouseX, double mouseY, int button,
                               CallbackInfoReturnable<Boolean> cir) {
        if (!NavPickerState.open) {
            return;
        }
        // 模态期间的点击一律不进容器，避免误拿/误放
        NavPickerOverlay.mouseClicked(fcnav$screen(), mouseX, mouseY);
        cir.setReturnValue(Boolean.TRUE);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void fcnav$onKey(int keyCode, int scanCode, int modifiers,
                             CallbackInfoReturnable<Boolean> cir) {
        if (!NavPickerState.open) {
            return;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_E) {
            NavPickerOverlay.setOpen(false);
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
