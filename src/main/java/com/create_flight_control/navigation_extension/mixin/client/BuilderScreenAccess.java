package com.create_flight_control.navigation_extension.mixin.client;

import ace.flight.navigation.FcMapSource;
import ace.flight.neoforge.client.NavigationProfileBuilderScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.function.Consumer;

/**
 * 生成器界面<b>自己声明</b>的私有成员访问入口。
 *
 * <p>{@code @Accessor} / {@code @Invoker} 只能在<b>接口</b> Mixin 里声明（Mixin 在应用阶段才检查这一点，
 * 写成 class Mixin 会编译通过、运行时抛错），所以单独开一个接口 Mixin；
 * 几个屏幕 Mixin 一律通过 {@code ((BuilderScreenAccess) (Object) this)} 取用。</p>
 *
 * <p>只放 {@code NavigationProfileBuilderScreen} <b>自身</b>声明的成员。父类声明的一律走
 * {@link ContainerScreenAccess}（leftPos/topPos/menu/hoveredSlot）与 {@link ScreenAccess}（font/minecraft/addRenderableWidget/children）——
 * Mixin 不会到父类里找 {@code @Accessor}/{@code @Invoker}/{@code @Shadow} 的成员。</p>
 */
@Mixin(NavigationProfileBuilderScreen.class)
public interface BuilderScreenAccess {

    @Accessor("selectedPathIndex")
    int fcnav$selectedIndex();

    @Accessor("pathDrafts")
    List<Object> fcnav$drafts();

    @Accessor("fcMapSource")
    FcMapSource fcnav$fcMapSource();

    // 注意：这里<b>不要</b>给字段 yVariableInput 写 @Accessor。该字段的声明类型是私有内部类
    // NavigationProfileBuilderScreen$ConsumingSelectionScrollInput，Mixin 的访问器按"返回类型"拼描述符，
    // 写成 AbstractWidget 会因描述符不匹配而注入失败（实测 No candidates were found matching
    // yVariableInput:AbstractWidget），而内部类类型我们又引用不到。BaseYInputMixin 改走一次反射。

    /**
     * {@code setCurrentPathValue(Consumer<UiPathDraft>)} 的泛型擦除后就是 {@code Consumer}，
     * 所以用 {@code Consumer<Object>} 声明，调用处再对参数做 {@code UiPathDraftAccess} 强转。
     */
    @Invoker("setCurrentPathValue")
    void fcnav$setCurrentPathValue(Consumer<Object> setter);
}
