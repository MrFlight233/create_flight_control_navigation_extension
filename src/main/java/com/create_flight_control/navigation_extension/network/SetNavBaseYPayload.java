package com.create_flight_control.navigation_extension.network;

import com.create_flight_control.navigation_extension.NavExtensionMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：把某个路径点的设定高度写进配置卡的 CUSTOM_DATA。
 *
 * <p>带 {@code pointIndex} 是技术评审 1.1 的结论：界面是每点一个输入框，
 * 存储就必须每点一个数，且 payload 必须能定位到点，否则"写到最后一次编辑的点上"。</p>
 */
public record SetNavBaseYPayload(int containerId, int pointIndex, double baseY) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SetNavBaseYPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(NavExtensionMod.MODID, "set_nav_base_y"));

    public static final StreamCodec<FriendlyByteBuf, SetNavBaseYPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.containerId());
                buf.writeVarInt(payload.pointIndex());
                buf.writeDouble(payload.baseY());
            },
            buf -> new SetNavBaseYPayload(buf.readVarInt(), buf.readVarInt(), buf.readDouble()));

    @Override
    public Type<SetNavBaseYPayload> type() {
        return TYPE;
    }

    public static void handle(SetNavBaseYPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                NavBaseYStore.record(player, payload.containerId(), payload.pointIndex(), payload.baseY());
            }
        });
    }
}
