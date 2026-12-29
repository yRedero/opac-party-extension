package redero.opacpartyextension.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.ModNetworking;

/**
 * Clean unblurred modal for creating a custom party role:
 * - Role name
 * - Max 3-letter abbreviation
 * - Clickable color swatch palette with live preview badge
 */
public class CreateRoleScreen extends Screen {
    private static final int[] PALETTE = {
            0xFFFF5555, 0xFFFF9933, 0xFFFFDD55, 0xFF66DD66,
            0xFF55FFAA, 0xFF55FFFF, 0xFF55AAFF, 0xFF8877FF,
            0xFFCC88FF, 0xFFFF66CC, 0xFFFFFFFF, 0xFFAAAAAA
    };

    private final Screen parent;
    private EditBox nameBox;
    private EditBox abbrBox;
    private int selectedColor = PALETTE[5];

    private int swatchStartX;
    private int swatchY;
    private static final int SWATCH_SIZE = 18;
    private static final int SWATCH_GAP = 3;

    public CreateRoleScreen(Screen parent) {
        super(Component.literal("Create Custom Role"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 248;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 68;

        nameBox = new EditBox(this.font, x, y + 12, w, 20, Component.literal("Role Name"));
        nameBox.setHint(Component.literal("Name (e.g. Paladin)"));
        nameBox.setMaxLength(24);
        this.addRenderableWidget(nameBox);
        this.setInitialFocus(nameBox);

        abbrBox = new EditBox(this.font, x, y + 48, 80, 20, Component.literal("Abbreviation"));
        abbrBox.setHint(Component.literal("PAL"));
        abbrBox.setMaxLength(3);
        this.addRenderableWidget(abbrBox);

        this.swatchStartX = x;
        this.swatchY = y + 86;

        int btnY = y + 122;
        this.addRenderableWidget(Button.builder(Component.literal("Create"), b -> submit())
                .bounds(x, btnY, 120, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose())
                .bounds(x + 128, btnY, 120, 20).build());
    }

    private void submit() {
        String name = nameBox.getValue().trim();
        if (name.isEmpty()) return;
        String abbr = CustomRoleData.truncateAbbr(abbrBox.getValue().isBlank() ? name : abbrBox.getValue());
        PacketDistributor.sendToServer(new ModNetworking.CreateCustomRolePayload(name, abbr, selectedColor));
        this.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseY >= swatchY && mouseY <= swatchY + SWATCH_SIZE) {
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = swatchStartX + i * (SWATCH_SIZE + SWATCH_GAP);
                if (mouseX >= sx && mouseX <= sx + SWATCH_SIZE) {
                    selectedColor = PALETTE[i];
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x33000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);

        int w = 248;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 68;

        g.fill(x - 10, y - 22, x + w + 10, y + 152, 0x55000000);
        g.renderOutline(x - 10, y - 22, w + 20, 174, 0xFFA0A0A0);

        g.drawCenteredString(this.font, this.title, this.width / 2, y - 14, 0xFFFFFF);
        g.drawString(this.font, "Role Name", x, y + 2, 0xFFCCCCCC, false);
        g.drawString(this.font, "Abbreviation (max 3 letters)", x, y + 38, 0xFFCCCCCC, false);
        g.drawString(this.font, "Color", x, y + 76, 0xFFCCCCCC, false);

        // Live preview badge next to abbreviation box
        String previewName = nameBox.getValue().trim().isEmpty() ? "Paladin" : nameBox.getValue().trim();
        String previewAbbr = CustomRoleData.truncateAbbr(abbrBox.getValue().isBlank() ? previewName : abbrBox.getValue());
        int px = x + 92;
        int py = y + 53;
        g.drawString(this.font, "Preview: ", px, py, 0xFF888888, false);
        px += this.font.width("Preview: ");
        g.drawString(this.font, "[" + previewAbbr + "] ", px, py, selectedColor, false);
        px += this.font.width("[" + previewAbbr + "] ");
        g.drawString(this.font, previewName, px, py, 0xFFFFFFFF, false);

        // Color swatches
        for (int i = 0; i < PALETTE.length; i++) {
            int sx = swatchStartX + i * (SWATCH_SIZE + SWATCH_GAP);
            g.fill(sx, swatchY, sx + SWATCH_SIZE, swatchY + SWATCH_SIZE, PALETTE[i]);
            if (PALETTE[i] == selectedColor) {
                g.renderOutline(sx - 1, swatchY - 1, SWATCH_SIZE + 2, SWATCH_SIZE + 2, 0xFFFFFFFF);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
