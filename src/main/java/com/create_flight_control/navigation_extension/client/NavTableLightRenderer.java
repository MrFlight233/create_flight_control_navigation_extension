package com.create_flight_control.navigation_extension.client;

import ace.flight.compat.firecontrol.FcMapToolGunBinding;
import ace.flight.item.FlightControlToolGunItem;
import ace.flight.navigation.FcMapSource;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 工具枪选中导航台后的高亮框。
 *
 * <p>飞控学自己只给"火控显示器"画选中框（{@code ace.flight.neoforge.client.ToolGunLinkVisualization}，
 * 走 {@code net.createmod.catnip.outliner.Outliner} 的槽位机制），导航台不在它的识别范围里，
 * 所以选了导航台以后手上什么都没有 —— 这里补一个同色系的线框。</p>
 *
 * <p>判据：手持 {@link FlightControlToolGunItem} + 枪上 {@code SELECTION_TAG} 里存的源是导航台源
 * （UUID 版本位 = 7，见 {@link NavTableUtil}）+ 源所在维度与当前维度一致。纯客户端，不读服务端数据。</p>
 */
public final class NavTableLightRenderer {

    private NavTableLightRenderer() {
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        FcMapSource source = selectedNavTable(mc);
        if (source == null || !source.dimension().equals(mc.level.dimension().location())) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        AABB box = new AABB(source.position()).inflate(0.02D).move(-camera.x, -camera.y, -camera.z);

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        // 略偏青的高亮，和飞控学给火控显示器的选中色区分，避免玩家误认
        LevelRenderer.renderLineBox(pose, lines, box, 0.45F, 0.92F, 1.0F, 1.0F);
        buffers.endBatch(RenderType.lines());
    }

    /** 手上（主手或副手）的工具枪是否正选中着一台导航台；是就返回那个源。 */
    private static FcMapSource selectedNavTable(Minecraft mc) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = mc.player.getItemInHand(hand);
            if (!(stack.getItem() instanceof FlightControlToolGunItem)) {
                continue;
            }
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) {
                return null;
            }
            CompoundTag tag = data.copyTag();
            if (!tag.contains(FcMapToolGunBinding.SELECTION_TAG)) {
                return null;
            }
            FcMapSource source = FcMapSource.load(tag.getCompound(FcMapToolGunBinding.SELECTION_TAG));
            if (source != null && NavTableUtil.looksLikeNavTable(source)) {
                return source;
            }
            return null;
        }
        return null;
    }
}
