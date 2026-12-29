package redero.opacpartyextension.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import redero.opacpartyextension.client.MarkSubmenuOption;
import redero.opacpartyextension.network.ModNetworking;
import xaero.map.gui.GuiMap;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.GuiRightClickMenu;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

/**
 * Adds ONE "Mark for party ▸" option directly above any distance option in Xaero's right-click menu.
 * Clicking it opens a compact submenu right next to it with Ping, Danger, Loot, Gather
 * without closing the map. Uses @Inject on mouseClicked (never overriding GuiMap.mouseClicked!)
 * so Xaero's normal right-click context menu works identically to vanilla.
 */
@Mixin(value = GuiMap.class, remap = false)
public abstract class MixinGuiMap extends Screen {
    @Shadow private GuiRightClickMenu rightClickMenu;
    @Shadow private int rightClickX;
    @Shadow private int rightClickY;
    @Shadow private int rightClickZ;
    @Shadow private ResourceKey<Level> rightClickDim;

    @Unique private static java.lang.reflect.Field opacPartyExt$menuRemovedField = null;
    @Unique private static java.lang.reflect.Method opacPartyExt$menuSetClosedMethod = null;
    @Unique private static java.lang.reflect.Method opacPartyExt$menuGetXMethod = null;
    @Unique private static java.lang.reflect.Method opacPartyExt$menuGetWidthMethod = null;
    @Unique private static boolean opacPartyExt$menuRemovedLookedUp = false;

    @Unique private static final String[] OPAC_MARK_LABELS = {"Ping", "Danger", "Loot", "Gather"};
    @Unique private static final int[] OPAC_MARK_COLORS = {0xFFFFCC33, 0xFFFF5555, 0xFF55FF55, 0xFF55FFFF};
    @Unique private static final int OPAC_SUB_W = 86;
    @Unique private static final int OPAC_SUB_ROW_H = 14;

    @Unique private boolean opacPartyExt$subOpen = false;
    @Unique private int opacPartyExt$subX = 0;
    @Unique private int opacPartyExt$subY = 0;
    @Unique private int opacPartyExt$markX = 0;
    @Unique private int opacPartyExt$markY = 0;
    @Unique private int opacPartyExt$markZ = 0;
    @Unique private ResourceKey<Level> opacPartyExt$markDim = null;
    @Unique private int opacPartyExt$lastMouseX = 0;
    @Unique private int opacPartyExt$lastMouseY = 0;

    protected MixinGuiMap(net.minecraft.network.chat.Component title) {
        super(title);
    }

    @Inject(method = "getRightClickOptions", at = @At("RETURN"))
    private void opacPartyExt$addMarkOption(CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        ArrayList<RightClickOption> options = cir.getReturnValue();
        if (options == null || this.rightClickDim == null) return;

        final int mx = this.rightClickX;
        final int my = this.rightClickY;
        final int mz = this.rightClickZ;
        final ResourceKey<Level> dim = this.rightClickDim;
        IRightClickableElement target = (IRightClickableElement) (Object) this;

        int insertAt = options.size();
        for (int i = 0; i < options.size(); i++) {
            String display = options.get(i).getDisplayName().getString().toLowerCase();
            if (display.contains("distance")) {
                insertAt = i;
                break;
            }
        }

        options.add(insertAt, new MarkSubmenuOption("opac_party_extension.map.mark_submenu", insertAt, target, () -> {
            opacPartyExt$markX = mx;
            opacPartyExt$markY = my;
            opacPartyExt$markZ = mz;
            opacPartyExt$markDim = dim;
            int totalH = OPAC_MARK_LABELS.length * OPAC_SUB_ROW_H + 2;
            int[] menuBounds = opacPartyExt$getMenuXAndWidth();
            if (menuBounds != null) {
                int menuRight = menuBounds[0] + menuBounds[1];
                if (menuRight + OPAC_SUB_W + 4 <= width) {
                    opacPartyExt$subX = menuRight + 1;
                } else {
                    opacPartyExt$subX = Math.max(4, menuBounds[0] - OPAC_SUB_W - 1);
                }
            } else {
                opacPartyExt$subX = Math.min(opacPartyExt$lastMouseX + 60, Math.max(4, width - OPAC_SUB_W - 6));
            }
            opacPartyExt$subY = Math.max(4, Math.min(opacPartyExt$lastMouseY - totalH + OPAC_SUB_ROW_H, height - totalH - 4));
            opacPartyExt$subOpen = true;
        }));
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void opacPartyExt$renderMarkSubMenu(GuiGraphics g, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        opacPartyExt$lastMouseX = mouseX;
        opacPartyExt$lastMouseY = mouseY;

        if (!opacPartyExt$subOpen) return;
        if (opacPartyExt$isMenuClosed()) {
            opacPartyExt$subOpen = false;
            return;
        }

        Font font = Minecraft.getInstance().font;
        int totalH = OPAC_MARK_LABELS.length * OPAC_SUB_ROW_H + 2;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 500.0F);
        g.fill(opacPartyExt$subX, opacPartyExt$subY, opacPartyExt$subX + OPAC_SUB_W, opacPartyExt$subY + totalH, 0xE6000000);
        g.renderOutline(opacPartyExt$subX, opacPartyExt$subY, OPAC_SUB_W, totalH, 0xFFA0A0A0);

        for (int i = 0; i < OPAC_MARK_LABELS.length; i++) {
            int ry = opacPartyExt$subY + 1 + i * OPAC_SUB_ROW_H;
            boolean hovered = mouseX >= opacPartyExt$subX && mouseX <= opacPartyExt$subX + OPAC_SUB_W
                    && mouseY >= ry && mouseY < ry + OPAC_SUB_ROW_H;
            if (hovered) {
                g.fill(opacPartyExt$subX + 1, ry, opacPartyExt$subX + OPAC_SUB_W - 1, ry + OPAC_SUB_ROW_H, 0x88335588);
            }
            g.drawString(font, OPAC_MARK_LABELS[i], opacPartyExt$subX + 6, ry + 3, OPAC_MARK_COLORS[i], false);
        }
        g.pose().popPose();
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"), cancellable = true)
    private void opacPartyExt$handleSubMenuClick(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (!opacPartyExt$subOpen) return;
        if (opacPartyExt$isMenuClosed()) {
            opacPartyExt$subOpen = false;
            return;
        }

        int totalH = OPAC_MARK_LABELS.length * OPAC_SUB_ROW_H + 2;
        boolean inside = mouseX >= opacPartyExt$subX && mouseX <= opacPartyExt$subX + OPAC_SUB_W
                && mouseY >= opacPartyExt$subY && mouseY <= opacPartyExt$subY + totalH;
        if (inside && button == 0 && opacPartyExt$markDim != null) {
            int idx = (int) ((mouseY - opacPartyExt$subY - 1) / OPAC_SUB_ROW_H);
            if (idx >= 0 && idx < OPAC_MARK_LABELS.length) {
                PacketDistributor.sendToServer(new ModNetworking.MarkLocationPayload(
                        opacPartyExt$markDim.location(),
                        opacPartyExt$markX, opacPartyExt$markY, opacPartyExt$markZ,
                        OPAC_MARK_LABELS[idx]));
            }
            opacPartyExt$subOpen = false;
            opacPartyExt$closeMenu();
            cir.setReturnValue(true);
            return;
        }
        opacPartyExt$subOpen = false;
    }

    @Unique
    private int[] opacPartyExt$getMenuXAndWidth() {
        if (this.rightClickMenu == null) return null;
        try {
            if (opacPartyExt$menuGetXMethod == null) {
                opacPartyExt$menuGetXMethod = GuiRightClickMenu.class.getMethod("getXWithOffset");
            }
            if (opacPartyExt$menuGetWidthMethod == null) {
                opacPartyExt$menuGetWidthMethod = GuiRightClickMenu.class.getMethod("getWidth");
            }
            int mx = (Integer) opacPartyExt$menuGetXMethod.invoke(this.rightClickMenu);
            int mw = (Integer) opacPartyExt$menuGetWidthMethod.invoke(this.rightClickMenu);
            return new int[]{mx, mw};
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Unique
    private void opacPartyExt$closeMenu() {
        if (this.rightClickMenu == null) return;
        try {
            if (opacPartyExt$menuSetClosedMethod == null) {
                opacPartyExt$menuSetClosedMethod = GuiRightClickMenu.class.getMethod("setClosed", boolean.class);
            }
            opacPartyExt$menuSetClosedMethod.invoke(this.rightClickMenu, Boolean.TRUE);
        } catch (Throwable ignored) {}
    }

    @Unique
    private boolean opacPartyExt$isMenuClosed() {
        if (this.rightClickMenu == null) return true;
        try {
            if (!opacPartyExt$menuRemovedLookedUp) {
                opacPartyExt$menuRemovedLookedUp = true;
                opacPartyExt$menuRemovedField = GuiRightClickMenu.class.getDeclaredField("removed");
                opacPartyExt$menuRemovedField.setAccessible(true);
            }
            if (opacPartyExt$menuRemovedField != null) {
                return opacPartyExt$menuRemovedField.getBoolean(this.rightClickMenu);
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
