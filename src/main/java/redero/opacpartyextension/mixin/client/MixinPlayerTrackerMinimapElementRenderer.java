package redero.opacpartyextension.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import redero.opacpartyextension.client.ClientFormatUtil;
import redero.opacpartyextension.client.ClientPartyCache;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.PartyMemberStatusData;
import xaero.common.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.hud.minimap.element.render.MinimapElementRenderInfo;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.element.render.MinimapElementRenderer;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderContext;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderer;
import xaero.hud.render.util.RenderBufferUtil;

/**
 * Extends Xaero/OPaC's native in-world party member marker with a clean, non-overlapping hierarchy:
 * - Line 1 (left of icon, native nameScale): Player Name
 * - Line 2 (0.65x, right-aligned below name): [ROLE] · distance (plus ⚔ / ♥)
 * - Line 3 (0.56x, muted gray, optional): Biome
 * Nothing is stacked under the icon itself, so labels never collide.
 */
@Mixin(value = PlayerTrackerMinimapElementRenderer.class, remap = false)
public abstract class MixinPlayerTrackerMinimapElementRenderer
        extends MinimapElementRenderer<PlayerTrackerMinimapElement<?>, PlayerTrackerMinimapElementRenderContext> {

    @Shadow private MultiBufferSource.BufferSource minimapBufferSource;
    @Shadow private float nameScale;

    protected MixinPlayerTrackerMinimapElementRenderer(PlayerTrackerMinimapElementRenderContext context,
                                                       xaero.hud.minimap.element.render.MinimapElementReader<PlayerTrackerMinimapElement<?>, PlayerTrackerMinimapElementRenderContext> reader,
                                                       xaero.hud.minimap.element.render.MinimapElementRenderProvider<PlayerTrackerMinimapElement<?>, PlayerTrackerMinimapElementRenderContext> provider) {
        super(reader, provider, context);
    }

    @Inject(method = "preRender", at = @At("TAIL"))
    private void opacPartyExt$scaleNativeMarker(MinimapElementRenderInfo renderInfo,
                                                MultiBufferSource.BufferSource vanillaBufferSource,
                                                MultiTextureRenderTypeRendererProvider multiTextureRenderTypeRenderers,
                                                CallbackInfo ci) {
        if (renderInfo.location == MinimapElementRenderLocation.IN_WORLD) {
            float mult = ClientConfig.IN_WORLD_MARKER_SCALE.get().floatValue();
            this.context.iconScale *= mult;
            this.nameScale *= mult;
        }
    }

    @Inject(method = "renderElement(Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElement;ZZDFDDLxaero/hud/minimap/element/render/MinimapElementRenderInfo;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Font;drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
                    shift = At.Shift.AFTER))
    private void opacPartyExt$drawInfoBelowName(PlayerTrackerMinimapElement<?> element,
                                                boolean highlighted,
                                                boolean outOfBounds,
                                                double optionalDepth,
                                                float optionalScale,
                                                double partialX,
                                                double partialY,
                                                MinimapElementRenderInfo renderInfo,
                                                GuiGraphics graphics,
                                                MultiBufferSource.BufferSource vanillaBufferSource,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (renderInfo.location != MinimapElementRenderLocation.IN_WORLD) return;
        if (element == null) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null || self.getUUID().equals(element.getPlayerId())) return;

        boolean sameDim = element.getDimension() != null && mc.level.dimension().equals(element.getDimension());
        if (!sameDim && !ClientConfig.SHOW_OTHER_DIMENSIONS.get()) return;

        PartyMemberStatusData status = ClientPartyCache.getStatus(element.getPlayerId());
        CustomRoleData role = status != null ? ClientPartyCache.resolveRole(status.roleId()) : null;

        // Line 2: compact [ROLE] · distance (0.65x smaller than name)
        StringBuilder line2 = new StringBuilder();
        if (ClientConfig.SHOW_IN_WORLD_STATUS_LABELS.get() && ClientConfig.SHOW_ROLE_TAG.get()
                && role != null && !"none".equalsIgnoreCase(role.id())) {
            line2.append('[').append(role.abbreviation().isEmpty() ? role.name() : role.abbreviation()).append(']');
        }
        if (ClientConfig.SHOW_IN_WORLD_DISTANCE_LABELS.get()) {
            String dist = sameDim
                    ? ClientFormatUtil.formatDistance(ClientFormatUtil.distanceTo(self, element.getX(), element.getY(), element.getZ()))
                    : ClientFormatUtil.shortDimension(element.getDimension().location());
            if (!dist.isEmpty()) {
                if (!line2.isEmpty()) line2.append(" · ");
                line2.append(dist);
            }
        }
        if (status != null && ClientConfig.SHOW_IN_WORLD_STATUS_LABELS.get()) {
            if (ClientConfig.SHOW_COMBAT_LABEL.get() && status.inCombat()) line2.append(" ⚔");
            if (ClientConfig.SHOW_LOW_HP_LABEL.get() && status.lowHp()) line2.append(" ♥");
        }

        Font font = mc.font;
        PoseStack pose = graphics.pose();

        // Xaero's name box ends at y = 5.0; attach Line 2 & Line 3 flush (0px gap)
        float yCursor = 5.0f;
        if (!line2.isEmpty()) {
            String txt = line2.toString();
            int w = font.width(txt);
            int color = (status != null && status.lowHp()) ? 0xFFFF5555
                    : ((status != null && status.inCombat()) ? 0xFFFFAA44
                    : (role != null && !"none".equalsIgnoreCase(role.id()) ? role.color() : 0xFF88EEFF));

            float s2 = 0.82f;
            pose.pushPose();
            pose.translate(0.0, yCursor + s2, 0.0);
            pose.scale(s2, s2, 1.0f);
            RenderBufferUtil.addColoredRect(pose.last().pose(), this.context.coloredBackgroundConsumer,
                    -w - 1.5f, -1.0f, w + 3, 10, 0.0f, 0.0f, 0.0f, 0.42f);
            font.drawInBatch(txt, -w, 0.0f, color, false,
                    pose.last().pose(), this.minimapBufferSource, Font.DisplayMode.NORMAL, 0, 15728880);
            pose.popPose();
            yCursor += 10.0f * s2;
        }

        // Line 3: compact biome flush beneath Line 2 (0.68x muted gray)
        if (status != null && ClientConfig.SHOW_BIOME_IN_WORLD.get() && ClientConfig.SHOW_BIOME_LABEL.get()) {
            String biome = status.prettyBiome();
            if (!biome.isEmpty()) {
                int bw = font.width(biome);
                float s3 = 0.68f;
                pose.pushPose();
                pose.translate(0.0, yCursor + s3, 0.0);
                pose.scale(s3, s3, 1.0f);
                RenderBufferUtil.addColoredRect(pose.last().pose(), this.context.coloredBackgroundConsumer,
                        -bw - 1.5f, -1.0f, bw + 3, 10, 0.0f, 0.0f, 0.0f, 0.35f);
                font.drawInBatch(biome, -bw, 0.0f, 0xFFCCCCCC, false,
                        pose.last().pose(), this.minimapBufferSource, Font.DisplayMode.NORMAL, 0, 15728880);
                pose.popPose();
            }
        }
    }
}
