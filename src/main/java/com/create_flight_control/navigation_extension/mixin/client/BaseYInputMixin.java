package com.create_flight_control.navigation_extension.mixin.client;

import ace.flight.block.NavigationProfileBuilderMenu;
import ace.flight.item.NavigationProfileItem;
import ace.flight.navigation.FcMapSource;
import ace.flight.navigation.NavigationProfileDefinition.CoordinateVariableReference;
import ace.flight.navigation.NavigationProfileDefinition.FcMapVariableReference;
import ace.flight.neoforge.client.NavigationProfileBuilderScreen;
import com.create_flight_control.navigation_extension.NavExtensionMod;
import com.create_flight_control.navigation_extension.client.NavPickerState;
import com.create_flight_control.navigation_extension.network.NavBaseYStore;
import com.create_flight_control.navigation_extension.network.SetNavBaseYPayload;
import com.create_flight_control.navigation_extension.util.NavTableUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 第二行 Y 的"设定高度"输入框 —— <b>按路径点</b>存（M2 决策 A）。
 *
 * <p>出现时机（用户 m01581 的要求）：<b>只有当前路径点的 X 或 Z 第二行选中了导航台变量时</b>，
 * 才把该点 Y 的变量选择框（原生 {@code yVariableInput}，位于 {@code leftPos+118, topPos+144, 73×20}）
 * 整个换成设定高度输入框，并且不再画变量下拉，只留 tooltip。</p>
 *
 * <p>其余时候这个输入框完全不可见，Y 的变量选择框照原生工作。</p>
 *
 * <p>Store/网络语义：改动即时发到服务端落到配置卡上（{@code fc_nav_ext:base_y}，按点索引）；
 * 用了导航台变量却没填高度的点会阻塞 {@code Apply} 并在聊天栏说明是第几个点；
 * 新点没有值时先用导航台自身高度预填 —— 避免"默认 0 → 一飞就撞地"。</p>
 */
@Mixin(NavigationProfileBuilderScreen.class)
public abstract class BaseYInputMixin {

    /** 与原生 Y 变量选择框完全重合的位置（{@code COORDINATE_VARIABLE_Y=144}、{@code COORDINATE_FIELD_WIDTH=73}）。 */
    @Unique
    private static final int FCNav$BOX_X = 118;
    @Unique
    private static final int FCNav$BOX_Y = 144;
    @Unique
    private static final int FCNav$BOX_W = 73;
    @Unique
    private static final int FCNav$BOX_H = 20;

    // leftPos / topPos / font / minecraft 声明在父类上，@Shadow 找不到 → 走访问器。
    @Unique
    private int fcnav$left() {
        return ((ContainerScreenAccess) (Object) this).fcnav$leftPos();
    }

    @Unique
    private int fcnav$top() {
        return ((ContainerScreenAccess) (Object) this).fcnav$topPos();
    }

    @Unique
    private Font fcnav$font() {
        return ((ScreenAccess) (Object) this).fcnav$font();
    }

    @Unique
    private Minecraft fcnav$mc() {
        return ((ScreenAccess) (Object) this).fcnav$minecraft();
    }

    @Unique
    private final Map<Integer, Double> fcnav$baseY = new HashMap<>();

    @Unique
    @Nullable
    private EditBox fcnav$box;

    @Unique
    private boolean fcnav$warnedMissing;

    @Unique
    private boolean fcnav$warnedYVariable;

    /** 原生 Y 变量下拉字段（私有内部类类型，只能反射拿）。 */
    @Unique
    private static Field FCNav$Y_VARIABLE_INPUT;

    /** Y 变量框被挪走之前的原始位置（挪回来时用）。 */
    @Unique
    private static int[] FCNav$Y_INPUT_HOME;

    @Unique
    private BuilderScreenAccess fcnav$access() {
        return (BuilderScreenAccess) (Object) this;
    }

    @Unique
    private FcMapSource fcnav$source() {
        return fcnav$access().fcnav$fcMapSource();
    }

    @Unique
    @Nullable
    private NavigationProfileBuilderMenu fcnav$menu() {
        var menu = ((ContainerScreenAccess) (Object) this).fcnav$menu();
        return menu instanceof NavigationProfileBuilderMenu builderMenu ? builderMenu : null;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void fcnav$addBaseYBox(CallbackInfo ci) {
        fcnav$loadFromCard();
        EditBox box = new EditBox(fcnav$font(),
                fcnav$left() + FCNav$BOX_X, fcnav$top() + FCNav$BOX_Y, FCNav$BOX_W, FCNav$BOX_H,
                Component.translatable("fc_nav_extension.base_y"));
        box.setMaxLength(12);
        box.setTooltip(Tooltip.create(Component.translatable("fc_nav_extension.base_y.tip")));
        box.setResponder(this::fcnav$commit);
        ((ScreenAccess) (Object) this).fcnav$addRenderableWidget(box);
        fcnav$box = box;
        fcnav$syncVisibility();
        fcnav$syncBox();
    }

    /**
     * 每帧同步"这一个点该显示设定高度、还是显示原生 Y 变量选择框"。
     *
     * <p>放在 {@code renderBg} 的 TAIL：此时 {@code init} 早已完成、控件都建好了；
     * 而 {@code renderBg} 也可能被上游按帧调用，正好当刷新点用。</p>
     */
    @Inject(method = "renderBg", at = @At("TAIL"))
    private void fcnav$renderSyncVisibility(GuiGraphics graphics, float partialTick, int mouseX, int mouseY,
                                            CallbackInfo ci) {
        fcnav$syncVisibility();
        EditBox box = this.fcnav$box;
        if (box != null && box.visible) {
            // 原生屏幕是"手动"逐个绘制那些滚动选择框的（不走 Screen 的控件循环），
            // 光把 visible 设成 false 挡不住它 —— 它会从我们的输入框底下透出来。
            // 所以再铺一层不透明底板，保证这里是"替换"而不是"叠加"。
            ContainerScreenAccess container = (ContainerScreenAccess) (Object) this;
            int x = container.fcnav$leftPos() + 116;
            int y = container.fcnav$topPos() + 142;
            graphics.fill(x, y, x + 77, y + 22, 0xFF1E1E1E);
        }
    }

    @Unique
    private void fcnav$syncVisibility() {
        EditBox box = this.fcnav$box;
        if (box == null) {
            return;
        }
        boolean navMode = fcnav$navMode();
        box.visible = navMode;
        box.active = navMode;

        AbstractWidget yVariable = fcnav$yVariableWidget();
        if (yVariable != null) {
            // Y 的变量选择框与我们的输入框位置完全重合：要么它、要么我们，不能同时出现。
            // 除了 visible，还要把它挪到屏幕外 —— 原生屏幕并不检查 visible 就调 render。
            if (navMode) {
                if (FCNav$Y_INPUT_HOME == null) {
                    FCNav$Y_INPUT_HOME = new int[]{yVariable.getX(), yVariable.getY()};
                }
                yVariable.visible = false;
                yVariable.active = false;
                yVariable.setX(-10000);
                yVariable.setY(-10000);
            } else {
                if (FCNav$Y_INPUT_HOME != null) {
                    yVariable.setX(FCNav$Y_INPUT_HOME[0]);
                    yVariable.setY(FCNav$Y_INPUT_HOME[1]);
                }
                yVariable.visible = true;
                yVariable.active = true;
            }
        }
        if (navMode) {
            fcnav$syncBox();
        }
    }

    /**
     * 取原生那个 Y 变量选择框。
     *
     * <p>不能用 {@code @Accessor}：Mixin 的访问器按"返回类型"拼描述符，
     * 而该字段的声明类型是私有内部类 {@code NavigationProfileBuilderScreen$ConsumingSelectionScrollInput}，
     * 我们既不能引用它的类型，改成 {@code AbstractWidget} 又会因为描述符不匹配而注入失败
     * （实测报 {@code No candidates were found matching yVariableInput:AbstractWidget}）。
     * 所以这里走一次反射；拿不到就当没有，不影响其它功能。</p>
     */
    @Unique
    private AbstractWidget fcnav$yVariableWidget() {
        try {
            if (FCNav$Y_VARIABLE_INPUT == null) {
                Field field = NavigationProfileBuilderScreen.class.getDeclaredField("yVariableInput");
                field.setAccessible(true);
                FCNav$Y_VARIABLE_INPUT = field;
            }
            Object value = FCNav$Y_VARIABLE_INPUT.get(this);
            return value instanceof AbstractWidget widget ? widget : null;
        } catch (Throwable failure) {
            if (!fcnav$warnedYVariable) {
                fcnav$warnedYVariable = true;
                NavExtensionMod.LOGGER.warn("[fc_nav_ext] 取不到 NavigationProfileBuilderScreen.yVariableInput（{}），"
                        + "设定高度框会与 Y 变量下拉共存而不是替换它", failure.toString());
            }
            return null;
        }
    }

    /** 用导航台变量却没填高度的点会阻塞 Apply：明确失败，而不是按 0 层离地飞。 */
    @Inject(method = "isDraftValid", at = @At("RETURN"), cancellable = true)
    private void fcnav$blockApplyWithoutBaseY(CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || !NavTableUtil.looksLikeNavTable(fcnav$source())) {
            return;
        }
        int missing = fcnav$firstPointMissingBaseY();
        if (missing < 0) {
            return;
        }
        cir.setReturnValue(Boolean.FALSE);
        if (!fcnav$warnedMissing && fcnav$mc() != null && fcnav$mc().player != null) {
            fcnav$warnedMissing = true;
            fcnav$mc().player.displayClientMessage(
                    Component.translatable("fc_nav_extension.base_y.missing", missing + 1), false);
        }
    }

    /**
     * Apply 之前：把每个点的设定高度发给服务端，并把"由设定高度接管"的点的 Y 变量引用清掉。
     *
     * <p>清引用是必须的：Y 由我们覆盖写回，留一个 Y 变量只会让玩家以为它还在起作用。</p>
     */
    @Inject(method = "apply", at = @At("HEAD"))
    private void fcnav$flushBaseY(CallbackInfo ci) {
        int index = fcnav$access().fcnav$selectedIndex();
        Double value = fcnav$baseY.get(index);
        if (value != null) {
            PacketDistributor.sendToServer(new SetNavBaseYPayload(fcnav$containerId(), index, value));
        }
        List<Object> drafts = fcnav$access().fcnav$drafts();
        if (drafts == null) {
            return;
        }
        for (int i = 0; i < drafts.size(); i++) {
            if (!(drafts.get(i) instanceof UiPathDraftAccess access)) {
                continue;
            }
            boolean usesNav = fcnav$isNavRef(access.fcnav$getXReference())
                    || fcnav$isNavRef(access.fcnav$getZReference());
            if (usesNav) {
                access.fcnav$setYReference(Optional.empty());
            }
        }
    }

    @Unique
    private int fcnav$containerId() {
        NavigationProfileBuilderMenu menu = fcnav$menu();
        return menu == null ? -1 : menu.containerId;
    }

    /** 当前点是否"X 或 Z 用了导航台变量" —— 也就是该不该由设定高度接管 Y。 */
    @Unique
    private boolean fcnav$navMode() {
        if (NavPickerState.open) {
            // 模态期间底下不该有任何可见控件，避免与模态抢点击
            return false;
        }
        List<Object> drafts = fcnav$access().fcnav$drafts();
        int index = fcnav$access().fcnav$selectedIndex();
        if (drafts == null || index < 0 || index >= drafts.size()) {
            return false;
        }
        if (!(drafts.get(index) instanceof UiPathDraftAccess access)) {
            return false;
        }
        return fcnav$isNavRef(access.fcnav$getXReference()) || fcnav$isNavRef(access.fcnav$getZReference());
    }

    @Unique
    private void fcnav$commit(String raw) {
        int index = fcnav$access().fcnav$selectedIndex();
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            fcnav$baseY.remove(index);
            fcnav$warnedMissing = false;
            return;
        }
        try {
            double value = Double.parseDouble(text);
            if (Double.isFinite(value) && Math.abs(value) <= 30_000_000.0D) {
                fcnav$baseY.put(index, value);
                fcnav$warnedMissing = false;
                PacketDistributor.sendToServer(new SetNavBaseYPayload(fcnav$containerId(), index, value));
            }
        } catch (NumberFormatException ignored) {
            // 正在输入 "1." / "-" 这类中间态：等用户输完再说
        }
    }

    @Unique
    private void fcnav$syncBox() {
        EditBox box = this.fcnav$box;
        if (box == null || box.isFocused()) {
            return;
        }
        int index = fcnav$access().fcnav$selectedIndex();
        Double value = fcnav$baseY.get(index);
        if (value == null) {
            double prefill = fcnav$prefillHeight();
            if (!Double.isNaN(prefill)) {
                value = prefill;
                fcnav$baseY.put(index, value);
            }
        }
        box.setValue(value == null ? "" : String.valueOf(Math.round(value * 100.0D) / 100.0D));
    }

    /**
     * 新点还没填高度时的预填值：优先导航台自身高度，其次沿用前一个点的值。
     *
     * <p>{@code getProjectedSelfPos()} 声明在航空气械的 {@code VirtualBlockEntity} 里，而那个类所在的
     * 子空间模组不在本地依赖里，直接调会让 javac 报"无法访问"。所以走一次反射（结果缓存，失败只记一次）。</p>
     */
    @Unique
    private double fcnav$prefillHeight() {
        FcMapSource source = fcnav$source();
        if (!NavTableUtil.looksLikeNavTable(source)) {
            return Double.NaN;
        }
        if (fcnav$mc() != null && fcnav$mc().level != null) {
            var be = fcnav$mc().level.getBlockEntity(source.position());
            if (be != null) {
                Double own = fcnav$projectedHeight(be);
                if (own != null) {
                    return own;
                }
            }
        }
        int index = fcnav$access().fcnav$selectedIndex();
        for (int i = index - 1; i >= 0; i--) {
            Double previous = fcnav$baseY.get(i);
            if (previous != null) {
                return previous;
            }
        }
        return Double.NaN;
    }

    @Unique
    @Nullable
    private static Method fcnav$projectedSelfPos;

    @Unique
    private static boolean fcnav$projectedSelfPosProbed;

    @Unique
    @Nullable
    private static Double fcnav$projectedHeight(Object blockEntity) {
        if (blockEntity == null) {
            return null;
        }
        Class<?> type = blockEntity.getClass();
        if (!type.getName().endsWith(".nav_table.NavTableBlockEntity")) {
            return null;
        }
        try {
            if (!fcnav$projectedSelfPosProbed) {
                fcnav$projectedSelfPosProbed = true;
                fcnav$projectedSelfPos = type.getMethod("getProjectedSelfPos");
            }
            if (fcnav$projectedSelfPos == null) {
                return null;
            }
            Object value = fcnav$projectedSelfPos.invoke(blockEntity);
            if (value instanceof net.minecraft.world.phys.Vec3 vec) {
                return vec.y;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            fcnav$projectedSelfPos = null;
        }
        return null;
    }

    /** 打开界面时把配置卡上已有的按点高度读进本地草稿（服务端权威值，客户端只做显示）。 */
    @Unique
    private void fcnav$loadFromCard() {
        ItemStack card = ItemStack.EMPTY;
        NavigationProfileBuilderMenu menu = fcnav$menu();
        if (menu != null) {
            for (var slot : menu.slots) {
                if (NavigationProfileItem.isNavigationProfile(slot.getItem())) {
                    card = slot.getItem();
                    break;
                }
            }
        }
        if (card.isEmpty()) {
            return;
        }
        double[] stored = NavBaseYStore.readAll(card);
        for (int i = 0; i < stored.length; i++) {
            if (!Double.isNaN(stored[i])) {
                fcnav$baseY.put(i, stored[i]);
            }
        }
    }

    @Unique
    private int fcnav$firstPointMissingBaseY() {
        List<Object> drafts = fcnav$access().fcnav$drafts();
        if (drafts == null) {
            return -1;
        }
        for (int i = 0; i < drafts.size(); i++) {
            if (!(drafts.get(i) instanceof UiPathDraftAccess access)) {
                continue;
            }
            boolean usesNav = fcnav$isNavRef(access.fcnav$getXReference())
                    || fcnav$isNavRef(access.fcnav$getZReference());
            if (usesNav && fcnav$baseY.get(i) == null) {
                return i;
            }
        }
        return -1;
    }

    @Unique
    private static boolean fcnav$isNavRef(Optional<CoordinateVariableReference> ref) {
        return ref != null && ref.isPresent()
                && ref.get() instanceof FcMapVariableReference fcMap
                && NavTableUtil.looksLikeNavTable(fcMap.source());
    }
}
