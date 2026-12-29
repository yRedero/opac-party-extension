package redero.opacpartyextension.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.PartyMemberStatusData;

public final class ClientFormatUtil {
    private ClientFormatUtil() {}

    public static double distanceTo(LocalPlayer self, double x, double y, double z) {
        double dx = x - self.getX();
        double dz = z - self.getZ();
        if (ClientConfig.USE_3D_DISTANCE.get()) {
            double dy = y - self.getY();
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return Math.sqrt(dx * dx + dz * dz);
    }

    public static String formatDistance(double blocks) {
        if (blocks >= 1000.0) {
            return String.format("%.1fkm", blocks / 1000.0);
        }
        return String.format("%dm", (int) Math.round(blocks));
    }

    public static String shortDimension(ResourceLocation dim) {
        if (dim == null) return "";
        String path = dim.getPath();
        return switch (path) {
            case "overworld" -> "Overworld";
            case "the_nether" -> "Nether";
            case "the_end" -> "End";
            default -> {
                String[] parts = path.split("[_/]");
                StringBuilder sb = new StringBuilder();
                for (String p : parts) {
                    if (p.isEmpty()) continue;
                    if (!sb.isEmpty()) sb.append(' ');
                    sb.append(Character.toUpperCase(p.charAt(0)));
                    if (p.length() > 1) sb.append(p.substring(1));
                }
                yield sb.toString();
            }
        };
    }

    public static boolean isSameDimension(ResourceLocation dim) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || dim == null) return false;
        return mc.level.dimension().location().equals(dim);
    }

    public static String buildCompactStatusLine(PartyMemberStatusData status, boolean includeBiome) {
        StringBuilder sb = new StringBuilder();
        CustomRoleData role = ClientPartyCache.resolveRole(status.roleId());
        if (ClientConfig.SHOW_ROLE_TAG.get() && role != null && !"none".equalsIgnoreCase(role.id())) {
            String abbr = role.abbreviation().isEmpty() ? role.name() : role.abbreviation();
            sb.append('[').append(abbr).append(']');
        }
        if (ClientConfig.SHOW_COMBAT_LABEL.get() && status.inCombat()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append("⚔");
        }
        if (ClientConfig.SHOW_LOW_HP_LABEL.get() && status.lowHp()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append("♥");
        }
        if (includeBiome && ClientConfig.SHOW_BIOME_LABEL.get()) {
            String biome = status.prettyBiome();
            if (!biome.isEmpty()) {
                if (!sb.isEmpty()) sb.append(" · ");
                sb.append(biome);
            }
        }
        return sb.toString();
    }

    public static int estimateXpPointCost(LocalPlayer self, double x, double y, double z, boolean sameDim, boolean isInvite) {
        double dist = sameDim ? distanceTo(self, x, y, z) : 0.0;
        return ClientPartyCache.getTpPricing().calculateCost(
                self.experienceLevel, self.isCreative(), dist, !sameDim, isInvite);
    }

    public static String formatCostLabel(LocalPlayer self, double x, double y, double z, boolean sameDim, boolean isInvite) {
        int cost = estimateXpPointCost(self, x, y, z, sameDim, isInvite);
        return cost <= 0 ? "Free" : cost + " XP";
    }
}
