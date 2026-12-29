package redero.opacpartyextension.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.server.TeleportManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * In-game config screen opened via Mods -> OPaC Party Extension -> Config.
 * - Client tab: always available (main menu or in-game).
 * - Server tab: available only when in a world with OP permission level >= 2.
 */
public class ModConfigScreen extends Screen {
    private static final int PANEL_W = 340;
    private static final int ROW_H = 24;

    private final Screen parent;
    private boolean serverTab = false;
    private int scrollOffset = 0;

    private record OptionEntry(String label, Supplier<String> value, Runnable onClick, Runnable onRightOrMinus) {}

    public ModConfigScreen(Screen parent) {
        super(Component.literal("OPaC Party Extension Config"));
        this.parent = parent;
    }

    private boolean canEditServer() {
        Minecraft mc = Minecraft.getInstance();
        return mc.hasSingleplayerServer() && mc.player != null && mc.level != null && mc.player.hasPermissions(2);
    }

    private List<OptionEntry> buildEntries() {
        List<OptionEntry> list = new ArrayList<>();
        if (!serverTab) {
            list.add(toggle("Show Other Dimensions", ClientConfig.SHOW_OTHER_DIMENSIONS));
            list.add(toggle("Use 3D Distance", ClientConfig.USE_3D_DISTANCE));
            list.add(toggle("Shared Markers In-World", ClientConfig.SHOW_SHARED_MARKERS_IN_WORLD));
            list.add(stepDouble("In-World Marker Scale", ClientConfig.IN_WORLD_MARKER_SCALE, 0.1, 0.5, 3.0));
            list.add(stepDouble("Map Marker Scale", ClientConfig.MAP_MARKER_SCALE, 0.05, 0.5, 3.0));
            list.add(toggle("Map Distance Labels", ClientConfig.SHOW_MAP_DISTANCE_LABELS));
            list.add(toggle("Map Status Labels", ClientConfig.SHOW_MAP_STATUS_LABELS));
            list.add(toggle("In-World Distance Labels", ClientConfig.SHOW_IN_WORLD_DISTANCE_LABELS));
            list.add(toggle("In-World Status Labels", ClientConfig.SHOW_IN_WORLD_STATUS_LABELS));
            list.add(toggle("Show Biome In-World", ClientConfig.SHOW_BIOME_IN_WORLD));
            list.add(toggle("Show Biome On Map", ClientConfig.SHOW_BIOME_ON_MAP));
            list.add(toggle("Show Combat Label", ClientConfig.SHOW_COMBAT_LABEL));
            list.add(toggle("Show Low HP Label", ClientConfig.SHOW_LOW_HP_LABEL));
            list.add(toggle("Show Role Tag", ClientConfig.SHOW_ROLE_TAG));
        } else {
            list.add(new OptionEntry("TP Target Scope",
                    () -> ServerConfig.TP_TARGET_SCOPE.get().name(),
                    () -> {
                        var vals = ServerConfig.TeleportScope.values();
                        int next = (ServerConfig.TP_TARGET_SCOPE.get().ordinal() + 1) % vals.length;
                        ServerConfig.TP_TARGET_SCOPE.set(vals[next]);
                    }, null));
            list.add(stepInt("Base XP Points", ServerConfig.TP_BASE_XP_POINTS, 1, 0, 200));
            list.add(stepDouble("XP Points / Level", ServerConfig.TP_XP_POINTS_PER_LEVEL, 0.5, 0.0, 20.0));
            list.add(stepInt("Distance / Extra XP", ServerConfig.TP_DISTANCE_PER_EXTRA_XP_POINT, 50, 0, 5000));
            list.add(stepInt("Cross-Dim Extra XP", ServerConfig.TP_CROSS_DIMENSION_EXTRA_XP_POINTS, 5, 0, 500));
            list.add(stepDouble("Invite Cost Multiplier", ServerConfig.TP_INVITE_COST_MULTIPLIER, 0.25, 0.0, 10.0));
            list.add(toggle("Free TP in Creative", ServerConfig.TP_FREE_IN_CREATIVE));
            list.add(stepInt("TP Cast Seconds", ServerConfig.TP_CAST_SECONDS, 1, 0, 30));
            list.add(toggle("Cancel TP on Move", ServerConfig.TP_CANCEL_ON_MOVE));
            list.add(toggle("Block TP in Combat", ServerConfig.TP_BLOCK_IN_COMBAT));
            list.add(toggle("Block Unvisited Dims", ServerConfig.TP_BLOCK_UNVISITED_DIMENSIONS));
            list.add(stepInt("Combat Linger (s)", ServerConfig.COMBAT_LINGER_SECONDS, 2, 1, 120));
            list.add(stepDouble("Low HP Threshold", ServerConfig.LOW_HP_THRESHOLD, 0.05, 0.05, 0.95));
            list.add(stepInt("Marker Duration (s)", ServerConfig.MARKER_DURATION_SECONDS, 10, 10, 600));
            list.add(stepInt("Poll Duration (s)", ServerConfig.POLL_DURATION_SECONDS, 10, 10, 600));
        }
        return list;
    }

    private static OptionEntry toggle(String label, net.neoforged.neoforge.common.ModConfigSpec.BooleanValue val) {
        return new OptionEntry(label, () -> val.get() ? "ON" : "OFF", () -> val.set(!val.get()), null);
    }

    private static OptionEntry stepInt(String label, net.neoforged.neoforge.common.ModConfigSpec.IntValue val,
                                       int step, int min, int max) {
        return new OptionEntry(label,
                () -> String.valueOf(val.get()),
                () -> val.set(Math.min(max, val.get() + step)),
                () -> val.set(Math.max(min, val.get() - step)));
    }

    private static OptionEntry stepDouble(String label, net.neoforged.neoforge.common.ModConfigSpec.DoubleValue val,
                                          double step, double min, double max) {
        return new OptionEntry(label,
                () -> String.format("%.2f", val.get()),
                () -> val.set(Math.min(max, Math.round((val.get() + step) * 100.0) / 100.0)),
                () -> val.set(Math.max(min, Math.round((val.get() - step) * 100.0) / 100.0)));
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int left = (this.width - PANEL_W) / 2;
        int tabY = 24;

        Button clientBtn = Button.builder(Component.literal(serverTab ? "Client" : "[Client]"), b -> {
            serverTab = false;
            scrollOffset = 0;
            this.init();
        }).bounds(left, tabY, PANEL_W / 2, 20).build();
        this.addRenderableWidget(clientBtn);

        boolean opAllowed = canEditServer();
        Button serverBtn = Button.builder(
                        Component.literal(serverTab ? "[Server]" : (opAllowed ? "Server" : "Server (OP)")),
                        b -> {
                            serverTab = true;
                            scrollOffset = 0;
                            this.init();
                        })
                .bounds(left + PANEL_W / 2, tabY, PANEL_W - PANEL_W / 2, 20).build();
        serverBtn.active = opAllowed;
        this.addRenderableWidget(serverBtn);

        if (!serverTab || opAllowed) {
            List<OptionEntry> entries = buildEntries();
            int startY = 52;
            int maxRows = Math.max(1, (this.height - 90) / ROW_H);
            if (scrollOffset > Math.max(0, entries.size() - maxRows)) {
                scrollOffset = Math.max(0, entries.size() - maxRows);
            }

            for (int i = 0; i < maxRows && (i + scrollOffset) < entries.size(); i++) {
                OptionEntry e = entries.get(i + scrollOffset);
                int ry = startY + i * ROW_H;
                if (e.onRightOrMinus() != null) {
                    this.addRenderableWidget(Button.builder(Component.literal("-"), b -> {
                        e.onRightOrMinus().run();
                        this.init();
                    }).bounds(left + PANEL_W - 104, ry, 20, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal(e.value().get()), b -> {
                        e.onClick().run();
                        this.init();
                    }).bounds(left + PANEL_W - 84, ry, 64, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("+"), b -> {
                        e.onClick().run();
                        this.init();
                    }).bounds(left + PANEL_W - 20, ry, 20, 20).build());
                } else {
                    this.addRenderableWidget(Button.builder(Component.literal(e.value().get()), b -> {
                        e.onClick().run();
                        this.init();
                    }).bounds(left + PANEL_W - 104, ry, 104, 20).build());
                }
            }
        }

        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(left + (PANEL_W - 120) / 2, this.height - 28, 120, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x44000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g, mouseX, mouseY, partialTick);
        int left = (this.width - PANEL_W) / 2;

        g.fill(left - 8, 6, left + PANEL_W + 8, this.height - 6, 0x55000000);
        g.renderOutline(left - 8, 6, PANEL_W + 16, this.height - 12, 0xFFA0A0A0);
        g.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);

        if (serverTab && !canEditServer()) {
            g.drawCenteredString(this.font, "Server options require OP inside a world.", this.width / 2, 90, 0xFFFFAA55);
        } else {
            List<OptionEntry> entries = buildEntries();
            int startY = 52;
            int maxRows = Math.max(1, (this.height - 90) / ROW_H);
            for (int i = 0; i < maxRows && (i + scrollOffset) < entries.size(); i++) {
                OptionEntry e = entries.get(i + scrollOffset);
                int ry = startY + i * ROW_H;
                g.drawString(this.font, e.label(), left + 2, ry + 6, 0xFFFFFFFF, false);
            }

            // Crisp scrollbar indicator on the right edge of the options list
            if (entries.size() > maxRows) {
                int trackX = left + PANEL_W + 3;
                int trackH = maxRows * ROW_H;
                int thumbH = Math.max(16, trackH * maxRows / entries.size());
                int maxScroll = Math.max(1, entries.size() - maxRows);
                int thumbY = startY + (trackH - thumbH) * scrollOffset / maxScroll;
                g.fill(trackX, startY, trackX + 3, startY + trackH, 0x44000000);
                g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFA0A0A0);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY < 0) scrollOffset++;
        else if (scrollY > 0 && scrollOffset > 0) scrollOffset--;
        this.init();
        return true;
    }

    @Override
    public void onClose() {
        try {
            ClientConfig.SPEC.save();
        } catch (Throwable ignored) {}
        if (canEditServer()) {
            try {
                ServerConfig.SPEC.save();
                var server = Minecraft.getInstance().getSingleplayerServer();
                if (server != null) {
                    var payload = new ModNetworking.SyncTpConfigPayload(TeleportManager.getCurrentPricingSnapshot());
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        PacketDistributor.sendToPlayer(p, payload);
                    }
                }
            } catch (Throwable ignored) {}
        }
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
