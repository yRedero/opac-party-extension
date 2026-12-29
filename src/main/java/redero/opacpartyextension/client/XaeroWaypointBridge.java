package redero.opacpartyextension.client;

import net.neoforged.fml.loading.LoadingModList;
import redero.opacpartyextension.network.SharedMarkerData;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.*;

/**
 * Syncs party ping markers into Xaero's standard temporary waypoint system
 * so they render natively in-world, on the minimap, and on Xaero's World Map with zero wiggle.
 */
public final class XaeroWaypointBridge {
    private static final boolean HAS_MINIMAP = LoadingModList.get().getModFileById("xaerominimap") != null;
    private static final boolean HAS_WORLDMAP = LoadingModList.get().getModFileById("xaeroworldmap") != null;
    private static final Map<UUID, Waypoint> ACTIVE_WAYPOINTS = new HashMap<>();
    private static WaypointSet lastSet = null;
    private static java.lang.reflect.Field wmSupportField = null;
    private static java.lang.reflect.Method wmRefreshMethod = null;
    private static boolean wmLookupDone = false;

    private XaeroWaypointBridge() {}

    public static void syncMarkers(List<SharedMarkerData> markers) {
        if (!HAS_MINIMAP) return;
        try {
            Inner.sync(markers);
        } catch (Throwable ignored) {
            // Safe fallback if Xaero session isn't initialized yet (e.g. during world join/leave)
        }
    }

    public static void clearAll() {
        if (!HAS_MINIMAP) return;
        try {
            Inner.clear();
        } catch (Throwable ignored) {}
    }

    private static final class Inner {
        private static WaypointSet getCurrentSet() {
            MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
            if (session == null) return null;
            MinimapWorld world = session.getWorldManager().getCurrentWorld();
            if (world == null) return null;
            return world.getCurrentWaypointSet();
        }

        private static void sync(List<SharedMarkerData> markers) {
            WaypointSet set = getCurrentSet();
            if (set == null) return;

            if (lastSet != null && lastSet != set) {
                for (Waypoint wp : ACTIVE_WAYPOINTS.values()) {
                    lastSet.remove(wp);
                }
                ACTIVE_WAYPOINTS.clear();
            }
            lastSet = set;

            boolean changed = false;
            Set<UUID> keep = new HashSet<>();
            long now = System.currentTimeMillis();
            for (SharedMarkerData m : markers) {
                if (m.expiresAtEpochMs() <= now) continue;
                if (!ClientFormatUtil.isSameDimension(m.dimension())) continue;
                keep.add(m.markerId());
                if (!ACTIVE_WAYPOINTS.containsKey(m.markerId())) {
                    String name = m.label() + " (" + m.ownerName() + ")";
                    String lower = m.label().toLowerCase();
                    WaypointColor color;
                    String initials;
                    if (lower.startsWith("danger")) {
                        color = WaypointColor.RED;
                        initials = "!";
                    } else if (lower.startsWith("loot")) {
                        color = WaypointColor.GREEN;
                        initials = "$";
                    } else if (lower.startsWith("gather")) {
                        color = WaypointColor.AQUA;
                        initials = "G";
                    } else if (lower.startsWith("boss")) {
                        color = WaypointColor.PURPLE;
                        initials = "B";
                    } else if (lower.startsWith("base")) {
                        color = WaypointColor.WHITE;
                        initials = "H";
                    } else if (lower.startsWith("here")) {
                        color = WaypointColor.GOLD;
                        initials = "H";
                    } else {
                        color = WaypointColor.GOLD;
                        initials = m.label().isEmpty() ? "P" : m.label().substring(0, 1).toUpperCase();
                    }
                    Waypoint wp = new Waypoint(
                            m.x(), m.y(), m.z(),
                            name, initials,
                            color,
                            WaypointPurpose.NORMAL,
                            true, // temporary — never written to disk
                            true  // include Y
                    );
                    set.add(wp);
                    ACTIVE_WAYPOINTS.put(m.markerId(), wp);
                    changed = true;
                }
            }

            Iterator<Map.Entry<UUID, Waypoint>> it = ACTIVE_WAYPOINTS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Waypoint> e = it.next();
                if (!keep.contains(e.getKey())) {
                    set.remove(e.getValue());
                    it.remove();
                    changed = true;
                }
            }

            // Refresh Xaero's World Map waypoint cache quietly without triggering the "Default" set-change banner
            if (changed) {
                requestWorldMapRefresh();
            }
        }

        private static void requestWorldMapRefresh() {
            if (!HAS_WORLDMAP) return;
            try {
                if (!wmLookupDone) {
                    wmLookupDone = true;
                    Class<?> supportModsClass = Class.forName("xaero.map.mods.SupportMods");
                    wmSupportField = supportModsClass.getField("xaeroMinimap");
                    Class<?> supportMinimapClass = Class.forName("xaero.map.mods.SupportXaeroMinimap");
                    wmRefreshMethod = supportMinimapClass.getMethod("requestWaypointsRefresh");
                }
                if (wmSupportField != null && wmRefreshMethod != null) {
                    Object minimapSupport = wmSupportField.get(null);
                    if (minimapSupport != null) {
                        wmRefreshMethod.invoke(minimapSupport);
                    }
                }
            } catch (Throwable ignored) {}
        }

        private static void clear() {
            boolean hadAny = !ACTIVE_WAYPOINTS.isEmpty();
            if (lastSet != null) {
                for (Waypoint wp : ACTIVE_WAYPOINTS.values()) {
                    lastSet.remove(wp);
                }
            }
            WaypointSet current = getCurrentSet();
            if (current != null && current != lastSet) {
                for (Waypoint wp : ACTIVE_WAYPOINTS.values()) {
                    current.remove(wp);
                }
            }
            ACTIVE_WAYPOINTS.clear();
            lastSet = null;
            if (hadAny) {
                requestWorldMapRefresh();
            }
        }
    }
}
