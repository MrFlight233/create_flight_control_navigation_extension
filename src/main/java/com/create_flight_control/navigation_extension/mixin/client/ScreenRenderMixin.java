package com.create_flight_control.navigation_extension.mixin.client;

import com.create_flight_control.navigation_extension.client.NavPickerOverlay;
import com.create_flight_control.navigation_extension.client.NavPickerState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把「导航物品」模态画在整个屏幕的最上层。
 *
 * <p>入口选 {@code Screen.renderWithTooltip} 而不是配置屏幕自己的 {@code render}：
 * 1.21.1 的 tooltip 是延迟渲染的，在 {@code render()} 末尾才真正画出来 —— 早先挂在容器屏幕
 * {@code render} 的 TAIL 上，所以模态上面还会浮出底层控件的 tooltip（用户截图里那条
 * "移除变量：按住生成器"）。挂到 {@code renderWithTooltip} 的 TAIL 就在 tooltip 之后了。</p>
 */
@Mixin(Screen.class)
public abstract class ScreenRenderMixin {

    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void fcnav$renderPicker(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
                                    CallbackInfo ci) {
        if (!NavPickerState.open) {
            return;
        }
        NavPickerOverlay.render((Screen) (Object) this, graphics, mouseX, mouseY);
    }
}
