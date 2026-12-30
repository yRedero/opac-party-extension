package redero.opacpartyextension.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import redero.opacpartyextension.client.ClientEventHandlers;
import redero.opacpartyextension.client.ClientFormatUtil;
import redero.opacpartyextension.client.ClientPartyCache;
import redero.opacpartyextension.client.gui.CreatePollScreen;
import redero.opacpartyextension.client.gui.RolePickerScreen;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.PartyMemberStatusData;
import redero.opacpartyextension.network.PartyPollData;
import xaero.pac.client.gui.ScrollableLineList;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.common.parties.party.member.IPartyMember;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Integrates all party extension controls directly onto OPAC's original PartyScreen:
 * - Bottom toolbar attached flush under chatField (height = 20): Role | Pin Location | Poll | Clear Pins
 * - Selected OTHER-member bar only shown when viewing SINGLE_MEMBER tab (removed when switching back to Members/Online)
 *   with standard Minecraft Button widgets (height = 20)
 * - Always-visible inline status/HP bar inside OPAC's native sidebar rows
 * - Active poll voting bar right above the Party Chat input, while poll history lives in Party Chat
 */
@Mixin(value = PartyScreen.class, remap = false)
public abstract class MixinPartyScreen extends Screen {
    @Shadow private IPartyMember viewedMember;
    @Shadow private ScrollableLineList chatList;
    @Shadow private EditBox chatField;

    @Unique private static java.lang.reflect.Field opacPartyExt$viewedTabField = null;
    @Unique private static boolean opacPartyExt$viewedTabLookedUp = false;
    @Unique private static java.lang.reflect.Field opacPartyExt$listVisibleField = null;
    @Unique private static java.lang.reflect.Field opacPartyExt$listTotalHeightField = null;
    @Unique private static java.lang.reflect.Field opacPartyExt$listLineHeightField = null;
    @Unique private static boolean opacPartyExt$listFieldsLookedUp = false;
    @Unique private ScrollableLineList opacPartyExt$trackedChatList = null;
    @Unique private int opacPartyExt$origChatListY = 48;
    @Unique private int opacPartyExt$origVisibleLines = -1;
    @Unique private int opacPartyExt$origTotalHeight = -1;
    @Unique private int opacPartyExt$origLineHeight = 12;
    @Unique private boolean opacPartyExt$chatShrunkForPoll = false;
    @Unique private boolean opacPartyExt$chatShrunkForMember = false;

    @Unique private UUID opacPartyExt$lastPollId = null;
    @Unique private int opacPartyExt$lastPollRevision = -1;
    @Unique private final List<Button> opacPartyExt$pollButtons = new ArrayList<>();
    @Unique private final List<Button> opacPartyExt$memberButtons = new ArrayList<>();
    @Unique private UUID opacPartyExt$lastShownMemberId = null;
    @Unique private Button opacPartyExt$roleButton = null;
    @Unique private String opacPartyExt$lastRoleId = "";
    @Unique private int opacPartyExt$lastRoleRev = -1;

    protected MixinPartyScreen(Component title) {
        super(title);
    }

    @Unique
    private boolean opacPartyExt$isViewingOtherMember() {
        try {
            if (!opacPartyExt$viewedTabLookedUp) {
                opacPartyExt$viewedTabLookedUp = true;
                opacPartyExt$viewedTabField = PartyScreen.class.getDeclaredField("viewedTab");
                opacPartyExt$viewedTabField.setAccessible(true);
            }
            if (opacPartyExt$viewedTabField != null) {
                Object tab = opacPartyExt$viewedTabField.get(this);
                if (!"SINGLE_MEMBER".equals(String.valueOf(tab))) return false;
            }
        } catch (Throwable ignored) {}
        LocalPlayer self = Minecraft.getInstance().player;
        return this.viewedMember != null && self != null && !self.getUUID().equals(this.viewedMember.getUUID());
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void opacPartyExt$addInlineControls(CallbackInfo ci) {
        LocalPlayer self = Minecraft.getInstance().player;
        String myRoleId = getMyRoleId(self);

        // Flush directly under chatField, exact Y & height=20 matching Invites/Allies, 0px gap
        int barX = this.chatField != null ? this.chatField.getX() : 8;
        int barY = this.chatField != null ? (this.chatField.getY() + this.chatField.getHeight()) : (this.height - 26);
        int barW = this.chatField != null ? this.chatField.getWidth() : Math.min(260, this.width - 140);
        int gap = 0;
        int usableW = barW;
        int wRole = Math.round(usableW * 0.27f);
        int wPin = Math.round(usableW * 0.30f);
        int wPoll = Math.round(usableW * 0.16f);
        int wClear = usableW - wRole - wPin - wPoll;

        int bx = barX;
        opacPartyExt$roleButton = Button.builder(
                        Component.literal(formatRoleButton(myRoleId)),
                        b -> Minecraft.getInstance().setScreen(new RolePickerScreen(this)))
                .bounds(bx, barY, wRole, 20).build();
        this.addRenderableWidget(opacPartyExt$roleButton);
        opacPartyExt$lastRoleId = myRoleId;
        opacPartyExt$lastRoleRev = ClientPartyCache.getRoleRevision();
        bx += wRole + gap;

        this.addRenderableWidget(Button.builder(
                        Component.literal("Pin Location"),
                        b -> PacketDistributor.sendToServer(new ModNetworking.SendLocationPayload()))
                .bounds(bx, barY, wPin, 20).build());
        bx += wPin + gap;

        this.addRenderableWidget(Button.builder(
                        Component.literal("Poll"),
                        b -> Minecraft.getInstance().setScreen(new CreatePollScreen(this)))
                .bounds(bx, barY, wPoll, 20).build());
        bx += wPoll + gap;

        this.addRenderableWidget(Button.builder(
                        Component.literal("Clear Pins"),
                        b -> PacketDistributor.sendToServer(new ModNetworking.ClearMarkersPayload()))
                .bounds(bx, barY, wClear, 20).build());

        opacPartyExt$rebuildMemberButtons();
        opacPartyExt$rebuildPollButtons();
    }

    @Unique
    private void opacPartyExt$rebuildMemberButtons() {
        for (Button b : opacPartyExt$memberButtons) {
            this.removeWidget(b);
        }
        opacPartyExt$memberButtons.clear();

        if (!opacPartyExt$isViewingOtherMember() || this.chatField == null) {
            opacPartyExt$lastShownMemberId = null;
            opacPartyExt$syncChatListLayout();
            return;
        }
        opacPartyExt$syncChatListLayout();

        LocalPlayer self = Minecraft.getInstance().player;
        UUID targetId = this.viewedMember.getUUID();
        String targetName = this.viewedMember.getUsername();
        opacPartyExt$lastShownMemberId = targetId;

        PartyMemberStatusData st = ClientPartyCache.getStatus(targetId);
        boolean sameDim = st == null || ClientFormatUtil.isSameDimension(st.dimension());
        double tx = st != null ? st.x() : self.getX();
        double ty = st != null ? st.y() : self.getY();
        double tz = st != null ? st.z() : self.getZ();
        String reqCost = ClientFormatUtil.formatCostLabel(self, tx, ty, tz, sameDim, false);
        String invCost = ClientFormatUtil.formatCostLabel(self, tx, ty, tz, sameDim, true);

        int barX = this.chatField.getX() + 1;
        // Inset from both left border and right chat scrollbar; 0px gap like Members/Online
        int barW = this.chatField.getWidth() - 8;
        int topY = opacPartyExt$getMemberBarTopY();
        int btnY = topY + 15;
        int bw = barW / 3;

        Button bTp = Button.builder(
                        Component.literal("TP (" + reqCost + ")"),
                        b -> PacketDistributor.sendToServer(new ModNetworking.RequestTeleportPayload(targetId, false)))
                .bounds(barX, btnY, bw, 20).build();
        Button bInv = Button.builder(
                        Component.literal("Inv (" + invCost + ")"),
                        b -> PacketDistributor.sendToServer(new ModNetworking.RequestTeleportPayload(targetId, true)))
                .bounds(barX + bw, btnY, bw, 20).build();
        Button bMsg = Button.builder(
                        Component.literal("Whisper"),
                        b -> ClientEventHandlers.requestWhisper(targetName))
                .bounds(barX + bw * 2, btnY, barW - bw * 2, 20).build();

        this.addRenderableWidget(bTp);
        this.addRenderableWidget(bInv);
        this.addRenderableWidget(bMsg);
        opacPartyExt$memberButtons.add(bTp);
        opacPartyExt$memberButtons.add(bInv);
        opacPartyExt$memberButtons.add(bMsg);
    }

    @Unique
    private static String getMyRoleId(LocalPlayer self) {
        if (self == null) return "none";
        PartyMemberStatusData s = ClientPartyCache.getStatus(self.getUUID());
        return s != null ? s.roleId() : "none";
    }

    @Unique
    private static String formatRoleButton(String roleId) {
        CustomRoleData r = ClientPartyCache.resolveRole(roleId);
        if (r == null || "none".equalsIgnoreCase(r.id())) return "Role: None";
        String tag = r.abbreviation().isEmpty() ? r.name() : r.abbreviation();
        return "Role: " + tag;
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void opacPartyExt$tickUpdates(CallbackInfo ci) {
        UUID currentMemberId = opacPartyExt$isViewingOtherMember() ? this.viewedMember.getUUID() : null;
        if ((currentMemberId == null && opacPartyExt$lastShownMemberId != null)
                || (currentMemberId != null && !currentMemberId.equals(opacPartyExt$lastShownMemberId))) {
            opacPartyExt$rebuildMemberButtons();
        }

        PartyPollData poll = ClientPartyCache.getActivePoll();
        UUID currentId = poll != null ? poll.pollId() : null;
        int rev = ClientPartyCache.getPollRevision();
        if (rev != opacPartyExt$lastPollRevision
                || (currentId == null && opacPartyExt$lastPollId != null)
                || (currentId != null && !currentId.equals(opacPartyExt$lastPollId))) {
            opacPartyExt$rebuildPollButtons();
        }

        if (opacPartyExt$roleButton != null) {
            String currentRole = getMyRoleId(Minecraft.getInstance().player);
            int roleRev = ClientPartyCache.getRoleRevision();
            if (!currentRole.equals(opacPartyExt$lastRoleId) || roleRev != opacPartyExt$lastRoleRev) {
                opacPartyExt$lastRoleId = currentRole;
                opacPartyExt$lastRoleRev = roleRev;
                opacPartyExt$roleButton.setMessage(Component.literal(formatRoleButton(currentRole)));
            }
        }
    }

    @Unique
    private int opacPartyExt$getMemberBarTopY() {
        if (this.chatList != null && this.chatList == opacPartyExt$trackedChatList) {
            return opacPartyExt$origChatListY;
        }
        return this.chatList != null ? this.chatList.y : 48;
    }

    @Unique
    private void opacPartyExt$syncChatListLayout() {
        if (this.chatList == null) return;
        boolean hasMemberBar = opacPartyExt$isViewingOtherMember();
        boolean hasPoll = ClientPartyCache.getActivePoll() != null;
        try {
            if (!opacPartyExt$listFieldsLookedUp) {
                opacPartyExt$listFieldsLookedUp = true;
                opacPartyExt$listVisibleField = ScrollableLineList.class.getDeclaredField("visibleNumberOfLines");
                opacPartyExt$listVisibleField.setAccessible(true);
                opacPartyExt$listTotalHeightField = ScrollableLineList.class.getDeclaredField("totalHeight");
                opacPartyExt$listTotalHeightField.setAccessible(true);
                opacPartyExt$listLineHeightField = ScrollableLineList.class.getDeclaredField("lineHeight");
                opacPartyExt$listLineHeightField.setAccessible(true);
            }
            if (opacPartyExt$listVisibleField == null || opacPartyExt$listTotalHeightField == null || opacPartyExt$listLineHeightField == null) {
                return;
            }
            if (this.chatList != opacPartyExt$trackedChatList) {
                opacPartyExt$trackedChatList = this.chatList;
                opacPartyExt$origChatListY = this.chatList.y;
                opacPartyExt$origVisibleLines = opacPartyExt$listVisibleField.getInt(this.chatList);
                opacPartyExt$origTotalHeight = opacPartyExt$listTotalHeightField.getInt(this.chatList);
                opacPartyExt$origLineHeight = Math.max(1, opacPartyExt$listLineHeightField.getInt(this.chatList));
                opacPartyExt$chatShrunkForPoll = false;
                opacPartyExt$chatShrunkForMember = false;
            }
            if (hasPoll == opacPartyExt$chatShrunkForPoll && hasMemberBar == opacPartyExt$chatShrunkForMember) return;
            opacPartyExt$chatShrunkForPoll = hasPoll;
            opacPartyExt$chatShrunkForMember = hasMemberBar;

            int topReserveLines = hasMemberBar ? (int) Math.ceil(36.0 / opacPartyExt$origLineHeight) : 0;
            int bottomReserveLines = hasPoll ? (int) Math.ceil(36.0 / opacPartyExt$origLineHeight) : 0;
            int newVisible = Math.max(1, opacPartyExt$origVisibleLines - topReserveLines - bottomReserveLines);
            int newTotal = Math.max(opacPartyExt$origLineHeight,
                    opacPartyExt$origTotalHeight - (opacPartyExt$origVisibleLines - newVisible) * opacPartyExt$origLineHeight);

            this.chatList.y = opacPartyExt$origChatListY + topReserveLines * opacPartyExt$origLineHeight;
            opacPartyExt$listVisibleField.setInt(this.chatList, newVisible);
            opacPartyExt$listTotalHeightField.setInt(this.chatList, newTotal);
            this.chatList.refresh();
        } catch (Throwable ignored) {}
    }

    @Unique
    private void opacPartyExt$rebuildPollButtons() {
        for (Button b : opacPartyExt$pollButtons) {
            this.removeWidget(b);
        }
        opacPartyExt$pollButtons.clear();

        PartyPollData poll = ClientPartyCache.getActivePoll();
        opacPartyExt$lastPollId = poll != null ? poll.pollId() : null;
        opacPartyExt$lastPollRevision = ClientPartyCache.getPollRevision();
        opacPartyExt$syncChatListLayout();
        if (poll == null || this.chatField == null) return;

        int barX = this.chatField.getX() + 1;
        int barW = this.chatField.getWidth() - 8;
        int pollY = this.chatField.getY() - 21;
        int n = poll.options().size();
        int btnW = barW / Math.max(1, n);

        for (int i = 0; i < n; i++) {
            final int idx = i;
            int votes = i < poll.voteCounts().size() ? poll.voteCounts().get(i) : 0;
            String prefix = poll.myVoteIndex() == i ? "✓ " : "";
            int bw = (i == n - 1) ? (barW - btnW * (n - 1)) : btnW;
            Button b = Button.builder(
                            Component.literal(prefix + poll.options().get(i) + " (" + votes + ")"),
                            btn -> {
                                PacketDistributor.sendToServer(new ModNetworking.VotePollPayload(poll.pollId(), idx));
                                opacPartyExt$rebuildPollButtons();
                            })
                    .bounds(barX + i * btnW, pollY, bw, 20).build();
            this.addRenderableWidget(b);
            opacPartyExt$pollButtons.add(b);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void opacPartyExt$renderDockedCards(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Font font = Minecraft.getInstance().font;

        // Clean header strip above the standard TP / Inv / Whisper buttons (only on SINGLE_MEMBER tab for another player)
        if (opacPartyExt$isViewingOtherMember() && this.chatField != null) {
            int barX = this.chatField.getX() + 1;
            int barW = this.chatField.getWidth() - 8;
            int topY = opacPartyExt$getMemberBarTopY();

            g.fill(barX, topY, barX + barW, topY + 14, 0x55000000);
            g.renderOutline(barX, topY, barW, 14, 0xFFA0A0A0);

            PartyMemberStatusData st = ClientPartyCache.getStatus(this.viewedMember.getUUID());
            String name = this.viewedMember.getUsername();
            if (st == null) {
                g.drawString(font, name + " (Offline)", barX + 4, topY + 3, 0xFFAAAAAA, false);
            } else {
                LocalPlayer self = Minecraft.getInstance().player;
                CustomRoleData role = ClientPartyCache.resolveRole(st.roleId());
                int tx = barX + 4;
                int ty = topY + 3;

                if (role != null && !"none".equalsIgnoreCase(role.id())) {
                    String rTag = "[" + (role.abbreviation().isEmpty() ? role.name() : role.abbreviation()) + "] ";
                    g.drawString(font, rTag, tx, ty, role.color(), false);
                    tx += font.width(rTag);
                }
                g.drawString(font, name, tx, ty, 0xFFFFFFFF, false);
                tx += font.width(name) + 5;

                String meta = "";
                if (self != null && !self.getUUID().equals(st.playerId())) {
                    meta = ClientFormatUtil.isSameDimension(st.dimension())
                            ? ClientFormatUtil.formatDistance(ClientFormatUtil.distanceTo(self, st.x(), st.y(), st.z()))
                            : ClientFormatUtil.shortDimension(st.dimension());
                }
                if (st.inCombat()) meta = (meta.isEmpty() ? "" : meta + " ") + "⚔";
                if (st.lowHp()) meta = (meta.isEmpty() ? "" : meta + " ") + "♥";
                if (!meta.isEmpty()) {
                    int mColor = st.lowHp() ? 0xFFFF5555 : (st.inCombat() ? 0xFFFFAA44 : 0xFF66EEFF);
                    g.drawString(font, meta, tx, ty, mColor, false);
                }

                // Biome right-aligned if space permits
                String biome = st.prettyBiome();
                if (!biome.isEmpty()) {
                    int maxBiomeW = Math.max(0, (barX + barW - 4) - (tx + font.width(meta) + 8));
                    if (maxBiomeW >= 32) {
                        String clipped = font.plainSubstrByWidth(biome, maxBiomeW);
                        int bw = font.width(clipped);
                        g.drawString(font, clipped, barX + barW - 4 - bw, ty, 0xFFCCCCCC, false);
                    }
                }
            }
        }

        // Compact poll timer strip right above the voting buttons (inset from left border & scrollbar)
        PartyPollData poll = ClientPartyCache.getActivePoll();
        if (poll != null && this.chatField != null) {
            int barX = this.chatField.getX() + 1;
            int barW = this.chatField.getWidth() - 8;
            int topY = this.chatField.getY() - 36;
            g.fill(barX, topY, barX + barW, topY + 14, 0x66000000);
            g.renderOutline(barX, topY, barW, 14, 0xFFA0A0A0);
            long remSec = Math.max(0, (poll.expiresAtEpochMs() - System.currentTimeMillis()) / 1000L);
            String label = font.plainSubstrByWidth("Vote (" + remSec + "s): " + poll.question(), Math.max(16, barW - 8));
            g.drawString(font, label, barX + 4, topY + 3, 0xFFFFDD55, true);
        }
    }

    /**
     * Truncates long member names with "..." so they never overlap our right-aligned role/status/distance badge,
     * and draws the thin 1px HP bar + badge directly inside OPAC's original sidebar rows.
     */
    @Redirect(method = "lambda$static$2",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"))
    private static int opacPartyExt$renderMemberRowWithClip(GuiGraphics g, Font font, Component nameComp,
                                                            int nameX, int nameY, int nameColor,
                                                            GuiGraphics rowG, IPartyMember member,
                                                            int width, int height, int mouseX, int mouseY,
                                                            float partialTicks, boolean hovered, boolean selected,
                                                            Consumer<?> tooltipConsumer) {
        PartyMemberStatusData st = member != null ? ClientPartyCache.getStatus(member.getUUID()) : null;
        if (st == null) {
            return g.drawString(font, nameComp, nameX, nameY, nameColor);
        }

        LocalPlayer self = Minecraft.getInstance().player;
        CustomRoleData role = ClientPartyCache.resolveRole(st.roleId());
        StringBuilder badge = new StringBuilder();
        if (st.inCombat()) badge.append("⚔");
        if (st.lowHp()) badge.append("♥");
        if (role != null && !"none".equalsIgnoreCase(role.id()) && !role.abbreviation().isEmpty()) {
            if (!badge.isEmpty()) badge.append(' ');
            badge.append(role.abbreviation());
        }
        if (self != null && !self.getUUID().equals(member.getUUID()) && ClientFormatUtil.isSameDimension(st.dimension())) {
            if (!badge.isEmpty()) badge.append(' ');
            badge.append(ClientFormatUtil.formatDistance(ClientFormatUtil.distanceTo(self, st.x(), st.y(), st.z())));
        }

        String badgeTxt = badge.toString();
        float badgeScale = 0.85f;
        int badgeW = badgeTxt.isEmpty() ? 0 : Math.round(font.width(badgeTxt) * badgeScale);

        // Clip long usernames with "..." so they never touch or cover the role/distance badge
        Component toDraw = nameComp;
        int maxNameW = (badgeW > 0 ? (width - badgeW - 6) : (width - 4)) - nameX;
        if (maxNameW > 12 && font.width(nameComp) > maxNameW) {
            String raw = nameComp.getString();
            String ellipsis = "...";
            int avail = Math.max(4, maxNameW - font.width(ellipsis));
            String clipped = font.plainSubstrByWidth(raw, avail) + ellipsis;
            toDraw = Component.literal(clipped).setStyle(nameComp.getStyle());
        }
        int result = g.drawString(font, toDraw, nameX, nameY, nameColor);

        // Thin 1px HP bar along the bottom edge of the member row
        float hpRatio = Math.max(0.0f, Math.min(1.0f, st.health() / Math.max(1.0f, st.maxHealth())));
        int hpColor = st.lowHp() ? 0xFFFF3333 : (hpRatio > 0.6f ? 0xFF44DD55 : 0xFFFFCC33);
        int barW = Math.max(8, width - 4);
        g.fill(2, height - 2, 2 + barW, height - 1, 0x88000000);
        g.fill(2, height - 2, 2 + Math.round(barW * hpRatio), height - 1, hpColor);

        // Right-aligned compact badge at crisp 0.85x scale
        if (!badgeTxt.isEmpty()) {
            int badgeColor = st.lowHp() ? 0xFFFF5555 : (st.inCombat() ? 0xFFFFAA44 : (role != null ? role.color() : 0xFF88EEFF));
            int bx = width - badgeW - 3;
            int by = Math.round((height - 8 * badgeScale) / 2.0f);
            g.pose().pushPose();
            g.pose().translate(bx, by, 0.0f);
            g.pose().scale(badgeScale, badgeScale, 1.0f);
            g.drawString(font, badgeTxt, 0, 0, badgeColor, false);
            g.pose().popPose();
        }
        return result;
    }
}
