package overreact;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class VoiceChecks {
    @SuppressWarnings("unchecked")
    public static void run() throws Exception {
        var type=Class.forName("net.minecraft.client.sounds.SoundManager$Preparations");
        var constructor=type.getDeclaredConstructor();
        constructor.setAccessible(true);
        var list=type.getDeclaredMethod("listResources",ResourceManager.class);
        list.setAccessible(true);
        var cache=type.getDeclaredField("soundCache");
        cache.setAccessible(true);
        var manifest=new Resource(null,()->VoiceChecks.class.getResourceAsStream("/assets/overreact/sounds.json"));
        var definitions=com.google.gson.JsonParser.parseString(manifest.readAllAsString()).getAsJsonObject();
        var provider=(ResourceManager)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{ResourceManager.class},
                (self,method,args)->switch (method.getName()) {
                    case "getResource" -> Optional.of(manifest);
                    case "listResources" -> Map.of();
                    default -> throw new AssertionError(method.getName());
                });
        for (int pass=0;pass<2;pass++) {
            var preparation=constructor.newInstance();
            list.invoke(preparation,provider);
            var sounds=(Map<Identifier,Resource>)cache.get(preparation);
            if (!VoiceBank.ready() || sounds.size()!=64) throw new AssertionError("Voice cache "+sounds.size());
            var used=new java.util.HashSet<String>();
            for (var voice:Settings.Voice.values()) for (var reaction:Settings.Reaction.values()) {
                for (int i=-3;i<=3;i++) {
                    String key=VoiceBank.cue(voice,reaction,i);
                    used.add(key);
                    var name=definitions.getAsJsonObject(key).getAsJsonArray("sounds").get(0)
                            .getAsJsonObject().get("name").getAsString();
                    if (!name.equals("overreact:"+key)) throw new AssertionError(name);
                    var resource=sounds.get(Client.id("sounds/"+key+".ogg"));
                    try (var stream=resource.open()) {
                        if (!new String(stream.readNBytes(4)).equals("OggS")) throw new AssertionError(key);
                    }
                }
            }
            if (used.size()!=sounds.size()) throw new AssertionError("Orphaned cue");
        }
        System.out.println("64 voice cues across four presets, two Minecraft sound cache preparations passed");
    }
}
