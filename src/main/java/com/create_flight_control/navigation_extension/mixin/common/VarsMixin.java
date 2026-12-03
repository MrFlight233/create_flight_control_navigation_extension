package com.create_flight_control.navigation_extension.mixin.common;

import ace.flight.navigation.NavigationCoordinateVariables;
import ace.flight.navigation.NavigationProfileDefinition.AfnVariableComponent;
import ace.flight.navigation.NavigationProfileDefinition.CoordinateVariableReference;
import ace.flight.navigation.NavigationProfileDefinition.FcMapVariableReference;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 变量下拉框改名：绑定的是导航台时把 {@code fcmap.x/z} 显示成 {@code navtable.x/z}。
 *
 * <p>只改显示名，底层仍然是同一个 {@code FcMapVariableReference} —— 不新增 sealed 实现，
 * 也就不必碰飞控学的 permits 列表。</p>
 */
@Mixin(NavigationCoordinateVariables.class)
public abstract class VarsMixin {

    /** 用 {@code @Inject(RETURN)} 而不是 MixinExtras 的 {@code @ModifyReturnValue}：少一层依赖。 */
    @Inject(method = "displayName", at = @At("RETURN"), cancellable = true)
    private static void fcnav$renameForNavTable(CoordinateVariableReference reference,
                                                CallbackInfoReturnable<String> cir) {
        if (reference instanceof FcMapVariableReference fcMap && NavTableUtil.looksLikeNavTable(fcMap.source())) {
            if (fcMap.component() == AfnVariableComponent.X) {
                cir.setReturnValue("navtable.x");
            } else if (fcMap.component() == AfnVariableComponent.Z) {
                cir.setReturnValue("navtable.z");
            } else {
                cir.setReturnValue("navtable.value");
            }
        }
    }
}
