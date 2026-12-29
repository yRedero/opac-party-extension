package redero.opacpartyextension.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.network.ModNetworking;

public final class ServerEventHandlers {
    private static int syncTickCounter = 0;

    private ServerEventHandlers() {}

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0f) return;

        Entity victim = event.getEntity();
        Entity attacker = event.getSource().getEntity();

        // Victim is player
        if (victim instanceof ServerPlayer player) {
            TeleportManager.onPlayerDamaged(player);
            if (CombatTracker.isValidCombatOpponent(attacker)) {
                CombatTracker.markInCombat(player.getUUID());
            }
        }

        // Attacker is player
        if (attacker instanceof ServerPlayer player && CombatTracker.isValidCombatOpponent(victim)) {
            CombatTracker.markInCombat(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && TeleportManager.isCasting(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && TeleportManager.isCasting(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer p && TeleportManager.isCasting(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer p && TeleportManager.isCasting(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && TeleportManager.isCasting(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StatusManager.recordVisitedDimension(player, event.getTo());
        }
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        syncTickCounter = 0;
        RoleManager.load(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        syncTickCounter = 0;
        TeleportManager.clearAll();
        PollManager.clearAll();
        MarkerManager.clearAll();
        CombatTracker.clearAll();
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StatusManager.recordVisitedDimension(player, player.level().dimension());
            PacketDistributor.sendToPlayer(player,
                    new ModNetworking.SyncTpConfigPayload(TeleportManager.getCurrentPricingSnapshot()));
            RoleManager.syncToPlayer(player);
            StatusManager.syncPartyForPlayer(player);
            MarkerManager.syncToPlayer(player);
            PollManager.syncToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        var id = event.getEntity().getUUID();
        CombatTracker.clear(id);
        TeleportManager.onLogout(id);
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        var server = event.getServer();
        TeleportManager.tick(server);
        MarkerManager.tick(server);
        PollManager.tick(server);

        syncTickCounter++;
        if (syncTickCounter >= ServerConfig.STATUS_SYNC_INTERVAL_TICKS.get()) {
            syncTickCounter = 0;
            StatusManager.syncAllParties(server);
        }
    }
}
