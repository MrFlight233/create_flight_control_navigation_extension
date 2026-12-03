package com.create_flight_control.navigation_extension.mixin.client;

import ace.flight.navigation.NavigationProfileDefinition.CoordinateVariableReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Optional;

/**
 * 把飞控学界面里私有的路径点草稿暴露成可写访问器。
 *
 * <p>用 {@code targets = "...$UiPathDraft"} 字符串定位内部类：这样本类不必 import 任何 private
 * 内部类型，编译期也不会因为界面的私有实现变化而失败（运行期由 Mixin 做字段匹配）。</p>
 */
@Mixin(targets = "ace.flight.neoforge.client.NavigationProfileBuilderScreen$UiPathDraft")
public interface UiPathDraftAccess {

    @Accessor("x")
    @Mutable
    void fcnav$setX(String value);

    @Accessor("y")
    @Mutable
    void fcnav$setY(String value);

    @Accessor("z")
    @Mutable
    void fcnav$setZ(String value);

    @Accessor("xReference")
    Optional<CoordinateVariableReference> fcnav$getXReference();

    @Accessor("zReference")
    Optional<CoordinateVariableReference> fcnav$getZReference();

    @Accessor("xReference")
    @Mutable
    void fcnav$setXReference(Optional<CoordinateVariableReference> reference);

    @Accessor("yReference")
    @Mutable
    void fcnav$setYReference(Optional<CoordinateVariableReference> reference);

    @Accessor("zReference")
    @Mutable
    void fcnav$setZReference(Optional<CoordinateVariableReference> reference);
}
