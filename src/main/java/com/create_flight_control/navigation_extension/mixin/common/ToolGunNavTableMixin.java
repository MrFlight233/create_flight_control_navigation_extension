package com.create_flight_control.navigation_extension.mixin.common;

import ace.flight.compat.firecontrol.FcMapToolGunBinding;
import ace.flight.block.NavigationProfileBuilderBlockEntity;
import ace.flight.navigation.FcMapSource;
import com.create_flight_control.navigation_extension.util.NavStructure;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 工具枪：右键导航台取源，右键导航台生成器绑定。
 *
 * <p>两个分支都自己构造 {@link FcMapSource} 并直接调公开的 {@code bindFcMapSource}，
 * 绕开飞控学 {@code capture/sample/resolve} 里那套"只认火控显示器"的硬编码。</p>
 *
 * <p>sourceId 由 {@code 维度 + 坐标} 派生（version 位强制 7），因此同一个导航台每次绑定
 * 都得到同一个 id，不需要往方块实体里存任何东西。</p>
 */
@Mixin(FcMapToolGunBinding.class)
public abstract class ToolGunNavTableMixin {

    private static final String PREFIX = "fc_nav_extension.";

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private static void fcnav$onUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        var player = context.getPlayer();
        if (player == null) {
            return;
        }
        var level = context.getLevel();
        ItemStack gun = context.getItemInHand();
        CustomData data = gun.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        var be = level.getBlockEntity(context.getClickedPos());

        // 分支 A：右键导航台 → 把这个导航台设成"选中的源"
        if (be instanceof NavTableBlockEntity nav) {
            if (!player.mayBuild() || !(level instanceof ServerLevel server)) {
                return;
            }
            FcMapSource source = fcnav$buildSource(server, nav);
            var tag = data.copyTag();
            boolean deselect = tag.contains(FcMapToolGunBinding.SELECTION_TAG)
                    && source.save().equals(tag.getCompound(FcMapToolGunBinding.SELECTION_TAG));
            if (deselect) {
                tag.remove(FcMapToolGunBinding.SELECTION_TAG);
            } else {
                tag.put(FcMapToolGunBinding.SELECTION_TAG, source.save());
            }
            gun.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.displayClientMessage(Component.translatable(PREFIX + (deselect ? "toolgun.deselected" : "toolgun.selected")), true);
            cir.setReturnValue(InteractionResult.CONSUME);
            return;
        }

        // 分支 B：右键导航台生成器 → 把选中的导航台源绑上去（潜行解绑）
        if (be instanceof NavigationProfileBuilderBlockEntity builder
                && data.copyTag().contains(FcMapToolGunBinding.SELECTION_TAG)) {
            var tag = data.copyTag();
            FcMapSource source = FcMapSource.load(tag.getCompound(FcMapToolGunBinding.SELECTION_TAG));
            if (!NavTableUtil.looksLikeNavTable(source)) {
                return;
            }
            if (player.isShiftKeyDown()) {
                builder.bindFcMapSource(null);
                tag.remove(FcMapToolGunBinding.SELECTION_TAG);
                gun.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                player.displayClientMessage(Component.translatable(PREFIX + "toolgun.unlinked"), true);
            } else {
                builder.bindFcMapSource(source);
                player.displayClientMessage(Component.translatable(PREFIX + "toolgun.linked"), true);
            }
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }

    private static FcMapSource fcnav$buildSource(ServerLevel level, NavTableBlockEntity nav) {
        var dimension = level.dimension().location();
        // 位置就是导航台自己的方块坐标：子空间里的方块实体同样挂在主 ServerLevel 上，
        // 飞控学取火控显示器（FireControlMapCompat.resolve）用的也是同一个取法。
        // structureId 只用来记住"绑定时刻它在哪台载具上"，之后用来判断有没有被搬走。
        return new FcMapSource(dimension, nav.getBlockPos(), NavStructure.structureId(level, nav),
                NavTableUtil.sourceIdFor(dimension, nav.getBlockPos()));
    }
}
