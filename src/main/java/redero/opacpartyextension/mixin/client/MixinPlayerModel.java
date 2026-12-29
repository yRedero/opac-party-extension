package redero.opacpartyextension.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import redero.opacpartyextension.client.TeleportPearlAnimator;

/**
 * Applies the 3rd-person Ender Pearl wind-up, full upward throw swing, and landing settle pose
 * directly on PlayerModel and immediately syncs all outer skin layers (hat, sleeves, jacket, pants).
 */
@Mixin(PlayerModel.class)
public abstract class MixinPlayerModel<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void opacPartyExt$applyTeleportPose(T entity, float limbSwing, float limbSwingAmount,
                                                float ageInTicks, float netHeadYaw, float headPitch,
                                                CallbackInfo ci) {
        if (entity instanceof Player player && TeleportPearlAnimator.hasPlayerAnim(player.getUUID())) {
            TeleportPearlAnimator.applyPlayerPose(player, (PlayerModel<?>) (Object) this);
        }
    }
}
