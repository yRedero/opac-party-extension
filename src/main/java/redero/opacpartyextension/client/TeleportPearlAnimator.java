package redero.opacpartyextension.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Plays the custom Blockbench animations (tp_windup, tp_throw, tp_land) exported from
 * player_model.bbmodel into assets/opac_party_extension/animations/tp_animations.json.
 *
 * - WINDUP: loops tp_windup (0.5s) in 3rd-person with the Ender Pearl locked to right_item in hand.
 * - THROW: plays tp_throw (0.5s / 10 ticks), keeping the pearl locked to right_item until 0.2083s
 *          and then following the exact Blockbench right_item trajectory straight up while zooming out.
 * - LANDING: drops the pearl straight down onto the arrival spot, then plays tp_land (0.25s) while
 *            zooming the camera smoothly back in and restoring the player's original perspective.
 */
public final class TeleportPearlAnimator {
    public static final byte PHASE_CANCEL = 0;
    public static final byte PHASE_WINDUP = 1;
    public static final byte PHASE_THROW = 2;
    public static final byte PHASE_LANDING = 3;

    // Exact clip durations (ticks at 20 TPS)
    public static final int THROW_DURATION_TICKS = 10;    // 0.50s (matches tp_throw length=0.5)
    public static final int LAND_DURATION_TICKS = 16;     // 0.80s: 0.30s pearl drop + 0.25s tp_land + 0.25s zoom-in
    private static final float LAND_PEARL_END_SEC = 0.30f;
    private static final double LAND_DROP_HEIGHT = 9.0;
    private static final float CAMERA_EXTRA_ZOOM = 3.2f;
    private static final float PEARL_HELD_SCALE = 0.50f;
    private static final float PEARL_FLYING_SCALE = 0.65f;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private static final ItemStack PEARL_STACK = new ItemStack(Items.ENDER_PEARL);
    private static final Map<UUID, PlayerAnimState> ACTIVE_BY_PLAYER = new HashMap<>();
    private static final java.util.Set<UUID> NEEDS_POSE_RESET = new java.util.HashSet<>();

    // Local camera override state
    private static CameraType savedCameraType = null;
    private static float currentZoomOut = 0.0f;
    private static float targetZoomOut = 0.0f;

    private static final class PlayerAnimState {
        final byte phase;
        final int duration;
        int ticks;
        boolean landSoundPlayed;
        Vec3 anchorPos;

        PlayerAnimState(byte phase, int duration, Vec3 anchorPos) {
            this.phase = phase;
            this.duration = Math.max(1, duration);
            this.anchorPos = anchorPos;
            this.ticks = 0;
        }

        float timeSec(float partialTick) {
            return (this.ticks + partialTick) / 20.0f;
        }
    }

    private TeleportPearlAnimator() {}

    public static void trigger(UUID playerId, byte phase, int durationTicks, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        boolean isLocal = mc.player != null && mc.player.getUUID().equals(playerId);

        if (phase == PHASE_CANCEL) {
            if (ACTIVE_BY_PLAYER.remove(playerId) != null) {
                NEEDS_POSE_RESET.add(playerId);
            }
            if (isLocal) {
                restoreLocalCamera();
            }
            return;
        }

        // Avoid restarting PHASE_LANDING if both tracker broadcast and direct player packet arrive together
        PlayerAnimState existing = ACTIVE_BY_PLAYER.get(playerId);
        if (phase == PHASE_LANDING && existing != null && existing.phase == PHASE_LANDING && existing.ticks <= 3) {
            return;
        }

        NEEDS_POSE_RESET.remove(playerId);

        int dur = durationTicks > 0 ? durationTicks
                : (phase == PHASE_THROW ? THROW_DURATION_TICKS : LAND_DURATION_TICKS);
        ACTIVE_BY_PLAYER.put(playerId, new PlayerAnimState(phase, dur, new Vec3(x, y, z)));

        if (isLocal) {
            if (phase == PHASE_WINDUP || phase == PHASE_THROW) {
                forceThirdPerson(mc);
            }
            if (phase == PHASE_WINDUP) {
                targetZoomOut = 0.5f;
            } else if (phase == PHASE_THROW) {
                targetZoomOut = CAMERA_EXTRA_ZOOM;
            } else if (phase == PHASE_LANDING) {
                forceThirdPerson(mc);
                currentZoomOut = Math.max(currentZoomOut, CAMERA_EXTRA_ZOOM * 0.9f);
                targetZoomOut = 0.0f;
            }
        }
    }

    private static void forceThirdPerson(Minecraft mc) {
        if (savedCameraType == null) {
            savedCameraType = mc.options.getCameraType();
        }
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private static void restoreLocalCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (savedCameraType != null) {
            mc.options.setCameraType(savedCameraType);
            savedCameraType = null;
        }
        currentZoomOut = 0.0f;
        targetZoomOut = 0.0f;
    }

    public static void clear() {
        NEEDS_POSE_RESET.addAll(ACTIVE_BY_PLAYER.keySet());
        ACTIVE_BY_PLAYER.clear();
        restoreLocalCamera();
    }

    public static boolean hasPlayerAnim(UUID playerId) {
        return ACTIVE_BY_PLAYER.containsKey(playerId) || NEEDS_POSE_RESET.contains(playerId);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }

        float zoomSpeed = (targetZoomOut > currentZoomOut) ? 0.25f : 0.18f;
        currentZoomOut = Mth.lerp(zoomSpeed, currentZoomOut, targetZoomOut);

        UUID localId = mc.player != null ? mc.player.getUUID() : null;
        boolean localFinishedLanding = false;

        Iterator<Map.Entry<UUID, PlayerAnimState>> it = ACTIVE_BY_PLAYER.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PlayerAnimState> entry = it.next();
            PlayerAnimState st = entry.getValue();
            st.ticks++;

            if (st.phase == PHASE_WINDUP || st.phase == PHASE_THROW) {
                Player p = mc.level.getPlayerByUUID(entry.getKey());
                if (p != null) {
                    st.anchorPos = p.position();
                }
            }

            if (st.phase == PHASE_LANDING && !st.landSoundPlayed && st.timeSec(0.0f) >= LAND_PEARL_END_SEC) {
                st.landSoundPlayed = true;
                mc.level.playLocalSound(st.anchorPos.x, st.anchorPos.y, st.anchorPos.z,
                        SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.0f, false);
            }

            if (localId != null && localId.equals(entry.getKey())
                    && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }

            if (st.ticks >= st.duration) {
                if (st.phase == PHASE_LANDING) {
                    it.remove();
                    NEEDS_POSE_RESET.add(entry.getKey());
                    if (localId != null && localId.equals(entry.getKey())) {
                        localFinishedLanding = true;
                    }
                } else if (st.ticks >= st.duration + 40) {
                    it.remove();
                    NEEDS_POSE_RESET.add(entry.getKey());
                    if (localId != null && localId.equals(entry.getKey())) {
                        localFinishedLanding = true;
                    }
                }
            }
        }

        if (localFinishedLanding) {
            restoreLocalCamera();
        }
    }

    /**
     * Evaluates the active Blockbench clip and applies bone rotations & positions to PlayerModel,
     * then syncs all outer skin layers (hat, sleeves, jacket, pants).
     */
    public static void applyPlayerPose(Player player, PlayerModel<?> model) {
        PlayerAnimState st = ACTIVE_BY_PLAYER.get(player.getUUID());
        if (st == null) {
            if (NEEDS_POSE_RESET.remove(player.getUUID())) {
                resetPartPositions(model);
            }
            return;
        }

        // Override sneaking/crouching & reset base transforms so other poses never corrupt the TP animation
        model.crouching = false;
        resetPartPositions(model);
        model.body.xRot = 0.0f;
        model.body.yRot = 0.0f;
        model.body.zRot = 0.0f;
        model.leftArm.xRot = 0.0f;
        model.leftArm.yRot = 0.0f;
        model.leftArm.zRot = 0.0f;
        model.rightLeg.xRot = 0.0f;
        model.rightLeg.yRot = 0.0f;
        model.rightLeg.zRot = 0.0f;
        model.leftLeg.xRot = 0.0f;
        model.leftLeg.yRot = 0.0f;
        model.leftLeg.zRot = 0.0f;

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float rawSec = st.timeSec(partialTick);

        TpAnimationData.Clip clip;
        float sampleSec;
        if (st.phase == PHASE_WINDUP) {
            clip = TpAnimationData.getClip("tp_windup");
            sampleSec = clip != null ? clip.wrapTime(rawSec) : 0.0f;
        } else if (st.phase == PHASE_THROW) {
            clip = TpAnimationData.getClip("tp_throw");
            // Play tp_throw once from 0.0s -> length (do not wrap back to 0 at end)
            sampleSec = clip != null ? Mth.clamp(rawSec, 0.0f, clip.length()) : 0.0f;
        } else if (st.phase == PHASE_LANDING) {
            if (rawSec < LAND_PEARL_END_SEC) {
                // Pearl is still falling — do not play tp_land until impact!
                return;
            }
            clip = TpAnimationData.getClip("tp_land");
            float landSec = rawSec - LAND_PEARL_END_SEC;
            sampleSec = clip != null ? Mth.clamp(landSec, 0.0f, clip.length()) : 0.0f;
        } else {
            return;
        }
        if (clip == null) return;

        applyBone(model.body, clip.bone("torso"), sampleSec);
        applyBone(model.head, clip.bone("head"), sampleSec);
        applyBone(model.rightArm, clip.bone("right_arm"), sampleSec);
        applyBone(model.leftArm, clip.bone("left_arm"), sampleSec);
        applyBone(model.rightLeg, clip.bone("right_leg"), sampleSec);
        applyBone(model.leftLeg, clip.bone("left_leg"), sampleSec);

        // Lock ALL outer skin layers (positions + rotations) to the base parts
        model.hat.copyFrom(model.head);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void resetPartPositions(PlayerModel<?> model) {
        resetPartPos(model.body);
        resetPartPos(model.head);
        resetPartPos(model.rightArm);
        resetPartPos(model.leftArm);
        resetPartPos(model.rightLeg);
        resetPartPos(model.leftLeg);
        model.hat.copyFrom(model.head);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void resetPartPos(ModelPart part) {
        PartPose init = part.getInitialPose();
        part.x = init.x;
        part.y = init.y;
        part.z = init.z;
    }

    private static void applyBone(ModelPart part, TpAnimationData.BoneTrack track, float timeSec) {
        if (track == null) return;
        if (track.hasRotation()) {
            Vector3f r = track.sampleRotation(timeSec);
            // Verified Bedrock Blockbench -> Java ModelPart sign mapping:
            // xRot = -bbX, yRot = -bbY, zRot = +bbZ
            part.xRot = -r.x * DEG_TO_RAD;
            part.yRot = -r.y * DEG_TO_RAD;
            part.zRot = r.z * DEG_TO_RAD;
        }
        if (track.hasPosition()) {
            Vector3f p = track.samplePosition(timeSec);
            PartPose init = part.getInitialPose();
            // Absolute offset from initial pose (never accumulates!)
            part.x = init.x - p.x;
            part.y = init.y - p.y;
            part.z = init.z + p.z;
        }
    }

    public static boolean isLocalPlayerAnimating() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && ACTIVE_BY_PLAYER.containsKey(mc.player.getUUID());
    }

    public static void onMovementInputUpdate(MovementInputUpdateEvent event) {
        if (isLocalPlayerAnimating()) {
            // Allow WASD walking, but block sneaking & jumping so they don't interfere with the TP animation
            event.getInput().shiftKeyDown = false;
            event.getInput().jumping = false;
        }
    }

    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (isLocalPlayerAnimating()) {
            // Block breaking blocks, attacking, placing, and using items while teleporting
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        PlayerAnimState st = ACTIVE_BY_PLAYER.get(event.getEntity().getUUID());
        if (st != null && st.phase == PHASE_LANDING) {
            float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            if (st.timeSec(partialTick) < LAND_PEARL_END_SEC) {
                // Hide player while the pearl is still dropping so they materialize right on impact
                event.setCanceled(true);
            }
        }
    }

    public static void onCalculateCameraDistance(CalculateDetachedCameraDistanceEvent event) {
        if (currentZoomOut > 0.01f) {
            event.setDistance(event.getDistance() + currentZoomOut);
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE_BY_PLAYER.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ItemRenderer itemRenderer = mc.getItemRenderer();

        for (Map.Entry<UUID, PlayerAnimState> entry : ACTIVE_BY_PLAYER.entrySet()) {
            PlayerAnimState st = entry.getValue();
            float rawSec = st.timeSec(partialTick);
            Vec3 worldPos = computePearlWorldPos(level, entry.getKey(), st, rawSec, partialTick);
            if (worldPos == null) continue;

            boolean isHeld = (st.phase == PHASE_WINDUP) || (st.phase == PHASE_THROW && rawSec < 0.2083f);
            float scale = isHeld ? PEARL_HELD_SCALE : PEARL_FLYING_SCALE;

            poseStack.pushPose();
            poseStack.translate(worldPos.x - camPos.x, worldPos.y - camPos.y, worldPos.z - camPos.z);
            if (!isHeld) {
                float spin = (st.ticks + partialTick) * 32.0f;
                poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            } else {
                Player p = level.getPlayerByUUID(entry.getKey());
                float yaw = p != null ? Mth.lerp(partialTick, p.yBodyRotO, p.yBodyRot) : 0.0f;
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw + 90.0f));
            }
            poseStack.scale(scale, scale, scale);

            // FIXED display context is centered dead on (0,0,0) with zero vertical float offset
            itemRenderer.renderStatic(
                    PEARL_STACK,
                    ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffers,
                    level,
                    0
            );
            poseStack.popPose();
        }
        buffers.endBatch();
    }

    /**
     * Evaluates the exact Blockbench world-space position of right_item (parented to right_arm)
     * in pixels and converts it into Minecraft world coordinates relative to the player.
     */
    private static Vec3 computePearlWorldPos(ClientLevel level, UUID playerId, PlayerAnimState st,
                                             float rawSec, float partialTick) {
        Player p = level.getPlayerByUUID(playerId);

        if (st.phase == PHASE_LANDING) {
            if (rawSec >= LAND_PEARL_END_SEC) return null;
            float fallT = Mth.clamp(rawSec / LAND_PEARL_END_SEC, 0.0f, 1.0f);
            double y = st.anchorPos.y + LAND_DROP_HEIGHT * (1.0 - fallT * fallT) + 0.25;
            return new Vec3(st.anchorPos.x, y, st.anchorPos.z);
        }

        TpAnimationData.Clip clip = TpAnimationData.getClip(st.phase == PHASE_WINDUP ? "tp_windup" : "tp_throw");
        if (clip == null) return null;
        float sampleSec = (st.phase == PHASE_WINDUP)
                ? clip.wrapTime(rawSec)
                : Mth.clamp(rawSec, 0.0f, clip.length());

        // Blockbench bone pivots (in pixels):
        // right_arm shoulder = (5, 22, 0), hand center = (5.5, 12, 0) -> local offset (0.5, -10, 0)
        // (When itemPos != 0 after 0.2083s release, it follows the exact Blockbench right_item trajectory!)
        TpAnimationData.BoneTrack armTrack = clip.bone("right_arm");
        TpAnimationData.BoneTrack itemTrack = clip.bone("right_item");
        Vector3f armRot = armTrack != null ? armTrack.sampleRotation(sampleSec) : new Vector3f();
        Vector3f armPos = armTrack != null ? armTrack.samplePosition(sampleSec) : new Vector3f();
        Vector3f itemPos = itemTrack != null ? itemTrack.samplePosition(sampleSec) : new Vector3f();

        // Point in right_arm local frame (pixels) — centered right inside the hand fist:
        double lx = 0.5 + itemPos.x;
        double ly = -10.0 + itemPos.y;
        double lz = itemPos.z;

        // Rotate around X by +bbRotX (verified exact match to player_model.bbmodel right_item trajectory!)
        double ax = armRot.x * DEG_TO_RAD;
        double ry = ly * Math.cos(ax) - lz * Math.sin(ax);
        double rz = ly * Math.sin(ax) + lz * Math.cos(ax);

        // Model-space coordinates in blocks (16 pixels = 1 block):
        // BB +X = player right, BB +Y = up, BB +Z = back (forward = -Z)
        double rightBlocks = (5.0 + armPos.x + lx) / 16.0;
        double upBlocks = (22.0 + armPos.y + ry) / 16.0;
        double fwdBlocks = -(armPos.z + rz) / 16.0;

        Vec3 base = p != null ? p.getPosition(partialTick) : st.anchorPos;
        float yawRad = p != null ? (float) Math.toRadians(Mth.lerp(partialTick, p.yBodyRotO, p.yBodyRot)) : 0.0f;

        // Convert player-local (right, up, forward) to world (X, Y, Z)
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);

        return base.add(
                rightX * rightBlocks + fwdX * fwdBlocks,
                upBlocks,
                rightZ * rightBlocks + fwdZ * fwdBlocks
        );
    }
}
