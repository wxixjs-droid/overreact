package overreact;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.Locale;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import overreact.Settings.Reaction;
import overreact.Settings.Voice;
import java.util.Map;
import java.util.zip.InflaterInputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

/** The game reads voice cues directly from the mod, without exporting sample files. */
public final class VoiceBank {
    private static volatile Map<Voice,Map<Reaction,String[]>> presets=Map.of();
    static boolean ready() { return !presets.isEmpty(); }
    static String cue(Voice voice,Reaction reaction,long choice) {
        var takes=presets.get(voice).get(reaction);
        return takes[Math.floorMod(choice,takes.length)];
    }
    private static Map<Voice,Map<Reaction,String[]>> readPresets(Map<Identifier,Resource> sounds) throws IOException {
        var result=new EnumMap<Voice,Map<Reaction,String[]>>(Voice.class);
        try (var raw=VoiceBank.class.getResourceAsStream("/overreact-voices.json")) {
            if (raw==null) throw new IOException("Missing voice presets");
            var manifest=JsonParser.parseString(new String(raw.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var gson=new Gson();
            for (Voice voice:Voice.values()) {
                var set=manifest.getAsJsonObject(voice.name().toLowerCase(Locale.ROOT));
                if (set==null) throw new IOException("Missing preset "+voice);
                var lines=new EnumMap<Reaction,String[]>(Reaction.class);
                for (Reaction reaction:Reaction.values()) {
                    String[] takes=gson.fromJson(set.get(reaction.name().toLowerCase(Locale.ROOT)),String[].class);
                    if (takes==null || takes.length==0 || (reaction==Reaction.GLOOM && takes.length!=3))
                        throw new IOException("Missing lines for "+voice+" / "+reaction);
                    for (String cue:takes) if (!sounds.containsKey(Client.id("sounds/"+cue+".ogg")))
                        throw new IOException("Missing voice cue "+cue);
                    lines.put(reaction,takes);
                }
                result.put(voice,lines);
            }
        }
        return result;
    }

    public static Map<Identifier,Resource> mount(ResourceManager manager,Map<Identifier,Resource> existing) {
        var source=manager.getResource(Client.id("sounds.json"));
        if (source.isEmpty()) {
            presets=Map.of();
            return existing;
        }
        var cache=new HashMap<>(existing);
        try (var raw=VoiceBank.class.getResourceAsStream("/overreact.vbank")) {
            if (raw==null) throw new IOException("Missing bank");
            try (var data=new DataInputStream(new InflaterInputStream(raw))) {
                if (data.readInt()!=0x4f525631) throw new IOException("Invalid bank header");
                int count=data.readUnsignedShort();
                if (count==0 || count>128) throw new IOException("Invalid voice count");
                for (int i=0;i<count;i++) {
                    String name=data.readUTF();
                    int size=data.readInt();
                    if (!name.startsWith("voice/") || size<4 || size>524288)
                        throw new IOException("Invalid voice cue");
                    byte[] audio=data.readNBytes(size);
                    if (audio.length!=size || audio[0]!='O' || audio[1]!='g' || audio[2]!='g' || audio[3]!='S')
                        throw new IOException("Invalid voice data");
                    cache.putIfAbsent(Client.id("sounds/"+name+".ogg"),
                            new Resource(source.get().source(),()->new ByteArrayInputStream(audio)));
                }
                if (data.read()!=-1) throw new IOException("Unexpected bank data");
            }
            presets=readPresets(cache);
            return cache;
        } catch (IOException | RuntimeException ex) {
            presets=Map.of();
            LoggerFactory.getLogger("Overreact").warn("Voice load failed, using sound effects",ex);
            return existing;
        }
    }
}
