package redero.opacpartyextension.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import redero.opacpartyextension.network.ModNetworking;

import java.util.ArrayList;
import java.util.List;

public class CreatePollScreen extends Screen {
    private final Screen parent;
    private EditBox questionBox;
    private final List<EditBox> optionBoxes = new ArrayList<>();

    public CreatePollScreen(Screen parent) {
        super(Component.translatable("opac_party_extension.poll.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 260;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 70;

        questionBox = new EditBox(this.font, x, y, w, 20, Component.translatable("opac_party_extension.poll.question"));
        questionBox.setHint(Component.literal("Question (e.g. Ready for boss?)"));
        questionBox.setMaxLength(100);
        this.addRenderableWidget(questionBox);
        this.setInitialFocus(questionBox);

        optionBoxes.clear();
        String[] defaults = {"Yes", "No", "", ""};
        for (int i = 0; i < 4; i++) {
            EditBox box = new EditBox(this.font, x, y + 28 + i * 24, w, 20,
                    Component.translatable("opac_party_extension.poll.option", i + 1));
            box.setValue(defaults[i]);
            box.setHint(Component.literal("Option " + (i + 1) + (i >= 2 ? " (optional)" : "")));
            box.setMaxLength(40);
            optionBoxes.add(box);
            this.addRenderableWidget(box);
        }

        int btnY = y + 130;
        this.addRenderableWidget(Button.builder(Component.translatable("opac_party_extension.poll.start"),
                        b -> submitPoll())
                .bounds(x, btnY, 125, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("opac_party_extension.poll.cancel"),
                        b -> this.onClose())
                .bounds(x + 135, btnY, 125, 20).build());
    }

    private void submitPoll() {
        List<String> opts = new ArrayList<>();
        for (EditBox box : optionBoxes) {
            String v = box.getValue().trim();
            if (!v.isEmpty()) opts.add(v);
        }
        PacketDistributor.sendToServer(new ModNetworking.StartPollPayload(questionBox.getValue().trim(), opts));
        this.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submitPoll();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Light crisp dim only — no blur so the party list behind stays sharp
        g.fill(0, 0, this.width, this.height, 0x33000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        int w = 260;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 70;
        g.fill(x - 10, y - 26, x + w + 10, y + 158, 0x55000000);
        g.renderOutline(x - 10, y - 26, w + 20, 184, 0xFFA0A0A0);
        g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 90, 0xFFFFFF);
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
