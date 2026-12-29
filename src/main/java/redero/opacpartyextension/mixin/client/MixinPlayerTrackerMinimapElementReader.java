package redero.opacpartyextension.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import redero.opacpartyextension.config.ClientConfig;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementReader;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderContext;

@Mixin(value = PlayerTrackerMinimapElementReader.class, remap = false)
public abstract class MixinPlayerTrackerMinimapElementReader {

    @Inject(method = "isHidden(Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElement;Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElementRenderContext;)Z",
            at = @At("HEAD"), cancellable = true)
    private void opacPartyExt$hideOtherDimensions(PlayerTrackerMinimapElement<?> element,
                                                  PlayerTrackerMinimapElementRenderContext context,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (ClientConfig.SHOW_OTHER_DIMENSIONS.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || element == null) return;
        ResourceKey<Level> elementDim = element.getDimension();
        if (elementDim != null && !mc.level.dimension().equals(elementDim)) {
            cir.setReturnValue(true);
        }
    }
}
