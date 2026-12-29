package redero.opacpartyextension.client;

import net.minecraft.client.gui.screens.Screen;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

/**
 * Dedicated RightClickOption for "Mark for party ▸" so MixinGuiRightClickMenu
 * can identify it cleanly via IMarkSubmenuOption and keep the original menu open.
 */
public final class MarkSubmenuOption extends RightClickOption implements IMarkSubmenuOption {
    private final Runnable onSelect;

    public MarkSubmenuOption(String name, int index, IRightClickableElement target, Runnable onSelect) {
        super(name, index, target);
        this.onSelect = onSelect;
    }

    @Override
    public void onAction(Screen screen) {
        if (this.onSelect != null) {
            this.onSelect.run();
        }
    }
}
