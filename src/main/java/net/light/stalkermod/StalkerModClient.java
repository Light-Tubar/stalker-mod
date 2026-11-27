package net.light.stalkermod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.light.stalkermod.client.render.ShelfBlockEntityRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.light.stalkermod.network.EmissionPayload;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;

import java.nio.file.Files;
import java.nio.file.Path;

public class StalkerModClient implements ClientModInitializer {

    public static int localEmissionTick = -1;
    public static int postEffectTick = -1;
    public static net.minecraft.client.option.KeyBinding saveKey;
    public static net.minecraft.client.option.KeyBinding loadKey;

    private static Vec3d lerpColor(Vec3d v1, Vec3d v2, float t) {
        return new Vec3d(
                MathHelper.lerp(t, v1.x, v2.x),
                MathHelper.lerp(t, v1.y, v2.y),
                MathHelper.lerp(t, v1.z, v2.z)
        );
    }

    public static final String[] softSavesCache = new String[]{"", "", "", "", ""};
    public static final String[] hardSavesCache = new String[]{"", "", "", "", ""};

    public static float psiIntensity = 0.0f;
    private static boolean cachedShaderState = false;
    private static long lastCheckTime = 0;

    private static Class<?> irisApiClass = null;
    private static java.lang.reflect.Method getInstanceMethod = null;
    private static java.lang.reflect.Method isShaderPackInUseMethod = null;
    private static java.lang.reflect.Method getShaderPackNameMethod = null;
    private static boolean reflectionInitialized = false;
    public static boolean isHardLoading = false;
    private static final net.minecraft.util.Identifier BG_TEXTURE = net.minecraft.util.Identifier.of(StalkerMod.MOD_ID, "textures/gui/load_bg.png");
    private static final net.minecraft.util.Identifier SPINNER_TEXTURE = net.minecraft.util.Identifier.of(StalkerMod.MOD_ID, "textures/gui/rad_spinner.png");

    private static void initReflection() {
        if (reflectionInitialized) return;
        reflectionInitialized = true;
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris")) return;
        try {
            irisApiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            getInstanceMethod = irisApiClass.getMethod("getInstance");
            isShaderPackInUseMethod = irisApiClass.getMethod("isShaderPackInUse");
            getShaderPackNameMethod = irisApiClass.getMethod("getShaderPackName");
        } catch (Throwable ignored) {}
    }

    public static boolean isShaderActive() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastCheckTime < 1000) return cachedShaderState;
        lastCheckTime = currentTime;

        initReflection();
        if (irisApiClass == null) {
            cachedShaderState = false;
            return false;
        }

        try {
            Object api = getInstanceMethod.invoke(null);
            boolean isPackInUse = (boolean) isShaderPackInUseMethod.invoke(api);
            if (!isPackInUse) return false;
            String name = getShaderPackNameMethod.invoke(api).toString().toLowerCase();
            if (name.contains("internal") || name.contains("vanilla") || name.contains("empty")) return false;
            cachedShaderState = true;
            return true;
        } catch (Throwable t) {
            cachedShaderState = true;
            return true;
        }
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0f - 2.0f * t);
    }

    private static net.minecraft.util.math.Vec3d lerpVec(net.minecraft.util.math.Vec3d a, net.minecraft.util.math.Vec3d b, float t) {
        return new net.minecraft.util.math.Vec3d(
                a.x + (b.x - a.x) * t,
                a.y + (b.y - a.y) * t,
                a.z + (b.z - a.z) * t
        );
    }

    public static float getPreFlashIntensity(int tick) {
        if (tick <= 0 || tick > 240) return 0.0f;
        int[] flashTicks = {200, 120, 60, 20};
        for (int ft : flashTicks) {
            if (tick <= ft && tick > ft - 15) return (tick - (ft - 15)) / 15.0f;
        }
        return 0.0f;
    }

    public static net.minecraft.util.math.Vec3d getEmissionSkyColor(net.minecraft.util.math.Vec3d vanillaColor) {
        if (localEmissionTick > 0) {
            int s = 2400 - localEmissionTick;
            float progress = Math.min(1.0f, s / 2400.0f);

            if (isShaderActive()) return new net.minecraft.util.math.Vec3d(1.0, progress, 0.0);

            if (progress < 0.25f) {
                float t = smoothstep(0.0f, 0.25f, progress);
                return lerpVec(vanillaColor, new net.minecraft.util.math.Vec3d(0.15, 0.15, 0.15), t);
            } else if (progress < 0.90f) {
                float t = smoothstep(0.25f, 0.90f, progress);
                return lerpVec(new net.minecraft.util.math.Vec3d(0.15, 0.15, 0.15), new net.minecraft.util.math.Vec3d(0.6, 0.05, 0.0), t);
            } else {
                float flash = getPreFlashIntensity(localEmissionTick);
                return new net.minecraft.util.math.Vec3d(0.6 + flash * 0.4, 0.05 + flash * 0.95, flash * 1.0);
            }
        } else if (postEffectTick > 0) {
            float progress = Math.min(1.0f, postEffectTick / 1800.0f);
            if (isShaderActive()) return new net.minecraft.util.math.Vec3d(1.0, progress, 1.0);
            return lerpVec(vanillaColor, new net.minecraft.util.math.Vec3d(0.6, 0.05, 0.0), progress);
        }
        return vanillaColor;
    }

    @Override
    public void onInitializeClient() {
        StalkerModConfigClient.load();
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), ModBlocks.PALE_OAK_SAPLING, ModBlocks.PALE_OAK_LEAVES, ModBlocks.PALE_OAK_DOOR, ModBlocks.PALE_OAK_TRAPDOOR, ModBlocks.PALE_HANGING_MOSS, ModBlocks.PALE_HANGING_MOSS_TIP);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), ModBlocks.COPPER_BARS, ModBlocks.EXPOSED_COPPER_BARS, ModBlocks.WEATHERED_COPPER_BARS, ModBlocks.OXIDIZED_COPPER_BARS);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), ModBlocks.COPPER_CHAIN, ModBlocks.EXPOSED_COPPER_CHAIN, ModBlocks.WEATHERED_COPPER_CHAIN, ModBlocks.OXIDIZED_COPPER_CHAIN);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), ModBlocks.COPPER_LANTERN, ModBlocks.EXPOSED_COPPER_LANTERN, ModBlocks.WEATHERED_COPPER_LANTERN, ModBlocks.OXIDIZED_COPPER_LANTERN);
        ZoneOverlay.init();
        EntityRendererRegistry.register(StalkerMod.ANOMALY_ENTITY, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(StalkerMod.ELEMENTAL_ANOMALY, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(StalkerMod.EFFECT_ZONE_ENTITY, EffectZoneEntityRenderer::new);
        EntityRendererRegistry.register(net.light.stalkermod.StalkerMod.BOLT_ENTITY_TYPE, net.light.stalkermod.BoltEntityRenderer::new);
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), ModBlocks.PALE_MOSS_CARPET);
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(StalkerMod.SHELF_BLOCK_ENTITY, net.light.stalkermod.client.render.ShelfBlockEntityRenderer::new);
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(StalkerMod.COPPER_GOLEM_STATUE_ENTITY, net.light.stalkermod.client.render.CopperGolemStatueRenderer::new);

        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {

            if (screen instanceof net.minecraft.client.gui.screen.TitleScreen ||
                    screen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen ||
                    screen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen ||
                    screen instanceof net.minecraft.client.gui.screen.DisconnectedScreen) {
                isHardLoading = false;
            }

            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((screen1, context, mouseX, mouseY, tickDelta) -> {
                if (isHardLoading) {
                    context.getMatrices().push();
                    context.getMatrices().translate(0, 0, 400);

                    context.drawTexture(BG_TEXTURE, 0, 0, 0, 0f, 0f, screen1.width, screen1.height, screen1.width, screen1.height);

                    float time = (float) (System.currentTimeMillis() % 2000L) / 2000.0f;
                    float pulse = (float) (Math.sin(time * Math.PI * 2.0) * 0.3 + 0.7);
                    int alpha = (int) (pulse * 255) << 24;

                    if (client.textRenderer != null) {
                        net.minecraft.text.Text text = net.minecraft.text.Text.translatable("message.stalkermod.entering_world");
                        int textWidth = client.textRenderer.getWidth(text);
                        context.drawText(client.textRenderer, text, (screen1.width - textWidth) / 2, screen1.height / 2, alpha | 0x55FF55, true);
                    }

                    int spinnerSize = 48;
                    int spinnerX = screen1.width - spinnerSize - 20;
                    int spinnerY = screen1.height - spinnerSize - 20;
                    float angle = (System.currentTimeMillis() % 2000L) / 2000.0f * 360.0f;

                    context.getMatrices().translate(spinnerX + spinnerSize / 2.0f, spinnerY + spinnerSize / 2.0f, 0);
                    context.getMatrices().multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(angle));
                    context.drawTexture(SPINNER_TEXTURE, -spinnerSize / 2, -spinnerSize / 2, 0, 0f, 0f, spinnerSize, spinnerSize, spinnerSize, spinnerSize);

                    context.getMatrices().pop();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(net.light.stalkermod.network.SyncSavesPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                String[] cache = payload.mode() == 1 ? softSavesCache : hardSavesCache;
                cache[0] = payload.s1();
                cache[1] = payload.s2();
                cache[2] = payload.s3();
                cache[3] = payload.s4();
                cache[4] = payload.s5();
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(net.light.stalkermod.network.LoadingScreenPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (payload.mode() == 1) {
                    context.client().setScreen(new net.light.stalkermod.client.gui.StalkerLoadScreen(1, null));
                } else if (payload.mode() == 4) {
                    context.client().setScreen(new net.light.stalkermod.client.gui.StalkerLoadScreen(4, null));
                } else if (payload.mode() == 2) {
                    net.minecraft.client.network.ServerInfo info = context.client().getCurrentServerEntry();

                    if (context.client().world != null) {
                        context.client().world.disconnect();
                    }
                    context.client().disconnect(new net.light.stalkermod.client.gui.StalkerLoadScreen(2, info));
                } else if (payload.mode() == 3) {
                    net.minecraft.server.integrated.IntegratedServer is = null;
                    if (context.client().getServer() instanceof net.minecraft.server.integrated.IntegratedServer integrated) {
                        is = integrated;
                    }

                    if (context.client().world != null) {
                        context.client().world.disconnect();
                    }
                    context.client().disconnect(new net.light.stalkermod.client.gui.StalkerLoadScreen(3, payload.levelName(), is));
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(net.light.stalkermod.network.CloseScreenPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                net.light.stalkermod.ZoneOverlay.isSoftLoading = false;
                if (context.client().currentScreen instanceof net.light.stalkermod.client.gui.StalkerLoadScreen) {
                    context.client().setScreen(null);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(EmissionPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                int serverTick = payload.state();
                if (serverTick == 0) { localEmissionTick = -1; postEffectTick = 1800; }
                else if (serverTick < 0) { localEmissionTick = -1; postEffectTick = -serverTick; }
                else if (serverTick > 0 && serverTick <= 2600) {
                    postEffectTick = -1;
                    if (localEmissionTick <= 0) localEmissionTick = serverTick;
                    else if (Math.abs(localEmissionTick - serverTick) > 10) localEmissionTick = serverTick;
                }
            });
        });

        saveKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(new net.minecraft.client.option.KeyBinding("key.stalkermod.save", org.lwjgl.glfw.GLFW.GLFW_KEY_F6, "category.stalkermod.keys"));
        loadKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(new net.minecraft.client.option.KeyBinding("key.stalkermod.load", org.lwjgl.glfw.GLFW.GLFW_KEY_F7, "category.stalkermod.keys"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {

            if (isHardLoading && client.player != null && client.world != null && client.currentScreen == null) {
                isHardLoading = false;
            }

            if (SaveManager.wasLanOpened && client.player != null && client.getServer() instanceof net.minecraft.server.integrated.IntegratedServer is) {
                is.openToLan(is.getDefaultGameMode(), is.getSaveProperties().areCommandsAllowed(), SaveManager.lanPort);
                SaveManager.wasLanOpened = false;
                StalkerMod.LOGGER.info("Мир автоматически открыт для сети на порту: " + SaveManager.lanPort);
            }

            if (client.isPaused()) return;

            boolean hasAccess = client.player != null && (client.player.hasPermissionLevel(2) || client.getServer() != null);

            while (saveKey.wasPressed()) {
                if (hasAccess) {
                    ClientPlayNetworking.send(new net.light.stalkermod.network.SaveActionPayload(1, 0, 0));
                } else if (client.player != null) {
                    client.player.sendMessage(net.minecraft.text.Text.translatable("message.stalkermod.no_permission"), true);
                }
            }

            while (loadKey.wasPressed()) {
                if (hasAccess) {
                    ClientPlayNetworking.send(new net.light.stalkermod.network.SaveActionPayload(2, 0, 0));
                } else if (client.player != null) {
                    client.player.sendMessage(net.minecraft.text.Text.translatable("message.stalkermod.no_permission"), true);
                }
            }
            GeigerSoundManager.tick(client);
            if (localEmissionTick > 0) localEmissionTick--;
            if (postEffectTick > 0) postEffectTick--;

            boolean inPsi = false;
            if (client.player != null && client.world != null) {
                net.minecraft.util.math.Box playerBox = client.player.getBoundingBox();
                for (EffectZoneEntity zone : client.world.getEntitiesByClass(EffectZoneEntity.class, playerBox.expand(0.5), z -> z.type == 2)) {
                    if (zone.getZoneBox().intersects(playerBox)) { inPsi = true; break; }
                }
            }

            if (inPsi) { if (psiIntensity < 1.0f) psiIntensity += 0.05f; }
            else { if (psiIntensity > 0.0f) psiIntensity -= 0.05f; }
            psiIntensity = MathHelper.clamp(psiIntensity, 0.0f, 1.0f);
        });
    }
}