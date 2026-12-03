package com.create_flight_control.navigation_extension.client;

import net.neoforged.neoforge.common.NeoForge;

/**
 * 客户端专用的接线点。
 *
 * <p>只被 {@code NavExtensionMod} 在 {@code FMLEnvironment.dist.isClient()} 分支里引用 ——
 * JVM 在那个分支执行前不会解析本类，所以专用服务端不会因为引用 {@code net.minecraft.client.*}
 * 而崩（这也是 NeoForge 推荐的 dist 隔离写法）。</p>
 */
public final class ClientBootstrap {

    private ClientBootstrap() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(NavTableLightRenderer::onRenderLevel);
    }
}
