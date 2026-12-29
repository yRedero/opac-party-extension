package redero.opacpartyextension.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Shared teleport pricing parameters and pure XP math used by both server and client
 * so button cost previews always match the server's active ServerConfig.
 */
public record TpPricingSnapshot(
        int baseXpPoints,
        double xpPointsPerLevel,
        int distancePerExtraXpPoint,
        int crossDimensionExtraXpPoints,
        double inviteCostMultiplier,
        boolean freeInCreative
) {
    public static final TpPricingSnapshot DEFAULT = new TpPricingSnapshot(5, 1.0, 250, 20, 2.0, true);

    public static final StreamCodec<FriendlyByteBuf, TpPricingSnapshot> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public TpPricingSnapshot decode(FriendlyByteBuf buf) {
            return new TpPricingSnapshot(
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readBoolean()
            );
        }

        @Override
        public void encode(FriendlyByteBuf buf, TpPricingSnapshot s) {
            buf.writeVarInt(s.baseXpPoints());
            buf.writeDouble(s.xpPointsPerLevel());
            buf.writeVarInt(s.distancePerExtraXpPoint());
            buf.writeVarInt(s.crossDimensionExtraXpPoints());
            buf.writeDouble(s.inviteCostMultiplier());
            buf.writeBoolean(s.freeInCreative());
        }
    };

    public int calculateCost(int payerLevel, boolean payerCreative, double distanceBlocks, boolean crossDim, boolean isInvite) {
        if (freeInCreative && payerCreative) return 0;
        double cost = baseXpPoints + (Math.max(0, payerLevel) * xpPointsPerLevel);
        if (crossDim) {
            cost += crossDimensionExtraXpPoints;
        } else if (distancePerExtraXpPoint > 0 && distanceBlocks > 0.0) {
            cost += Math.floor(distanceBlocks / distancePerExtraXpPoint);
        }
        if (isInvite) {
            cost *= inviteCostMultiplier;
        }
        return Math.max(0, (int) Math.round(cost));
    }

    /**
     * Exact total XP points for a vanilla Minecraft level + bar progress (0.0..1.0).
     */
    public static int computeTotalXpPoints(int level, float progress) {
        int lvl = Math.max(0, level);
        int base;
        if (lvl <= 16) {
            base = lvl * lvl + 6 * lvl;
        } else if (lvl <= 31) {
            base = (int) (2.5 * lvl * lvl - 40.5 * lvl + 360);
        } else {
            base = (int) (4.5 * lvl * lvl - 162.5 * lvl + 2220);
        }
        int needed = lvl >= 30 ? 112 + (lvl - 30) * 9 : (lvl >= 15 ? 37 + (lvl - 15) * 5 : 7 + lvl * 2);
        float clamped = Math.max(0.0f, Math.min(1.0f, progress));
        return base + Math.round(clamped * needed);
    }
}
