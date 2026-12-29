package redero.opacpartyextension.server;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.data.ModTags;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CombatTracker {
    private static final Map<UUID, Long> COMBAT_UNTIL_MS = new ConcurrentHashMap<>();

    private CombatTracker() {}

    /**
     * Strict combat check: passive animals do NOT trigger combat unless tagged.
     */
    public static boolean isValidCombatOpponent(Entity entity) {
        if (entity == null) return false;
        if (entity.getType().is(ModTags.COMBAT_IGNORE)) return false;
        if (entity.getType().is(ModTags.COMBAT_TRIGGERS)) return true;
        if (entity instanceof Player) return true;
        if (entity instanceof Enemy) return true;
        return entity instanceof LivingEntity && entity.getType().getCategory() == MobCategory.MONSTER;
    }

    public static void markInCombat(UUID playerId) {
        long lingerMs = ServerConfig.COMBAT_LINGER_SECONDS.get() * 1000L;
        COMBAT_UNTIL_MS.put(playerId, System.currentTimeMillis() + lingerMs);
    }

    public static boolean isInCombat(UUID playerId) {
        Long until = COMBAT_UNTIL_MS.get(playerId);
        if (until == null) return false;
        if (until <= System.currentTimeMillis()) {
            COMBAT_UNTIL_MS.remove(playerId);
            return false;
        }
        return true;
    }

    public static void clear(UUID playerId) {
        COMBAT_UNTIL_MS.remove(playerId);
    }

    public static void clearAll() {
        COMBAT_UNTIL_MS.clear();
    }
}
