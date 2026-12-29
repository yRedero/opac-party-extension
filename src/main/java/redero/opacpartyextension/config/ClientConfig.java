package redero.opacpartyextension.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue SHOW_OTHER_DIMENSIONS;
    public static final ModConfigSpec.BooleanValue USE_3D_DISTANCE;
    public static final ModConfigSpec.BooleanValue SHOW_SHARED_MARKERS_IN_WORLD;

    public static final ModConfigSpec.DoubleValue IN_WORLD_MARKER_SCALE;
    public static final ModConfigSpec.DoubleValue MAP_MARKER_SCALE;

    public static final ModConfigSpec.BooleanValue SHOW_MAP_DISTANCE_LABELS;
    public static final ModConfigSpec.BooleanValue SHOW_MAP_STATUS_LABELS;
    public static final ModConfigSpec.BooleanValue SHOW_IN_WORLD_DISTANCE_LABELS;
    public static final ModConfigSpec.BooleanValue SHOW_IN_WORLD_STATUS_LABELS;

    public static final ModConfigSpec.BooleanValue SHOW_BIOME_LABEL;
    public static final ModConfigSpec.BooleanValue SHOW_BIOME_IN_WORLD;
    public static final ModConfigSpec.BooleanValue SHOW_BIOME_ON_MAP;
    public static final ModConfigSpec.BooleanValue SHOW_COMBAT_LABEL;
    public static final ModConfigSpec.BooleanValue SHOW_LOW_HP_LABEL;
    public static final ModConfigSpec.BooleanValue SHOW_ROLE_TAG;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("visibility");
        SHOW_OTHER_DIMENSIONS = b.comment("Whether party members in other dimensions are shown on the map and in-world tracker.")
                .define("showOtherDimensions", false);
        USE_3D_DISTANCE = b.comment("Use true 3D distance instead of horizontal XZ distance.")
                .define("use3dDistance", false);
        SHOW_SHARED_MARKERS_IN_WORLD = b.comment("Render small on-screen diamonds for shared party map markers.")
                .define("showSharedMarkersInWorld", true);
        b.pop();

        b.push("markers");
        IN_WORLD_MARKER_SCALE = b.comment("Scale multiplier applied to Xaero/OPaC's existing in-world party member marker.")
                .defineInRange("inWorldMarkerScale", 1.25, 0.5, 3.0);
        MAP_MARKER_SCALE = b.comment("Scale multiplier applied to Xaero's World Map party member marker.")
                .defineInRange("mapMarkerScale", 1.05, 0.5, 3.0);
        b.pop();

        b.push("labels");
        SHOW_MAP_DISTANCE_LABELS = b.define("showMapDistanceLabels", true);
        SHOW_MAP_STATUS_LABELS = b.define("showMapStatusLabels", true);
        SHOW_IN_WORLD_DISTANCE_LABELS = b.define("showInWorldDistanceLabels", true);
        SHOW_IN_WORLD_STATUS_LABELS = b.define("showInWorldStatusLabels", true);
        SHOW_BIOME_LABEL = b.define("showBiomeLabel", true);
        SHOW_BIOME_IN_WORLD = b.comment("Show biome name below party member name on the in-world HUD.")
                .define("showBiomeInWorld", true);
        SHOW_BIOME_ON_MAP = b.comment("Show biome name on Xaero's World Map under player names (default false since biomes are already visible on the map).")
                .define("showBiomeOnMap", false);
        SHOW_COMBAT_LABEL = b.define("showCombatLabel", true);
        SHOW_LOW_HP_LABEL = b.define("showLowHpLabel", true);
        SHOW_ROLE_TAG = b.define("showRoleTag", true);
        b.pop();

        SPEC = b.build();
    }

    private ClientConfig() {}
}
