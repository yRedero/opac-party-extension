package redero.opacpartyextension.mixin.client;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import redero.opacpartyextension.client.IMarkSubmenuOption;
import xaero.map.gui.dropdown.rightclick.GuiRightClickMenu;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

/**
 * Keeps Xaero's original right-click context menu open when the user clicks
 * our "Mark for party ▸" submenu trigger option.
 */
@Mixin(value = GuiRightClickMenu.class, remap = false)
public abstract class MixinGuiRightClickMenu {
    @Shadow private ArrayList<RightClickOption> actionOptions;
    @Shadow private Screen screen;
    @Shadow private boolean removed;

    @Inject(method = "selectId(IZ)V", at = @At("HEAD"), cancellable = true)
    private void opacPartyExt$keepMenuOpenForSubmenu(int id, boolean callOnSelect, CallbackInfo ci) {
        if (id == -1 || this.removed || this.actionOptions == null || id >= this.actionOptions.size()) {
            return;
        }
        RightClickOption option = this.actionOptions.get(id);
        if (option instanceof IMarkSubmenuOption) {
            option.onSelected(this.screen);
            ci.cancel();
        }
    }
}
