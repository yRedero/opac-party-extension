package redero.opacpartyextension.server;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.TpPricingSnapshot;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class TeleportManager {
    private static final Map<UUID, PendingRequest> PENDING_BY_RECEIVER = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveCast> ACTIVE_CASTS = new ConcurrentHashMap<>();
    private static final List<DeferredLanding> DEFERRED_LANDINGS = new ArrayList<>();

    private static final class DeferredLanding {
        final UUID playerId;
        final double x, y, z;
        int delayTicks;

        DeferredLanding(UUID playerId, double x, double y, double z, int delayTicks) {
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.delayTicks = delayTicks;
        }
    }

    private record PendingRequest(
            UUID senderId,
            UUID receiverId,
            UUID teleporterId,
            UUID destinationPlayerId,
            UUID payerId,
            int xpPointsCost,
            boolean isInvite,
            boolean freeCreative,
            long expiresAtMs
    ) {}

    private static final class ActiveCast {
        final UUID teleporterId;
        final UUID destinationPlayerId;
        final UUID payerId;
        final int xpPointsCost;
        final boolean freeCreative;
        final String destinationName;
        final Vec3 startPos;
        final ResourceKey<Level> startDim;
        final int totalTicks;
        int ticksElapsed;

        ActiveCast(UUID teleporterId, UUID destinationPlayerId, UUID payerId, int xpPointsCost, boolean freeCreative,
                   String destinationName, Vec3 startPos, ResourceKey<Level> startDim, int totalTicks) {
            this.teleporterId = teleporterId;
            this.destinationPlayerId = destinationPlayerId;
            this.payerId = payerId;
            this.xpPointsCost = xpPointsCost;
            this.freeCreative = freeCreative;
            this.destinationName = destinationName;
            this.startPos = startPos;
            this.startDim = startDim;
            this.totalTicks = totalTicks;
        }
    }

    private TeleportManager() {}

    public static boolean isCreativeFree(ServerPlayer player) {
        return ServerConfig.TP_FREE_IN_CREATIVE.get() && player.isCreative();
    }

    public static TpPricingSnapshot getCurrentPricingSnapshot() {
        return new TpPricingSnapshot(
                ServerConfig.TP_BASE_XP_POINTS.get(),
                ServerConfig.TP_XP_POINTS_PER_LEVEL.get(),
                ServerConfig.TP_DISTANCE_PER_EXTRA_XP_POINT.get(),
                ServerConfig.TP_CROSS_DIMENSION_EXTRA_XP_POINTS.get(),
                ServerConfig.TP_INVITE_COST_MULTIPLIER.get(),
                ServerConfig.TP_FREE_IN_CREATIVE.get()
        );
    }

    /**
     * Exact current XP points computed from vanilla level + bar progress (never stale).
     */
    public static int getCurrentTotalXpPoints(ServerPlayer player) {
        return TpPricingSnapshot.computeTotalXpPoints(player.experienceLevel, player.experienceProgress);
    }

    public static int calculateXpPointCost(ServerPlayer payer, ServerPlayer teleporter, ServerPlayer destination, boolean isInvite) {
        boolean crossDim = !teleporter.level().dimension().equals(destination.level().dimension());
        double dist = crossDim ? 0.0 : teleporter.position().distanceTo(destination.position());
        return getCurrentPricingSnapshot().calculateCost(
                payer.experienceLevel, payer.isCreative(), dist, crossDim, isInvite);
    }

    public static boolean isTargetAllowed(MinecraftServer server, UUID senderId, UUID targetId) {
        if (senderId.equals(targetId)) return false;
        return switch (ServerConfig.TP_TARGET_SCOPE.get()) {
            case PARTY_ONLY -> StatusManager.areSameParty(server, senderId, targetId);
            case PARTY_AND_ALLIES -> StatusManager.areAllies(server, senderId, targetId);
            case EVERYONE -> true;
        };
    }

    public static void sendRequest(ServerPlayer sender, UUID targetId, boolean isInvite) {
        MinecraftServer server = sender.getServer();
        if (server == null) return;
        ServerPlayer target = server.getPlayerList().getPlayer(targetId);
        if (target == null) {
            sender.sendSystemMessage(Component.literal("[Party] Player is not online.").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isTargetAllowed(server, sender.getUUID(), target.getUUID())) {
            sender.sendSystemMessage(Component.literal("[Party] You are not allowed to teleport with this player.").withStyle(ChatFormatting.RED));
            return;
        }

        ServerPlayer teleporter = isInvite ? target : sender;
        ServerPlayer destination = isInvite ? sender : target;
        boolean freeCreative = isCreativeFree(sender);

        if (!freeCreative && ServerConfig.TP_BLOCK_UNVISITED_DIMENSIONS.get()
                && !StatusManager.hasVisitedDimension(teleporter, destination.level().dimension())) {
            String msg = isInvite
                    ? "[Party] " + teleporter.getGameProfile().getName() + " has not visited this dimension yet."
                    : "[Party] You have not visited that dimension yet.";
            sender.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED));
            return;
        }

        if (!freeCreative && ServerConfig.TP_BLOCK_IN_COMBAT.get() && CombatTracker.isInCombat(teleporter.getUUID())) {
            sender.sendSystemMessage(Component.literal("[Party] Cannot teleport while in combat.").withStyle(ChatFormatting.RED));
            return;
        }

        int cost = calculateXpPointCost(sender, teleporter, destination, isInvite);
        int have = getCurrentTotalXpPoints(sender);
        if (!freeCreative && have < cost) {
            sender.sendSystemMessage(Component.literal("[Party] Not enough XP. Required: " + cost + " XP (you have " + have + " XP).")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        long expiresAt = System.currentTimeMillis() + ServerConfig.TP_REQUEST_TIMEOUT_SECONDS.get() * 1000L;
        PendingRequest req = new PendingRequest(
                sender.getUUID(), target.getUUID(),
                teleporter.getUUID(), destination.getUUID(),
                sender.getUUID(), cost, isInvite, freeCreative, expiresAt
        );
        PENDING_BY_RECEIVER.put(target.getUUID(), req);

        String costText = cost <= 0 ? "Free" : cost + " XP";
        if (isInvite) {
            sender.sendSystemMessage(Component.literal("[Party] Invited " + target.getGameProfile().getName()
                    + " to teleport to you (cost to you: " + costText + ").").withStyle(ChatFormatting.AQUA));
        } else {
            sender.sendSystemMessage(Component.literal("[Party] Teleport request sent to " + target.getGameProfile().getName()
                    + " (cost: " + costText + ").").withStyle(ChatFormatting.AQUA));
        }

        MutableComponent prompt = Component.literal(isInvite
                        ? "[Party] " + sender.getGameProfile().getName() + " invited you to teleport to them. "
                        : "[Party] " + sender.getGameProfile().getName() + " wants to teleport to you. ")
                .withStyle(ChatFormatting.GOLD);

        MutableComponent accept = Component.literal("[Accept]")
                .withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ptpaccept"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to accept teleport"))));

        MutableComponent deny = Component.literal("[Deny]")
                .withStyle(s -> s.withColor(ChatFormatting.RED).withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ptpdeny"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to deny teleport"))));

        target.sendSystemMessage(prompt.append(accept).append(" ").append(deny));
    }

    public static void accept(ServerPlayer receiver) {
        PendingRequest req = PENDING_BY_RECEIVER.remove(receiver.getUUID());
        if (req == null || req.expiresAtMs() < System.currentTimeMillis()) {
            receiver.sendSystemMessage(Component.literal("[Party] No active teleport request.").withStyle(ChatFormatting.RED));
            return;
        }
        MinecraftServer server = receiver.getServer();
        if (server == null) return;

        ServerPlayer teleporter = server.getPlayerList().getPlayer(req.teleporterId());
        ServerPlayer destination = server.getPlayerList().getPlayer(req.destinationPlayerId());
        ServerPlayer payer = server.getPlayerList().getPlayer(req.payerId());
        if (teleporter == null || destination == null || payer == null) {
            receiver.sendSystemMessage(Component.literal("[Party] One of the players is no longer online.").withStyle(ChatFormatting.RED));
            return;
        }

        boolean freeCreative = req.freeCreative() || isCreativeFree(payer);
        if (!freeCreative && ServerConfig.TP_BLOCK_UNVISITED_DIMENSIONS.get()
                && !StatusManager.hasVisitedDimension(teleporter, destination.level().dimension())) {
            teleporter.sendSystemMessage(Component.literal("[Party] Teleport blocked: destination dimension has not been visited yet.").withStyle(ChatFormatting.RED));
            return;
        }

        // Recalculate XP cost live at acceptance time (distance / dimension / level may have changed)
        int liveCost = calculateXpPointCost(payer, teleporter, destination, req.isInvite());
        if (!freeCreative && getCurrentTotalXpPoints(payer) < liveCost) {
            payer.sendSystemMessage(Component.literal("[Party] Teleport failed: not enough XP (" + liveCost + " XP required).").withStyle(ChatFormatting.RED));
            return;
        }
        if (!freeCreative && liveCost != req.xpPointsCost()) {
            payer.sendSystemMessage(Component.literal("[Party] Updated teleport cost: " + liveCost + " XP.").withStyle(ChatFormatting.GRAY));
        }

        int castTicks = ServerConfig.TP_CAST_SECONDS.get() * 20;
        if (castTicks <= 0) {
            completeTeleport(teleporter, destination, payer, liveCost, freeCreative);
            return;
        }

        ActiveCast cast = new ActiveCast(
                teleporter.getUUID(), destination.getUUID(), payer.getUUID(),
                liveCost, freeCreative,
                destination.getGameProfile().getName(),
                teleporter.position(), teleporter.level().dimension(), castTicks
        );
        ACTIVE_CASTS.put(teleporter.getUUID(), cast);
        teleporter.sendSystemMessage(Component.literal("[Party] Teleporting to " + cast.destinationName
                + " (" + ServerConfig.TP_CAST_SECONDS.get() + "s). Taking damage cancels!").withStyle(ChatFormatting.AQUA));
        int windupTicks = Math.max(1, castTicks - 10);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(teleporter, new ModNetworking.TeleportAnimPayload(
                teleporter.getUUID(), (byte) 1, windupTicks, teleporter.getX(), teleporter.getY(), teleporter.getZ()));
    }

    public static void deny(ServerPlayer receiver) {
        PendingRequest req = PENDING_BY_RECEIVER.remove(receiver.getUUID());
        if (req == null) {
            receiver.sendSystemMessage(Component.literal("[Party] No active teleport request.").withStyle(ChatFormatting.RED));
            return;
        }
        receiver.sendSystemMessage(Component.literal("[Party] Teleport request denied.").withStyle(ChatFormatting.YELLOW));
        MinecraftServer server = receiver.getServer();
        if (server != null) {
            ServerPlayer sender = server.getPlayerList().getPlayer(req.senderId());
            if (sender != null) {
                sender.sendSystemMessage(Component.literal("[Party] " + receiver.getGameProfile().getName() + " denied the teleport request.").withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    public static void cancelCast(ServerPlayer player, String reason) {
        ActiveCast cast = ACTIVE_CASTS.remove(player.getUUID());
        if (cast != null) {
            player.sendSystemMessage(Component.literal("[Party] Teleport cancelled: " + reason).withStyle(ChatFormatting.RED));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ModNetworking.TeleportAnimPayload(
                    player.getUUID(), (byte) 0, 0, player.getX(), player.getY(), player.getZ()));
            player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 0.9f);
        }
    }

    public static void onPlayerDamaged(ServerPlayer player) {
        if (ACTIVE_CASTS.containsKey(player.getUUID())) {
            cancelCast(player, "you took damage!");
        }
    }

    public static boolean isCasting(UUID playerId) {
        return ACTIVE_CASTS.containsKey(playerId);
    }

    public static void onLogout(UUID playerId) {
        PENDING_BY_RECEIVER.remove(playerId);
        ACTIVE_CASTS.remove(playerId);
    }

    public static void clearAll() {
        PENDING_BY_RECEIVER.clear();
        ACTIVE_CASTS.clear();
        DEFERRED_LANDINGS.clear();
    }

    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        PENDING_BY_RECEIVER.entrySet().removeIf(e -> e.getValue().expiresAtMs() < now);

        if (!DEFERRED_LANDINGS.isEmpty()) {
            Iterator<DeferredLanding> dit = DEFERRED_LANDINGS.iterator();
            while (dit.hasNext()) {
                DeferredLanding dl = dit.next();
                dl.delayTicks--;
                if (dl.delayTicks <= 0) {
                    dit.remove();
                    ServerPlayer p = server.getPlayerList().getPlayer(dl.playerId);
                    if (p != null) {
                        PacketDistributor.sendToPlayer(p, new ModNetworking.TeleportAnimPayload(
                                p.getUUID(), (byte) 3, 16, dl.x, dl.y, dl.z));
                    }
                }
            }
        }

        Iterator<Map.Entry<UUID, ActiveCast>> it = ACTIVE_CASTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveCast> entry = it.next();
            ActiveCast cast = entry.getValue();
            ServerPlayer teleporter = server.getPlayerList().getPlayer(cast.teleporterId);
            ServerPlayer destination = server.getPlayerList().getPlayer(cast.destinationPlayerId);
            ServerPlayer payer = server.getPlayerList().getPlayer(cast.payerId);

            if (teleporter == null || destination == null || payer == null) {
                it.remove();
                if (teleporter != null) {
                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(teleporter, new ModNetworking.TeleportAnimPayload(
                            teleporter.getUUID(), (byte) 0, 0, teleporter.getX(), teleporter.getY(), teleporter.getZ()));
                }
                continue;
            }

            if (ServerConfig.TP_CANCEL_ON_MOVE.get()) {
                if (!teleporter.level().dimension().equals(cast.startDim)
                        || teleporter.position().distanceToSqr(cast.startPos) > 1.5) {
                    it.remove();
                    teleporter.sendSystemMessage(Component.literal("[Party] Teleport cancelled: you moved!").withStyle(ChatFormatting.RED));
                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(teleporter, new ModNetworking.TeleportAnimPayload(
                            teleporter.getUUID(), (byte) 0, 0, teleporter.getX(), teleporter.getY(), teleporter.getZ()));
                    continue;
                }
            }

            cast.ticksElapsed++;

            if (cast.ticksElapsed == Math.max(1, cast.totalTicks - 10)) {
                playThrowAnimation(teleporter);
            }

            if (cast.ticksElapsed >= cast.totalTicks) {
                it.remove();
                completeTeleport(teleporter, destination, payer, cast.xpPointsCost, cast.freeCreative);
            }
        }
    }

    private static void completeTeleport(ServerPlayer teleporter, ServerPlayer destination,
                                         ServerPlayer payer, int xpPointsCost, boolean freeCreative) {
        boolean free = freeCreative || isCreativeFree(payer);
        if (!free) {
            if (getCurrentTotalXpPoints(payer) < xpPointsCost) {
                payer.sendSystemMessage(Component.literal("[Party] Teleport failed: not enough XP (" + xpPointsCost + " XP required).").withStyle(ChatFormatting.RED));
                return;
            }
            if (xpPointsCost > 0) {
                payer.giveExperiencePoints(-xpPointsCost);
            }
        }

        ServerLevel destLevel = destination.serverLevel();
        boolean crossDim = !teleporter.level().dimension().equals(destLevel.dimension());
        double dx = destination.getX();
        double dy = destination.getY();
        double dz = destination.getZ();

        teleporter.teleportTo(destLevel, dx, dy, dz, destination.getYRot(), destination.getXRot());
        StatusManager.recordVisitedDimension(teleporter, destLevel.dimension());

        ModNetworking.TeleportAnimPayload landPayload = new ModNetworking.TeleportAnimPayload(
                teleporter.getUUID(), (byte) 3, 16, dx, dy, dz);
        // Send to destination & everyone already tracking destination
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(destination, landPayload);
        // Always explicitly deliver to teleporter (chunk tracker may not include them on the same tick;
        // defer 2 ticks on cross-dimension teleports so the client finishes dimension respawn first)
        if (crossDim) {
            DEFERRED_LANDINGS.add(new DeferredLanding(teleporter.getUUID(), dx, dy, dz, 2));
        } else {
            PacketDistributor.sendToPlayer(teleporter, landPayload);
        }

        if (!teleporter.getUUID().equals(destination.getUUID())) {
            teleporter.sendSystemMessage(Component.literal("[Party] Teleported to " + destination.getGameProfile().getName() + ".").withStyle(ChatFormatting.GREEN));
        }
        if (!free && xpPointsCost > 0) {
            payer.sendSystemMessage(Component.literal("[Party] Paid " + xpPointsCost + " XP for teleport.").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void playThrowAnimation(ServerPlayer teleporter) {
        teleporter.serverLevel().playSound(null, teleporter.blockPosition(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.85f, 0.95f);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(teleporter, new ModNetworking.TeleportAnimPayload(
                teleporter.getUUID(), (byte) 2, 10, teleporter.getX(), teleporter.getY(), teleporter.getZ()));
    }
}
