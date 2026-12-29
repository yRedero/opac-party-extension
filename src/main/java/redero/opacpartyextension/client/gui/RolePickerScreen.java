package redero.opacpartyextension.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.client.ClientPartyCache;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.PartyMemberStatusData;

import java.util.List;

/**
 * Scrollable role picker matching OPAC's light translucent style:
 * - Left-click a role to equip it
 * - Click the [×] delete button on the right of any custom role to delete it
 * - "+ Create Role" opens CreateRoleScreen
 */
public class RolePickerScreen extends Screen {
    private static final int ROW_H = 18;
    private static final int PANEL_W = 224;
    private static final int DEL_BTN_W = 16;

    private final Screen parent;
    private int scrollOffset = 0;
    private int lastRoleRev = -1;

    private int listX;
    private int listY;
    private int listH;

    public RolePickerScreen(Screen parent) {
        super(Component.literal("Select Party Role"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int panelH = Math.min(256, this.height - 20);
        this.listX = (this.width - PANEL_W) / 2;
        this.listY = (this.height - panelH) / 2 + 22;
        this.listH = panelH - 56;

        int btnY = this.listY + this.listH + 6;
        this.addRenderableWidget(Button.builder(Component.literal("+ Create Role"),
                        b -> Minecraft.getInstance().setScreen(new CreateRoleScreen(this)))
                .bounds(this.listX, btnY, 132, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Close"),
                        b -> this.onClose())
                .bounds(this.listX + 136, btnY, PANEL_W - 136, 20).build());

        this.lastRoleRev = ClientPartyCache.getRoleRevision();
    }

    @Override
    public void tick() {
        if (ClientPartyCache.getRoleRevision() != this.lastRoleRev) {
            this.lastRoleRev = ClientPartyCache.getRoleRevision();
            clampScroll();
        }
    }

    private int getMaxVisibleRows() {
        return Math.max(1, this.listH / ROW_H);
    }

    private void clampScroll() {
        int total = ClientPartyCache.getRoles().size();
        int maxScroll = Math.max(0, total - getMaxVisibleRows());
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x33000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);

        int panelTop = this.listY - 22;
        int panelBottom = this.listY + this.listH + 32;
        g.fill(this.listX - 6, panelTop, this.listX + PANEL_W + 6, panelBottom, 0x55000000);
        g.renderOutline(this.listX - 6, panelTop, PANEL_W + 12, panelBottom - panelTop, 0xFFA0A0A0);

        g.drawCenteredString(this.font, this.title, this.width / 2, panelTop + 6, 0xFFFFFF);

        List<CustomRoleData> roles = ClientPartyCache.getRoles();
        clampScroll();
        int maxVis = getMaxVisibleRows();

        LocalPlayer self = Minecraft.getInstance().player;
        String myRoleId = "none";
        if (self != null) {
            PartyMemberStatusData st = ClientPartyCache.getStatus(self.getUUID());
            if (st != null) myRoleId = st.roleId();
        }

        // List background
        g.fill(this.listX, this.listY, this.listX + PANEL_W, this.listY + this.listH, 0x44000000);
        g.renderOutline(this.listX, this.listY, PANEL_W, this.listH, 0xFFA0A0A0);

        int scrollbarOffset = roles.size() > maxVis ? 5 : 0;
        for (int i = 0; i < maxVis && (i + scrollOffset) < roles.size(); i++) {
            CustomRoleData role = roles.get(i + scrollOffset);
            int ry = this.listY + i * ROW_H;
            boolean hovered = mouseX >= this.listX && mouseX <= this.listX + PANEL_W
                    && mouseY >= ry && mouseY < ry + ROW_H;
            boolean selected = role.id().equalsIgnoreCase(myRoleId);

            if (selected) {
                g.fill(this.listX + 1, ry + 1, this.listX + PANEL_W - 1, ry + ROW_H - 1, 0x5533AAFF);
            } else if (hovered) {
                g.fill(this.listX + 1, ry + 1, this.listX + PANEL_W - 1, ry + ROW_H - 1, 0x33FFFFFF);
            }

            int tx = this.listX + 6;
            int ty = ry + 6;
            if (!role.abbreviation().isEmpty()) {
                String badge = "[" + role.abbreviation() + "] ";
                g.drawString(this.font, badge, tx, ty, role.color(), false);
                tx += this.font.width(badge);
            }
            g.drawString(this.font, role.name(), tx, ty, selected ? 0xFFFFFFFF : 0xFFE6E6E6, false);

            // Always show clickable [×] delete button on the right for every role except None
            if (!"none".equalsIgnoreCase(role.id())) {
                int delX = this.listX + PANEL_W - DEL_BTN_W - 3 - scrollbarOffset;
                int delY = ry + 1;
                boolean delHovered = mouseX >= delX && mouseX <= delX + DEL_BTN_W
                        && mouseY >= delY && mouseY <= delY + (ROW_H - 2);
                g.fill(delX, delY, delX + DEL_BTN_W, delY + (ROW_H - 2), delHovered ? 0xAAFF3333 : 0x55000000);
                g.renderOutline(delX, delY, DEL_BTN_W, ROW_H - 2, delHovered ? 0xFFFF6666 : 0xFFA0A0A0);
                g.drawCenteredString(this.font, "×", delX + DEL_BTN_W / 2, delY + 4, delHovered ? 0xFFFFFFFF : 0xFFFF6666);
            }
        }

        // Scrollbar indicator if needed
        if (roles.size() > maxVis) {
            int barX = this.listX + PANEL_W - 3;
            int thumbH = Math.max(12, this.listH * maxVis / roles.size());
            int maxScroll = Math.max(1, roles.size() - maxVis);
            int thumbY = this.listY + (this.listH - thumbH) * scrollOffset / maxScroll;
            g.fill(barX, thumbY, barX + 2, thumbY + thumbH, 0xFFAAAAAA);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= this.listX && mouseX <= this.listX + PANEL_W
                && mouseY >= this.listY && mouseY < this.listY + this.listH) {
            int idx = scrollOffset + (int) ((mouseY - this.listY) / ROW_H);
            List<CustomRoleData> roles = ClientPartyCache.getRoles();
            if (idx >= 0 && idx < roles.size()) {
                CustomRoleData role = roles.get(idx);
                int scrollbarOffset = roles.size() > getMaxVisibleRows() ? 5 : 0;
                int delX = this.listX + PANEL_W - DEL_BTN_W - 3 - scrollbarOffset;
                boolean clickedDelete = !"none".equalsIgnoreCase(role.id())
                        && mouseX >= delX && mouseX <= delX + DEL_BTN_W;

                if (button == 0 && clickedDelete) {
                    PacketDistributor.sendToServer(new ModNetworking.DeleteCustomRolePayload(role.id()));
                    return true;
                } else if (button == 0) {
                    PacketDistributor.sendToServer(new ModNetworking.SetRolePayload(role.id()));
                    this.onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY < 0) scrollOffset++;
        else if (scrollY > 0) scrollOffset--;
        clampScroll();
        return true;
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
