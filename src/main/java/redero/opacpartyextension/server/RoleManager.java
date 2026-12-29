package redero.opacpartyextension.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.OPaCPartyExtension;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.data.ModAttachments;
import redero.opacpartyextension.network.ModNetworking;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Manages built-in and player-created custom party roles (persisted per world as JSON).
 */
public final class RoleManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<CustomRoleData>>() {}.getType();
    private static final List<CustomRoleData> CUSTOM_ROLES = new ArrayList<>();
    private static final Set<String> DELETED_BUILTIN_IDS = new HashSet<>();

    private record RoleSaveData(List<CustomRoleData> customRoles, List<String> deletedBuiltIns) {}

    private RoleManager() {}

    private static Path getSavePath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("opac_party_roles.json");
    }

    public static synchronized void load(MinecraftServer server) {
        CUSTOM_ROLES.clear();
        DELETED_BUILTIN_IDS.clear();
        Path path = getSavePath(server);
        if (!Files.exists(path)) return;
        try {
            String json = Files.readString(path);
            JsonElement parsed = JsonParser.parseString(json);
            List<CustomRoleData> loaded = null;
            if (parsed.isJsonArray()) {
                // Backward-compatible with legacy array format
                loaded = GSON.fromJson(parsed, LIST_TYPE);
            } else if (parsed.isJsonObject()) {
                RoleSaveData data = GSON.fromJson(parsed, RoleSaveData.class);
                if (data != null) {
                    loaded = data.customRoles();
                    if (data.deletedBuiltIns() != null) {
                        for (String id : data.deletedBuiltIns()) {
                            if (id != null && !id.isBlank() && !"none".equalsIgnoreCase(id)) {
                                DELETED_BUILTIN_IDS.add(id.toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
            if (loaded != null) {
                for (CustomRoleData r : loaded) {
                    if (r != null && r.id() != null && !r.id().isBlank() && !r.builtIn()) {
                        CUSTOM_ROLES.add(new CustomRoleData(
                                r.id(), r.name(), CustomRoleData.truncateAbbr(r.abbreviation()),
                                r.color() | 0xFF000000, false));
                    }
                }
            }
        } catch (Exception e) {
            OPaCPartyExtension.LOGGER.warn("Failed to load custom party roles", e);
        }
    }

    private static synchronized void save(MinecraftServer server) {
        Path path = getSavePath(server);
        try {
            Files.createDirectories(path.getParent());
            RoleSaveData data = new RoleSaveData(new ArrayList<>(CUSTOM_ROLES), new ArrayList<>(DELETED_BUILTIN_IDS));
            Files.writeString(path, GSON.toJson(data));
        } catch (Exception e) {
            OPaCPartyExtension.LOGGER.warn("Failed to save custom party roles", e);
        }
    }

    public static synchronized List<CustomRoleData> getAllRoles() {
        List<CustomRoleData> all = new ArrayList<>();
        for (CustomRoleData r : CustomRoleData.builtInRoles()) {
            if (!DELETED_BUILTIN_IDS.contains(r.id())) {
                all.add(r);
            }
        }
        all.addAll(CUSTOM_ROLES);
        return all;
    }

    public static synchronized boolean createCustomRole(MinecraftServer server, String name, String abbr, int color) {
        if (name == null || name.isBlank()) return false;
        String cleanName = name.trim();
        if (cleanName.length() > 24) cleanName = cleanName.substring(0, 24);
        String cleanAbbr = CustomRoleData.truncateAbbr(abbr.isBlank() ? cleanName : abbr);
        String baseId = "custom_" + cleanName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        if (baseId.length() > 28) baseId = baseId.substring(0, 28);

        String finalId = baseId;
        int suffix = 1;
        while (existsId(finalId)) {
            finalId = baseId + "_" + suffix++;
        }

        CUSTOM_ROLES.add(new CustomRoleData(finalId, cleanName, cleanAbbr, (color & 0x00FFFFFF) | 0xFF000000, false));
        save(server);
        broadcastAll(server);
        return true;
    }

    public static synchronized boolean deleteCustomRole(MinecraftServer server, String roleId) {
        if (roleId == null || roleId.isBlank() || "none".equalsIgnoreCase(roleId)) return false;
        boolean removed = CUSTOM_ROLES.removeIf(r -> r.id().equals(roleId));
        if (!removed) {
            for (CustomRoleData b : CustomRoleData.builtInRoles()) {
                if (b.id().equalsIgnoreCase(roleId) && !"none".equalsIgnoreCase(b.id())) {
                    removed = DELETED_BUILTIN_IDS.add(b.id());
                    break;
                }
            }
        }
        if (removed) {
            save(server);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (roleId.equals(p.getData(ModAttachments.PLAYER_ROLE))) {
                    p.setData(ModAttachments.PLAYER_ROLE, "none");
                }
            }
            broadcastAll(server);
            StatusManager.syncAllParties(server);
        }
        return removed;
    }

    private static boolean existsId(String id) {
        for (CustomRoleData r : getAllRoles()) {
            if (r.id().equalsIgnoreCase(id)) return true;
        }
        return false;
    }

    public static void syncToPlayer(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ModNetworking.SyncRolesPayload(getAllRoles()));
    }

    public static void broadcastAll(MinecraftServer server) {
        ModNetworking.SyncRolesPayload payload = new ModNetworking.SyncRolesPayload(getAllRoles());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(p, payload);
        }
    }
}
