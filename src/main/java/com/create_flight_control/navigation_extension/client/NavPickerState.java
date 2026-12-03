package com.create_flight_control.navigation_extension.client;

import com.create_flight_control.navigation_extension.nav.NavigationFix;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 「导航物品」模态的客户端状态。
 *
 * <p>放在静态字段而不是 {@code @Unique} 注入字段里，是因为绘制挂在 {@code Screen.renderWithTooltip}
 * 上、输入挂在配置屏幕自己声明的 {@code mouseClicked} 上，两者分属不同混入类。</p>
 */
public final class NavPickerState {

    /** 模态是否打开。底下的控件与提示都会据此让路。 */
    public static boolean open;

    /** 幽灵格里展示的物品副本（只用于显示与解析，不参与任何容器交互）。 */
    public static ItemStack picked = ItemStack.EMPTY;

    /** 解析结果；null 表示"认不出 / 还没有目标"。 */
    @Nullable
    public static NavigationFix pickedFix;

    /** 模态里被选中的背包格（-1 表示没选）。 */
    public static int selectedSlot = -1;

    /** 按下鼠标时落在哪个背包格（拖拽的来源），-1 表示没有。 */
    public static int dragArmedSlot = -1;

    private NavPickerState() {
    }

    public static void reset() {
        open = false;
        picked = ItemStack.EMPTY;
        pickedFix = null;
        selectedSlot = -1;
        dragArmedSlot = -1;
    }

    public static void clearPicked() {
        picked = ItemStack.EMPTY;
        pickedFix = null;
        selectedSlot = -1;
        dragArmedSlot = -1;
    }
}
