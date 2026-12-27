package overreact;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

public final class Client implements ClientModInitializer {
    static Identifier id(String path) { return Identifier.fromNamespaceAndPath("overreact",path); }
    static String version() {
        return FabricLoader.getInstance().getModContainer("overreact").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
    }

    @Override public void onInitializeClient() {
        Settings.load();
        Art.load();
        ClientEvents.init();
        net.fabricmc.fabric.api.resource.v1.ResourceLoader.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)
                .registerReloadListener(id("skins"),new net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener<java.util.Map<Identifier,Art.Image>>() {
                    protected java.util.Map<Identifier,Art.Image> prepare(SharedState state) {
                        return Skins.loadDefaults(state.resourceManager());
                    }
                    protected void apply(java.util.Map<Identifier,Art.Image> skins,SharedState state) {
                        Skins.defaults(skins);
                        WorldEffects.releaseMaterials();
                    }
                });
        var category=KeyMapping.Category.register(id("controls"));
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.overreact.open",InputConstants.KEY_LBRACKET,category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientEvents.tick(client);
            while (key.consumeClick()) {
                if (client.gui.screen()==null) client.gui.setScreen(new OverreactScreen(null));
            }
        });
        LevelExtractionEvents.END_EXTRACTION.register(WorldEffects::extract);
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldEffects::render);
    }
}
