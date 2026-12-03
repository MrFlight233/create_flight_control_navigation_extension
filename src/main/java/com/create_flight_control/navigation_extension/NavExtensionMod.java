package com.create_flight_control.navigation_extension;

import com.create_flight_control.navigation_extension.client.ClientBootstrap;
import com.create_flight_control.navigation_extension.network.SetNavBaseYPayload;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

/**
 * 飞控学导航拓展 —— 入口。
 *
 * <p>本模组只解决"目标点"，控制全部交给飞控学自己。做两件事：</p>
 * <ol>
 *   <li><b>幽灵格快照</b>（客户端）：把导航物品的坐标一次性抄进路径点第一行偏移量；</li>
 *   <li><b>导航台实时绑定</b>（服务端权威）：工具枪绑定导航台 → 变量列表出现 {@code navtable.x/z}
 *       → 终端采样导航台目标并给"没有真实高度"的源提供"设定高度"。</li>
 * </ol>
 */
@Mod(NavExtensionMod.MODID)
public final class NavExtensionMod {

    public static final String MODID = "create_flight_control_navigation_extension";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NavExtensionMod(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::registerPayloads);
        // 自检：把混入目标类各加载一次（initialize=false，只触发类加载与混入应用）。
        // 混入签名/影子字段对不上时，会在这里立刻打日志，而不是等玩家把导航台摆进世界才发现。
        preload("ace.flight.block.NavigationTerminalBlockEntity");
        preload("ace.flight.block.NavigationProfileBuilderBlockEntity");
        preload("ace.flight.compat.firecontrol.FcMapToolGunBinding");
        preload("ace.flight.compat.firecontrol.FireControlMapCompat");
        preload("ace.flight.navigation.NavigationCoordinateVariables");
        preload("dev.simulated_team.simulated.content.blocks.nav_table.NavTableBlockEntity");
        if (FMLEnvironment.dist.isClient()) {
            preload("ace.flight.neoforge.client.NavigationProfileBuilderScreen");
            // 客户端专属接线（工具枪选中导航台的高亮框）。该类只在客户端分支被引用，
            // 专用服务端不会解析它，所以里面可以直接用 net.minecraft.client.* 的 API。
            ClientBootstrap.init();
        }
        LOGGER.info("[fc_nav_ext] 飞控学导航拓展已加载（幽灵格 + 导航台绑定）");
    }

    private static void preload(String className) {
        try {
            Class.forName(className, false, NavExtensionMod.class.getClassLoader());
        } catch (Throwable failure) {
            LOGGER.error("[fc_nav_ext] 混入目标 {} 加载失败（相关功能可能不生效）", className, failure);
        }
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(MODID).versioned("1");
        registrar.playToServer(SetNavBaseYPayload.TYPE, SetNavBaseYPayload.CODEC, SetNavBaseYPayload::handle);
    }
}
