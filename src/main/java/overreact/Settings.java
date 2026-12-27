package overreact;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;

public final class Settings {
    public enum Reaction {
        ANGER(2, 0xff3839), AWKWARDNESS(4, 0x37baff), SURPRISE(1.5, 0xffcc21),
        GLOOM(4, 0x47459a), CONFUSION(3, 0x43dfbd), BAKA(2, 0xff605b),
        AFFECTION(2.7, 0xff5389), JOY(2.4, 0xffdb44), PANIC(1.9, 0x72daff);

        boolean gesture() {
            return switch (this) {
                case ANGER, AWKWARDNESS, SURPRISE, CONFUSION, BAKA -> true;
                default -> false;
            };
        }

        public final double seconds;
        public final int color;
        Reaction(double seconds, int color) {
            this.seconds = seconds;
            this.color = color;
        }
    }

    enum Voice { TSUNDERE, SHY, GENKI, COOL }
    Voice voice() { return Voice.values()[(int)get(Option.VOICE)]; }

    public enum Option {
        ENABLED, MODE, OWN, OTHERS, FIRST, SCALE(.5, 2, 1, .05), DISTANCE(8, 128, 48, 4),
        FREQUENCY(0, 100, 100, 5), GESTURES, SOUNDS, VOICES, VOICE(0, Voice.values().length-1, 0, 1), VOLUME(0, 100, 55, 5),
        OPACITY(.1, 1, 1, .05), OUTLINE, BORDER(.5, 2, 1, .1), THICKNESS(.5, 2, 1, .1),
        GLOSS, LIGHT, HEAD, SHADOW(0, 1, 1, .05), SATURATION(0, 1.5, 1, .05),
        SPEED(.5, 2, 1, .05), SPRING(0, 2, 1, .05), INERTIA(0, 2, 1, .05),
        SQUASH, SECONDARY, GRAVITY(.5, 2, 1, .05), BOUNCE(0, 1, .35, .05), COLLISION, REDUCED(0),
        MAXIMUM(1, 64, 16, 1), DETAIL, PHYSICS, SHADING, CULL;

        final double min, max, initial, step;
        Option() { this(1); }
        Option(int initial) { this(0, 1, initial, 1); }
        Option(double min, double max, double initial, double step) {
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.step = step;
        }
        double clamp(double value) {
            if (!Double.isFinite(value)) return initial;
            return Math.clamp(Math.round(value / step) * step, min, max);
        }
    }

    public static final class Profile {
        public boolean enabled = true;
        public double duration = 1, scale = 1, sensitivity = 1, cooldown = 2;
        public int intensity = 1, color;
        Profile(Reaction reaction) { color = reaction.color; cooldown=Reactions.cooldown(reaction)/1000.; }
        void validate(Reaction reaction) {
            duration = Double.isFinite(duration)?Math.clamp(duration,.5,2):1;
            scale = Double.isFinite(scale)?Math.clamp(scale,.5,2):1;
            sensitivity = Double.isFinite(sensitivity)?Math.clamp(sensitivity,0,2):1;
            cooldown = Double.isFinite(cooldown)?Math.clamp(cooldown,0,10):Reactions.cooldown(reaction)/1000.;
            intensity = Math.clamp(intensity, 0, 2);
            color &= 0xffffff;
        }
    }

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private final EnumMap<Option, Double> options = new EnumMap<>(Option.class);
    final EnumMap<Reaction, Profile> profiles = new EnumMap<>(Reaction.class);
    static Settings current = new Settings();

    public Settings() {
        for (Option key : Option.values()) options.put(key, key.initial);
        for (Reaction key : Reaction.values()) profiles.put(key, new Profile(key));
    }

    public double get(Option key) { return options.get(key); }
    public boolean on(Option key) { return get(key) != 0; }
    public void set(Option key, double value) { options.put(key, key.clamp(value)); }
    public Profile profile(Reaction reaction) { return profiles.get(reaction); }
    String json() { return JSON.toJson(this); }
    Settings copy() { return JSON.fromJson(json(), Settings.class); }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("overreact.json"); }

    static void load() {
        if (!Files.isRegularFile(file())) return;
        try {
            current=parse(Files.readString(file()));
        } catch (IOException | JsonParseException | IllegalStateException | NullPointerException ex) {
            LoggerFactory.getLogger("Overreact").warn("Invalid settings", ex);
        }
    }

    static Settings parse(String input) {
        var saved=com.google.gson.JsonParser.parseString(input).getAsJsonObject();
        // Ignore retired options before Gson tries to insert null enum keys.
        if (saved.has("options") && saved.get("options").isJsonObject()) {
            var known=java.util.Arrays.stream(Option.values()).map(Enum::name).toList();
            saved.getAsJsonObject("options").keySet().retainAll(known);
        }
        Settings loaded = JSON.fromJson(saved, Settings.class);
        Settings valid = new Settings();
        for (Option key : Option.values()) {
            Double value = loaded.options.get(key);
            if (value != null) valid.set(key, value);
        }
        for (Reaction key : Reaction.values()) {
            Profile profile = loaded.profiles.get(key);
            if (profile != null) {
                profile.validate(key);
                valid.profiles.put(key, profile);
            }
        }
        return valid;
    }

    void save() throws IOException {
        Path path = file();
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "overreact-", ".tmp");
        try {
            Files.writeString(temporary, json());
            try {
                Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);
            }
            current = copy();
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
