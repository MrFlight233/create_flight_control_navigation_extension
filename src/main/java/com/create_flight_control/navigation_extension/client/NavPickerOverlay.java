package com.create_flight_control.navigation_extension.client;

import ace.flight.block.NavigationProfileBuilderMenu;
import ace.flight.neoforge.client.NavigationProfileBuilderScreen;
import com.create_flight_control.navigation_extension.mixin.client.BuilderScreenAccess;
import com.create_flight_control.navigation_extension.mixin.client.ContainerScreenAccess;
import com.create_flight_control.navigation_extension.mixin.client.UiPathDraftAccess;
import com.create_flight_control.navigation_extension.nav.NavigationFix;
import com.create_flight_control.navigation_extension.nav.NavigationSourceRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 「导航物品」模态：幽灵格 + 背包 + 解析结果。
 *
 * <p>为什么模态里自带一个背包网格：配置屏幕的面板是 500×498，在常见窗口下比视口还大，
 * 玩家的物品栏根本不在可见范围内（这也是原来"点开界面就够不到背包"的根因）。所以模态里
 * <b>自己画一份只读背包</b>（3 行 + 快捷栏），点一下就选中，按住拖到左边幽灵格也一样——
 * 物品始终留在背包里，不经过容器点击，不会拿走也不会复制。</p>
 *
 * <p>绘制入口是 {@code Screen.renderWithTooltip} 的 TAIL（见 {@code ScreenRenderMixin}），
 * 这样连底层界面延迟渲染的 tooltip 也会被盖住。</p>
 */
public final class NavPickerOverlay {

    private static final int W = 268;
    private static final int H = 244;
    private static final int SLOT = 24;
    private static final int CELL = 18;
    private static final int COLS = 9;
    private static final int BTN_W = 52;
    private static final int BTN_H = 18;

    private NavPickerOverlay() {
    }

    // ── 绘制 ─────────────────────────────────────────────────────────────────

    public static void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (!NavPickerState.open) {
            return;
        }
        pollDrag(screen, mouseX, mouseY);

        Font font = Minecraft.getInstance().font;
        int px = px(screen);
        int py = py(screen);

        // 很暗的遮罩：背后的界面不该再抢注意力（原来 0x90 太淡，看着像"两个界面叠在一起"）
        graphics.fill(0, 0, screen.width, screen.height, 0xE6000000);
        graphics.fill(px - 1, py - 1, px + W + 1, py + H + 1, 0xFF0A0A0A);
        graphics.fill(px, py, px + W, py + H, 0xFF2E2E2E);

        graphics.drawString(font, Component.translatable("fc_nav_extension.picker.title"),
                px + 10, py + 9, 0xFFE8E8E8, false);
        graphics.drawString(font, "x", px + W - 14, py + 8, 0xFFC0C0C0, false);

        // 幽灵格
        int sx = slotX(screen);
        int sy = slotY(screen);
        graphics.fill(sx - 1, sy - 1, sx + SLOT + 1, sy + SLOT + 1, 0xFF6E6E6E);
        graphics.fill(sx, sy, sx + SLOT, sy + SLOT, 0xFF3A3A3A);
        if (!NavPickerState.picked.isEmpty()) {
            graphics.renderItem(NavPickerState.picked, sx + 4, sy + 4);
            graphics.renderItemDecorations(font, NavPickerState.picked, sx + 4, sy + 4);
        }

        // 右边：解析结果，或使用说明
        int lineY = sy + 1;
        for (Component line : infoLines(screen)) {
            graphics.drawString(font, line, sx + SLOT + 10, lineY, 0xFFCFCFCF, false);
            lineY += 11;
        }

        // 背包（只读副本）
        graphics.drawString(font, Component.translatable("fc_nav_extension.picker.inventory"),
                gridX(screen), gridY(screen) - 12, 0xFF9FA9B3, false);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < COLS; col++) {
                    drawCell(graphics, font, mc, gridX(screen) + col * CELL, gridY(screen) + row * CELL,
                            9 + row * COLS + col, mouseX, mouseY);
                }
            }
            for (int col = 0; col < COLS; col++) {
                drawCell(graphics, font, mc, gridX(screen) + col * CELL, hotbarY(screen),
                        col, mouseX, mouseY);
            }
        }

        graphics.drawString(font, Component.translatable("fc_nav_extension.picker.hint"),
                px + 12, py + 186, 0xFF8A8A8A, false);

        boolean canApply = NavPickerState.pickedFix != null;
        drawButton(graphics, font, applyX(screen), btnY(screen),
                Component.translatable("fc_nav_extension.picker.apply"), canApply,
                canApply && inRect(mouseX, mouseY, applyX(screen), btnY(screen), BTN_W, BTN_H));
        boolean hasItem = !NavPickerState.picked.isEmpty();
        drawButton(graphics, font, removeX(screen), btnY(screen),
                Component.translatable("fc_nav_extension.picker.remove"), hasItem,
                hasItem && inRect(mouseX, mouseY, removeX(screen), btnY(screen), BTN_W, BTN_H));
        drawButton(graphics, font, closeX(screen), btnY(screen),
                Component.translatable("fc_nav_extension.picker.close"), true,
                inRect(mouseX, mouseY, closeX(screen), btnY(screen), BTN_W, BTN_H));

        // 悬停提示
        int hovered = slotAt(screen, mouseX, mouseY);
        if (hovered >= 0 && mc.player != null) {
            ItemStack hoveredStack = mc.player.getInventory().getItem(hovered);
            if (!hoveredStack.isEmpty()) {
                graphics.renderTooltip(font, hoveredStack, mouseX, mouseY);
            }
        } else if (hasItem && inRect(mouseX, mouseY, sx, sy, SLOT, SLOT)) {
            graphics.renderTooltip(font, NavPickerState.picked, mouseX, mouseY);
        } else if (inRect(mouseX, mouseY, sx, sy, SLOT, SLOT)) {
            graphics.renderTooltip(font, Component.translatable("fc_nav_extension.picker.slot.tip"),
                    mouseX, mouseY);
        }
    }

    private static void drawCell(GuiGraphics graphics, Font font, Minecraft mc, int x, int y, int invSlot,
                                 int mouseX, int mouseY) {
        boolean selected = NavPickerState.selectedSlot == invSlot;
        boolean hovered = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
        int background = selected ? 0xFF4E7A9E : (hovered ? 0xFF4A4A4A : 0xFF3A3A3A);
        graphics.fill(x, y, x + CELL, y + CELL, background);
        if (mc.player == null) {
            return;
        }
        ItemStack stack = mc.player.getInventory().getItem(invSlot);
        if (!stack.isEmpty()) {
            graphics.renderItem(stack, x + 1, y + 1);
            graphics.renderItemDecorations(font, stack, x + 1, y + 1);
        }
    }

    private static void drawButton(GuiGraphics graphics, Font font, int x, int y, Component label,
                                   boolean enabled, boolean hovered) {
        int background = !enabled ? 0xFF3A3A3A : (hovered ? 0xFF4E7A9E : 0xFF3F4A55);
        graphics.fill(x, y, x + BTN_W, y + BTN_H, background);
        int color = enabled ? 0xFFEDEDED : 0xFF707070;
        graphics.drawString(font, label, x + (BTN_W - font.width(label)) / 2, y + 5, color, false);
    }

    private static List<Component> infoLines(Screen screen) {
        List<Component> lines = new ArrayList<>(6);
        if (NavPickerState.picked.isEmpty()) {
            // 没有物品时给使用说明，而不是拿占位数据充数
            lines.add(Component.translatable("fc_nav_extension.picker.help.1"));
            lines.add(Component.translatable("fc_nav_extension.picker.help.2"));
            lines.add(Component.translatable("fc_nav_extension.picker.help.3"));
            lines.add(Component.translatable("fc_nav_extension.picker.help.4"));
            return lines;
        }
        NavigationFix fix = NavPickerState.pickedFix;
        Component type;
        if (fix != null) {
            type = Component.literal(fix.label() + " / " + fix.kind().name());
        } else if (NavPickerState.picked.is(Items.MAP)) {
            type = Component.translatable("fc_nav_extension.picker.map_banner_only");
        } else if (NavigationSourceRegistry.recognized(NavPickerState.picked)) {
            type = Component.translatable("fc_nav_extension.picker.no_target");
        } else {
            type = Component.translatable("fc_nav_extension.picker.unsupported");
        }
        lines.add(Component.translatable("fc_nav_extension.picker.field.type", type));
        lines.add(Component.translatable("fc_nav_extension.picker.field.source",
                NavPickerState.picked.getHoverName()));
        if (fix == null) {
            return lines;
        }
        lines.add(Component.translatable("fc_nav_extension.picker.field.pos",
                format(fix.x()),
                fix.hasY() ? format(fix.y()) : Component.translatable("fc_nav_extension.picker.na"),
                format(fix.z())));
        Minecraft mc = Minecraft.getInstance();
        String dimension = fix.dimension() != null
                ? fix.dimension().toString()
                : (mc.level != null ? mc.level.dimension().location().toString() : "—");
        lines.add(Component.translatable("fc_nav_extension.picker.field.dim", dimension));
        lines.add(Component.translatable("fc_nav_extension.picker.field.has_y",
                Component.translatable(fix.hasY()
                        ? "fc_nav_extension.picker.yes"
                        : "fc_nav_extension.picker.no")));
        return lines;
    }

    // ── 输入 ─────────────────────────────────────────────────────────────────

    /** @return 是否消费了这次点击 */
    public static boolean mouseClicked(Screen screen, double mouseX, double mouseY) {
        if (!NavPickerState.open) {
            return false;
        }
        int slot = slotAt(screen, mouseX, mouseY);
        if (slot >= 0) {
            NavPickerState.dragArmedSlot = slot;
            pick(screen, slot);
            return true;
        }
        if (inRect(mouseX, mouseY, slotX(screen), slotY(screen), SLOT, SLOT)) {
            if (NavPickerState.dragArmedSlot >= 0) {
                pick(screen, NavPickerState.dragArmedSlot);
            }
            return true;
        }
        if (inRect(mouseX, mouseY, applyX(screen), btnY(screen), BTN_W, BTN_H)) {
            applyPicked(screen);
        } else if (inRect(mouseX, mouseY, removeX(screen), btnY(screen), BTN_W, BTN_H)) {
            NavPickerState.clearPicked();
        } else if (inRect(mouseX, mouseY, closeX(screen), btnY(screen), BTN_W, BTN_H)
                || inRect(mouseX, mouseY, px(screen) + W - 18, py(screen) + 5, 14, 14)
                || !inRect(mouseX, mouseY, px(screen), py(screen), W, H)) {
            setOpen(false);
        }
        return true;
    }

    public static void setOpen(boolean open) {
        NavPickerState.open = open;
        NavPickerState.dragArmedSlot = -1;
    }

    /** 按住左键把背包里的物品拖进幽灵格：物品留在原格，只读它的内容。 */
    private static void pollDrag(Screen screen, int mouseX, int mouseY) {
        boolean held;
        try {
            held = GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(),
                    GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        } catch (Throwable ignored) {
            held = false;
        }
        if (!held) {
            if (NavPickerState.dragArmedSlot >= 0 && !inRect(mouseX, mouseY, slotX(screen), slotY(screen), SLOT, SLOT)) {
                NavPickerState.dragArmedSlot = -1;
            }
            return;
        }
        if (NavPickerState.dragArmedSlot >= 0
                && inRect(mouseX, mouseY, slotX(screen), slotY(screen), SLOT, SLOT)) {
            pick(screen, NavPickerState.dragArmedSlot);
        }
    }

    private static void pick(Screen screen, int invSlot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || invSlot < 0) {
            return;
        }
        ItemStack stack = mc.player.getInventory().getItem(invSlot);
        if (stack.isEmpty()) {
            return;
        }
        NavPickerState.picked = stack.copy();
        NavPickerState.selectedSlot = invSlot;
        NavPickerState.pickedFix = resolve(stack);
        NavPickerState.dragArmedSlot = -1;
    }

    @Nullable
    private static NavigationFix resolve(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return null;
        }
        return NavigationSourceRegistry.resolve(stack, mc.player, mc.level);
    }

    private static void applyPicked(Screen screen) {
        NavigationFix fix = NavPickerState.pickedFix;
        if (fix == null || !(screen instanceof NavigationProfileBuilderScreen)) {
            return;
        }
        BuilderScreenAccess access = (BuilderScreenAccess) (Object) screen;
        access.fcnav$setCurrentPathValue(draft -> {
            if (!(draft instanceof UiPathDraftAccess draftAccess)) {
                return;
            }
            draftAccess.fcnav$setX(format(fix.x()));
            draftAccess.fcnav$setZ(format(fix.z()));
            draftAccess.fcnav$setXReference(Optional.empty());
            draftAccess.fcnav$setZReference(Optional.empty());
            if (fix.hasY()) {
                draftAccess.fcnav$setY(format(fix.y()));
                draftAccess.fcnav$setYReference(Optional.empty());
            }
        });
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("fc_nav_extension.ghost.applied",
                    (int) Math.floor(fix.x()),
                    fix.hasY() ? String.valueOf((int) Math.floor(fix.y())) : "—",
                    (int) Math.floor(fix.z())), true);
        }
        setOpen(false);
    }

    // ── 几何 ─────────────────────────────────────────────────────────────────

    private static int px(Screen screen) {
        return (screen.width - W) / 2;
    }

    private static int py(Screen screen) {
        return (screen.height - H) / 2;
    }

    private static int slotX(Screen screen) {
        return px(screen) + 12;
    }

    private static int slotY(Screen screen) {
        return py(screen) + 26;
    }

    private static int gridX(Screen screen) {
        return px(screen) + (W - COLS * CELL) / 2;
    }

    private static int gridY(Screen screen) {
        return py(screen) + 106;
    }

    private static int hotbarY(Screen screen) {
        return py(screen) + 166;
    }

    private static int btnY(Screen screen) {
        return py(screen) + H - 26;
    }

    private static int applyX(Screen screen) {
        return px(screen) + W - 12 - BTN_W * 3 - 8;
    }

    private static int removeX(Screen screen) {
        return applyX(screen) + BTN_W + 4;
    }

    private static int closeX(Screen screen) {
        return removeX(screen) + BTN_W + 4;
    }

    /** 鼠标下的背包格对应的容器槽位号；不在网格上返回 -1。 */
    private static int slotAt(Screen screen, double mouseX, double mouseY) {
        int gx = gridX(screen);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < COLS; col++) {
                if (inRect(mouseX, mouseY, gx + col * CELL, gridY(screen) + row * CELL, CELL, CELL)) {
                    return 9 + row * COLS + col;
                }
            }
        }
        for (int col = 0; col < COLS; col++) {
            if (inRect(mouseX, mouseY, gx + col * CELL, hotbarY(screen), CELL, CELL)) {
                return col;
            }
        }
        return -1;
    }

    private static boolean inRect(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static String format(double value) {
        return String.valueOf(Math.round(value * 10.0D) / 10.0D);
    }
}
