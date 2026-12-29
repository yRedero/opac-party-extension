package redero.opacpartyextension.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import redero.opacpartyextension.client.ClientFormatUtil;
import redero.opacpartyextension.client.ClientPartyCache;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.PartyMemberStatusData;
import xaero.map.element.render.ElementRenderInfo;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.map.radar.tracker.PlayerTrackerMapElement;
import xaero.map.radar.tracker.PlayerTrackerMapElementRenderer;

/**
 * Matches the in-world HUD layout on Xaero's World Map:
 * - Line 1 (left of icon, native name): Player Name
 * - Line 2 (flush below name, right-aligned): [ROLE] · distance (plus ⚔ / ♥, optional biome)
 * Nothing is drawn underneath the icon itself, so the white head border never overlaps labels.
 */
@Mixin(value = PlayerTrackerMapElementRenderer.class, remap = false)
public abstract class MixinPlayerTrackerMapElementRenderer {

    @Inject(method = "renderElement(Lxaero/map/radar/tracker/PlayerTrackerMapElement;ZDFDDLxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I",
                    shift = At.Shift.AFTER))
    private void opacPartyExt$drawInfoBelowName(PlayerTrackerMapElement<?> element,
                                                boolean hovered,
                                                double optionalDepth,
                                                float optionalScale,
                                                double partialX,
                                                double partialY,
                                                ElementRenderInfo renderInfo,
                                                GuiGraphics graphics,
                                                MultiBufferSource.BufferSource bufferSource,
                                                MultiTextureRenderTypeRendererProvider rendererProvider,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (element == null) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null || self.getUUID().equals(element.getPlayerId())) return;

        boolean sameDim = element.getDimension() != null && mc.level.dimension().equals(element.getDimension());
        if (!sameDim && !ClientConfig.SHOW_OTHER_DIMENSIONS.get()) return;

        float fade = element.getFadeAnim() == null ? (hovered ? 1.0f : 0.0f) : (float) element.getFadeAnim().getCurrent();
        int alpha = Math.round(fade * 255.0f);
        if (alpha <= 4) return;

        PartyMemberStatusData status = ClientPartyCache.getStatus(element.getPlayerId());
        CustomRoleData role = status != null ? ClientPartyCache.resolveRole(status.roleId()) : null;

        StringBuilder line2 = new StringBuilder();
        if (ClientConfig.SHOW_MAP_STATUS_LABELS.get() && ClientConfig.SHOW_ROLE_TAG.get()
                && role != null && !"none".equalsIgnoreCase(role.id())) {
            line2.append('[').append(role.abbreviation().isEmpty() ? role.name() : role.abbreviation()).append(']');
        }
        if (ClientConfig.SHOW_MAP_DISTANCE_LABELS.get()) {
            String dist = sameDim
                    ? ClientFormatUtil.formatDistance(ClientFormatUtil.distanceTo(self, element.getX(), element.getY(), element.getZ()))
                    : ClientFormatUtil.shortDimension(element.getDimension().location());
            if (!dist.isEmpty()) {
                if (!line2.isEmpty()) line2.append(" · ");
                line2.append(dist);
            }
        }
        if (status != null && ClientConfig.SHOW_MAP_STATUS_LABELS.get()) {
            if (ClientConfig.SHOW_COMBAT_LABEL.get() && status.inCombat()) line2.append(" ⚔");
            if (ClientConfig.SHOW_LOW_HP_LABEL.get() && status.lowHp()) line2.append(" ♥");
        }
        if (line2.isEmpty()) return;

        String txt = line2.toString();
        Font font = mc.font;
        int sw = font.width(txt);
        int bgAlpha = Math.round(fade * 119.0f);
        int baseColor = (status != null && status.lowHp()) ? 0xFF5555
                : ((status != null && status.inCombat()) ? 0xFFAA44
                : (role != null && !"none".equalsIgnoreCase(role.id()) ? (role.color() & 0x00FFFFFF) : 0x66EEFF));

        float s2 = 0.85f;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // Flush below Xaero's name box (y = 6.0), right-aligned at x = -8.0 (same frame as name)
        pose.translate(-8.0, 6.0 + s2, 0.0);
        pose.scale(s2, s2, 1.0f);
        graphics.fill(-sw - 2, -1, 1, 9, (bgAlpha << 24));
        graphics.drawString(font, txt, -sw, 0, (alpha << 24) | baseColor, false);
        pose.popPose();
    }

    @Inject(method = "renderElement(Lxaero/map/radar/tracker/PlayerTrackerMapElement;ZDFDDLxaero/map/element/render/ElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;)Z",
            at = @At(value = "INVOKE",
                    target = "Lxaero/map/radar/tracker/TrackedPlayerIconManager;getIcon(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/client/multiplayer/PlayerInfo;Lxaero/map/radar/tracker/PlayerTrackerMapElement;)Lxaero/map/icon/XaeroIcon;"))
    private void opacPartyExt$scaleIconOnly(PlayerTrackerMapElement<?> element,
                                            boolean hovered,
                                            double optionalDepth,
                                            float optionalScale,
                                            double partialX,
                                            double partialY,
                                            ElementRenderInfo renderInfo,
                                            GuiGraphics graphics,
                                            MultiBufferSource.BufferSource bufferSource,
                                            MultiTextureRenderTypeRendererProvider rendererProvider,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (element == null) return;
        float markerScale = ClientConfig.MAP_MARKER_SCALE.get().floatValue();
        if (Math.abs(markerScale - 1.0f) > 0.01f) {
            graphics.pose().scale(markerScale, markerScale, 1.0f);
        }
    }
}
