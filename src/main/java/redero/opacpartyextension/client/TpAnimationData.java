package redero.opacpartyextension.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import redero.opacpartyextension.OPaCPartyExtension;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads Blockbench-exported teleport animation clips from
 * assets/opac_party_extension/animations/tp_animations.json
 * and evaluates bone rotation/position channels at any timestamp in seconds.
 */
public final class TpAnimationData {
    private static final String RESOURCE_PATH = "/assets/opac_party_extension/animations/tp_animations.json";
    private static Map<String, Clip> clips = null;

    public record Keyframe(float time, float x, float y, float z) {}

    public record BoneTrack(List<Keyframe> rotation, List<Keyframe> position) {
        public Vector3f sampleRotation(float timeSec) {
            return sample(this.rotation, timeSec);
        }

        public Vector3f samplePosition(float timeSec) {
            return sample(this.position, timeSec);
        }

        public boolean hasRotation() {
            return this.rotation != null && !this.rotation.isEmpty();
        }

        public boolean hasPosition() {
            return this.position != null && !this.position.isEmpty();
        }
    }

    public record Clip(String name, float length, boolean loop, Map<String, BoneTrack> bones) {
        public float wrapTime(float timeSec) {
            if (this.length <= 0.0f) return 0.0f;
            if (this.loop) {
                float m = timeSec % this.length;
                return m < 0.0f ? m + this.length : m;
            }
            return Mth.clamp(timeSec, 0.0f, this.length);
        }

        public BoneTrack bone(String boneName) {
            return this.bones.get(boneName);
        }
    }

    private TpAnimationData() {}

    public static Clip getClip(String name) {
        ensureLoaded();
        return clips.get(name);
    }

    private static void ensureLoaded() {
        if (clips != null) return;
        clips = new HashMap<>();
        try (InputStream in = TpAnimationData.class.getResourceAsStream(RESOURCE_PATH)) {
            if (in == null) {
                OPaCPartyExtension.LOGGER.warn("Missing animation resource: {}", RESOURCE_PATH);
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject anims = root.getAsJsonObject("animations");
            if (anims == null) return;

            for (Map.Entry<String, JsonElement> entry : anims.entrySet()) {
                String animName = entry.getKey();
                JsonObject obj = entry.getValue().getAsJsonObject();
                float length = obj.has("length") ? obj.get("length").getAsFloat() : 0.5f;
                boolean loop = obj.has("loop") && obj.get("loop").getAsBoolean();
                Map<String, BoneTrack> boneMap = new HashMap<>();

                JsonObject bonesObj = obj.getAsJsonObject("bones");
                if (bonesObj != null) {
                    for (Map.Entry<String, JsonElement> bEntry : bonesObj.entrySet()) {
                        JsonObject bObj = bEntry.getValue().getAsJsonObject();
                        List<Keyframe> rots = parseChannel(bObj.getAsJsonArray("rotation"));
                        List<Keyframe> poss = parseChannel(bObj.getAsJsonArray("position"));
                        boneMap.put(bEntry.getKey(), new BoneTrack(rots, poss));
                    }
                }
                clips.put(animName, new Clip(animName, length, loop, boneMap));
            }
        } catch (Exception e) {
            OPaCPartyExtension.LOGGER.error("Failed to load {}", RESOURCE_PATH, e);
        }
    }

    private static List<Keyframe> parseChannel(JsonArray arr) {
        if (arr == null || arr.isEmpty()) return List.of();
        List<Keyframe> list = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            JsonObject o = el.getAsJsonObject();
            list.add(new Keyframe(
                    o.get("t").getAsFloat(),
                    o.get("x").getAsFloat(),
                    o.get("y").getAsFloat(),
                    o.get("z").getAsFloat()
            ));
        }
        return list;
    }

    private static Vector3f sample(List<Keyframe> kfs, float timeSec) {
        if (kfs == null || kfs.isEmpty()) return new Vector3f(0, 0, 0);
        if (kfs.size() == 1 || timeSec <= kfs.get(0).time()) {
            Keyframe k = kfs.get(0);
            return new Vector3f(k.x(), k.y(), k.z());
        }
        Keyframe last = kfs.get(kfs.size() - 1);
        if (timeSec >= last.time()) {
            return new Vector3f(last.x(), last.y(), last.z());
        }
        for (int i = 0; i < kfs.size() - 1; i++) {
            Keyframe a = kfs.get(i);
            Keyframe b = kfs.get(i + 1);
            if (timeSec >= a.time() && timeSec <= b.time()) {
                float span = Math.max(1.0e-5f, b.time() - a.time());
                float f = (timeSec - a.time()) / span;
                return new Vector3f(
                        Mth.lerp(f, a.x(), b.x()),
                        Mth.lerp(f, a.y(), b.y()),
                        Mth.lerp(f, a.z(), b.z())
                );
            }
        }
        return new Vector3f(last.x(), last.y(), last.z());
    }
}
