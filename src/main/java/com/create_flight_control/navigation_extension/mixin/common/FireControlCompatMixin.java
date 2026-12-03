package com.create_flight_control.navigation_extension.mixin.common;

import ace.flight.compat.firecontrol.FireControlMapCompat;
import ace.flight.navigation.FcMapSource;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让飞控学的"源是否可用"检查放行导航台源。
 *
 * <p>飞控学 {@code FireControlMapCompat.isAvailable} 内部有类名硬检查（只认火控显示器），
 * 导航台永远过不去。这里只把<b>这一个布尔</b>改掉，不动它内部的 ClassValue/反射层，
 * 因此真火控显示器的路径零污染。</p>
 */
@Mixin(FireControlMapCompat.class)
public abstract class FireControlCompatMixin {

    @Inject(method = "isAvailable", at = @At("HEAD"), cancellable = true)
    private static void fcnav$allowNavTableSource(ServerLevel level, FcMapSource source,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (NavTableUtil.looksLikeNavTable(source)) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
