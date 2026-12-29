package redero.opacpartyextension.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ServerConfig {
    public enum TeleportScope {
        PARTY_ONLY,
        PARTY_AND_ALLIES,
        EVERYONE
    }

    public static final ModConfigSpec SPEC;

    // Teleport (XP points — light, affordable cost; Creative mode is always free)
    public static final ModConfigSpec.EnumValue<TeleportScope> TP_TARGET_SCOPE;
    public static final ModConfigSpec.IntValue TP_BASE_XP_POINTS;
    public static final ModConfigSpec.DoubleValue TP_XP_POINTS_PER_LEVEL;
    public static final ModConfigSpec.IntValue TP_DISTANCE_PER_EXTRA_XP_POINT;
    public static final ModConfigSpec.IntValue TP_CROSS_DIMENSION_EXTRA_XP_POINTS;
    public static final ModConfigSpec.DoubleValue TP_INVITE_COST_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue TP_FREE_IN_CREATIVE;
    public static final ModConfigSpec.IntValue TP_CAST_SECONDS;
    public static final ModConfigSpec.BooleanValue TP_CANCEL_ON_MOVE;
    public static final ModConfigSpec.BooleanValue TP_BLOCK_IN_COMBAT;
    public static final ModConfigSpec.BooleanValue TP_BLOCK_UNVISITED_DIMENSIONS;
    public static final ModConfigSpec.IntValue TP_REQUEST_TIMEOUT_SECONDS;

    // Status & Combat
    public static final ModConfigSpec.IntValue COMBAT_LINGER_SECONDS;
    public static final ModConfigSpec.DoubleValue LOW_HP_THRESHOLD;
    public static final ModConfigSpec.IntValue STATUS_SYNC_INTERVAL_TICKS;
    public static final ModConfigSpec.BooleanValue SHARE_BIOME;
    public static final ModConfigSpec.BooleanValue SHARE_COMBAT;
    public static final ModConfigSpec.BooleanValue SHARE_LOW_HP;
    public static final ModConfigSpec.BooleanValue SHARE_ROLE;

    // Markers & Polls
    public static final ModConfigSpec.IntValue MARKER_DURATION_SECONDS;
    public static final ModConfigSpec.IntValue MAX_MARKERS_PER_PLAYER;
    public static final ModConfigSpec.IntValue POLL_DURATION_SECONDS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("teleport");
        TP_TARGET_SCOPE = b.comment("Who players are allowed to send teleport requests/invites to: PARTY_ONLY, PARTY_AND_ALLIES, or EVERYONE.")
                .defineEnum("targetScope", TeleportScope.PARTY_ONLY);
        TP_BASE_XP_POINTS = b.comment("Base XP POINTS cost for a teleport request (small: ~1 mob kill is 5 XP).")
                .defineInRange("baseXpPoints", 5, 0, 10000);
        TP_XP_POINTS_PER_LEVEL = b.comment("Additional XP points charged per current XP level of the payer (current_xp mode).")
                .defineInRange("xpPointsPerCurrentLevel", 1.0, 0.0, 500.0);
        TP_DISTANCE_PER_EXTRA_XP_POINT = b.comment("Extra XP point charged per N blocks of distance (0 disables distance scaling).")
                .defineInRange("distancePerExtraXpPoint", 250, 0, 100000);
        TP_CROSS_DIMENSION_EXTRA_XP_POINTS = b.comment("Additional XP points charged for cross-dimension teleports.")
                .defineInRange("crossDimensionExtraXpPoints", 20, 0, 10000);
        TP_INVITE_COST_MULTIPLIER = b.comment("Cost multiplier charged to the inviter when inviting someone to teleport to them.")
                .defineInRange("inviteCostMultiplier", 2.0, 0.0, 10.0);
        TP_FREE_IN_CREATIVE = b.comment("When true, Creative-mode players pay nothing and bypass combat/dimension restrictions.")
                .define("freeInCreative", true);
        TP_CAST_SECONDS = b.comment("Casting time in seconds before teleporting. Taking damage cancels the cast.")
                .defineInRange("castSeconds", 5, 0, 60);
        TP_CANCEL_ON_MOVE = b.comment("Whether moving significantly cancels an active teleport cast.")
                .define("cancelOnMove", false);
        TP_BLOCK_IN_COMBAT = b.comment("Whether players are blocked from starting a teleport while in combat.")
                .define("blockInCombat", false);
        TP_BLOCK_UNVISITED_DIMENSIONS = b.comment("Block teleporting to a dimension the teleporting player has not visited yet.")
                .define("blockUnvisitedDimensions", true);
        TP_REQUEST_TIMEOUT_SECONDS = b.comment("How long a pending teleport request/invite stays valid.")
                .defineInRange("requestTimeoutSeconds", 30, 5, 300);
        b.pop();

        b.push("status");
        COMBAT_LINGER_SECONDS = b.comment("Seconds a player remains marked as in-combat after hitting/being hit by a valid hostile entity.")
                .defineInRange("combatLingerSeconds", 10, 1, 120);
        LOW_HP_THRESHOLD = b.comment("Health fraction (0.0 - 1.0) at or below which a player is marked as Low HP.")
                .defineInRange("lowHpThreshold", 0.30, 0.05, 0.95);
        STATUS_SYNC_INTERVAL_TICKS = b.comment("How often party member status updates are synced (in ticks).")
                .defineInRange("syncIntervalTicks", 20, 5, 200);
        SHARE_BIOME = b.define("shareBiome", true);
        SHARE_COMBAT = b.define("shareCombat", true);
        SHARE_LOW_HP = b.define("shareLowHp", true);
        SHARE_ROLE = b.define("shareRole", true);
        b.pop();

        b.push("markers");
        MARKER_DURATION_SECONDS = b.comment("How long shared world-map party markers stay visible.")
                .defineInRange("durationSeconds", 60, 10, 600);
        MAX_MARKERS_PER_PLAYER = b.comment("Maximum active shared markers per player.")
                .defineInRange("maxPerPlayer", 3, 1, 10);
        b.pop();

        b.push("polls");
        POLL_DURATION_SECONDS = b.comment("How long a party poll stays open before auto-closing.")
                .defineInRange("durationSeconds", 60, 10, 600);
        b.pop();

        SPEC = b.build();
    }

    private ServerConfig() {}
}
