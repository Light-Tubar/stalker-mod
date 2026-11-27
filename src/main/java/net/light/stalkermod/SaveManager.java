package net.light.stalkermod;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.light.stalkermod.network.EmissionPayload;
import net.light.stalkermod.network.LoadingScreenPayload;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.packet.s2c.play.ExperienceBarUpdateS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.WorldSavePath;

import java.nio.file.Files;
import java.nio.file.Path;

public class SaveManager {
    public static int loadTimer = -1;
    public static int saveTimer = -1;
    private static int currentLoadMode = 0;
    private static int currentSaveMode = 0;

    public static boolean isSaving = false;

    public static boolean wasLanOpened = false;
    public static int lanPort = 25565;
    private static long lastSoftSaveTick = 0;

    private static int lastUsedSlot = 1;
    private static int pendingSaveSlot = 1;
    private static int pendingLoadSlot = 1;

    private static Path getHardSaveDir(MinecraftServer server, int slot) {
        Path quicksaves = server.getRunDirectory().resolve("stalker_quicksaves");
        if (server.isDedicated()) {
            return quicksaves.resolve("slot_" + slot);
        }
        String levelName = server.getSavePath(WorldSavePath.ROOT).normalize().getFileName().toString();
        return quicksaves.resolve(levelName + "_slot_" + slot);
    }

    private static Path getMetaFile(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("meta.dat");
    }

    private static void saveMeta(MinecraftServer server) {
        try {
            Path metaFile = getMetaFile(server);
            Files.createDirectories(metaFile.getParent());
            NbtCompound nbt = new NbtCompound();
            nbt.putLong("LastSoftSaveTick", lastSoftSaveTick);
            NbtIo.writeCompressed(nbt, metaFile);
        } catch (Exception e) {
            StalkerMod.LOGGER.error("Не удалось записать meta.dat мягких сохранений!", e);
        }
    }

    public static void loadMeta(MinecraftServer server) {
        lastSoftSaveTick = 0;
        try {
            Path metaFile = getMetaFile(server);
            if (!Files.exists(metaFile)) return;
            NbtCompound nbt = NbtIo.readCompressed(metaFile, NbtSizeTracker.ofUnlimitedBytes());
            lastSoftSaveTick = nbt.getLong("LastSoftSaveTick");
        } catch (Exception e) {
            StalkerMod.LOGGER.error("Не удалось прочитать meta.dat мягких сохранений!", e);
        }
    }

    private static void sendActionBar(MinecraftServer server, String key, int slot) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.sendMessage(Text.translatable(key, slot), true);
        }
    }

    private static int getLatestSaveSlot(MinecraftServer server, int mode) {
        int latestSlot = 1;
        long latestTime = 0;

        for (int i = 1; i <= 5; i++) {
            Path savePath = null;
            if (mode == 1) {
                savePath = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("slot_" + i);
            } else {
                savePath = getHardSaveDir(server, i);
            }

            if (Files.exists(savePath)) {
                try {
                    long time = Files.getLastModifiedTime(savePath).toMillis();
                    if (time > latestTime) {
                        latestTime = time;
                        latestSlot = i;
                    }
                } catch (Exception ignored) {}
            }
        }
        return latestSlot;
    }

    public static void saveGame(MinecraftServer server, int mode, int slot) {
        if (slot == 0) {
            int newest = getLatestSaveSlot(server, mode);
            lastUsedSlot = newest + 1;
            if (lastUsedSlot > 5) lastUsedSlot = 1;
            pendingSaveSlot = lastUsedSlot;
        } else {
            pendingSaveSlot = slot;
            lastUsedSlot = slot;
        }

        currentSaveMode = mode;
        isSaving = true;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerPlayNetworking.send(p, new LoadingScreenPayload(4, ""));
        }
        saveTimer = 5;
    }

    private static void performHardSave(MinecraftServer server) {
        server.saveAll(true, true, true);

        Path worldDir = server.getSavePath(WorldSavePath.ROOT).normalize();
        Path backupDir = getHardSaveDir(server, pendingSaveSlot);

        for (ServerWorld w : server.getWorlds()) {
            w.savingDisabled = true;
        }

        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                FileUtil.deleteDirectory(backupDir);
                FileUtil.copyDirectory(worldDir, backupDir);
                Files.setLastModifiedTime(backupDir, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            } catch (Exception e) {
                StalkerMod.LOGGER.error("Не удалось скопировать мир!", e);
            }
        }).thenRun(() -> {
            server.execute(() -> {
                for (ServerWorld w : server.getWorlds()) {
                    w.savingDisabled = false;
                }
                finishHardSave(server);
            });
        });
    }

    private static void finishHardSave(MinecraftServer server) {
        isSaving = false;
        sendActionBar(server, "message.stalkermod.save_hard", pendingSaveSlot);
        syncSaves(server, null);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerPlayNetworking.send(p, new net.light.stalkermod.network.CloseScreenPayload(0));
        }
    }

    private static void saveSoft(MinecraftServer server, int slot) {
        lastSoftSaveTick = server.getOverworld().getTime();
        saveMeta(server);

        try {
            Path softDir = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("slot_" + slot);
            if (!Files.exists(softDir)) Files.createDirectories(softDir);

            NbtCompound worldNbt = new NbtCompound();
            worldNbt.putLong("SavedTimeOfDay", server.getOverworld().getTimeOfDay());
            worldNbt.putInt("EmissionTimer", EmissionManager.emissionTimer);
            worldNbt.putBoolean("IsEmissionDamage", EmissionManager.isEmissionDamage);
            worldNbt.putInt("PostEffectTimer", EmissionManager.postEffectTimer);
            NbtIo.writeCompressed(worldNbt, softDir.resolve("world.nbt"));

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                NbtCompound nbt = new NbtCompound();
                player.writeCustomDataToNbt(nbt);

                nbt.putDouble("SavedX", player.getX());
                nbt.putDouble("SavedY", player.getY());
                nbt.putDouble("SavedZ", player.getZ());
                nbt.putFloat("SavedYaw", player.getYaw());
                nbt.putFloat("SavedPitch", player.getPitch());
                nbt.putString("SavedDimension", player.getServerWorld().getRegistryKey().getValue().toString());

                nbt.putInt("XpLevel", player.experienceLevel);
                nbt.putFloat("XpP", player.experienceProgress);
                nbt.putInt("XpTotal", player.totalExperience);

                NbtList effects = new NbtList();
                for (StatusEffectInstance effect : player.getStatusEffects()) {
                    effects.add(effect.writeNbt());
                }
                nbt.put("SavedEffects", effects);

                Path playerFile = softDir.resolve(player.getUuidAsString() + ".nbt");
                NbtIo.writeCompressed(nbt, playerFile);

                player.sendMessage(Text.translatable("message.stalkermod.save_soft", slot), true);
            }

            Files.setLastModifiedTime(softDir, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            syncSaves(server, null);

        } catch (Exception e) {
            StalkerMod.LOGGER.error("Ошибка при записи мягкого сохранения на диск!", e);
        }
    }

    public static void syncSaves(MinecraftServer server, ServerPlayerEntity targetPlayer) {
        for (int mode = 1; mode <= 2; mode++) {
            String[] times = new String[]{"", "", "", "", ""};

            for (int i = 1; i <= 5; i++) {
                Path saveDir = null;
                if (mode == 1) {
                    saveDir = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("slot_" + i);
                } else {
                    saveDir = getHardSaveDir(server, i);
                }

                if (Files.exists(saveDir)) {
                    try {
                        java.nio.file.attribute.BasicFileAttributes attr = Files.readAttributes(saveDir, java.nio.file.attribute.BasicFileAttributes.class);
                        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("HH:mm");
                        times[i - 1] = " (" + df.format(new java.util.Date(attr.lastModifiedTime().toMillis())) + ")";
                    } catch (Exception e) {
                        times[i - 1] = " (Error)";
                    }
                }
            }

            net.light.stalkermod.network.SyncSavesPayload payload = new net.light.stalkermod.network.SyncSavesPayload(mode, times[0], times[1], times[2], times[3], times[4]);
            if (targetPlayer != null) {
                ServerPlayNetworking.send(targetPlayer, payload);
            } else {
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                    ServerPlayNetworking.send(p, payload);
                }
            }
        }
    }

    public static void triggerLoad(MinecraftServer server, int mode, int slot) {
        if (loadTimer > 0) return;

        if (slot == 0) {
            pendingLoadSlot = getLatestSaveSlot(server, mode);
            lastUsedSlot = pendingLoadSlot;
        } else {
            pendingLoadSlot = slot;
            lastUsedSlot = slot;
        }

        String levelName = "world";
        if (server instanceof IntegratedServer) {
            levelName = server.getSavePath(WorldSavePath.ROOT).normalize().getFileName().toString();
        }

        boolean saveExists = false;
        if (mode == 1) {
            Path softDir = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("slot_" + pendingLoadSlot);
            saveExists = Files.exists(softDir);
        } else if (mode == 2) {
            saveExists = Files.exists(getHardSaveDir(server, pendingLoadSlot));
        }

        if (!saveExists) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                player.sendMessage(Text.translatable("message.stalkermod.no_saves"), true);
            }
            return;
        }

        currentLoadMode = mode;

        if (server instanceof net.minecraft.server.integrated.IntegratedServer integrated) {
            if (integrated.isRemote()) {
                wasLanOpened = true;
                lanPort = integrated.getServerPort();
                StalkerMod.LOGGER.info("Запомнили LAN порт перед откатом: " + lanPort);
            } else {
                wasLanOpened = false;
            }
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            int sendMode = mode;

            if (mode == 2 && !server.isDedicated()) {
                boolean isHost = server.isHost(player.getGameProfile());
                sendMode = isHost ? 3 : 2;
            }

            String payloadLevelName = (sendMode == 3) ? levelName + "_slot_" + pendingLoadSlot : levelName;
            ServerPlayNetworking.send(player, new LoadingScreenPayload(sendMode, payloadLevelName));

            if (sendMode != 3) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100, 0, false, false));
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 255, false, false));
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 255, false, false));
                player.playSound(StalkerMod.HEARTBEAT, 1.0f, 1.0f);
            }
        }

        if (mode == 1) {
            loadTimer = 60;
        } else if (mode == 2 && server.isDedicated()) {
            sendActionBar(server, "message.stalkermod.load_hard", pendingLoadSlot);
            loadTimer = 200;
        }
    }

    public static void tick(MinecraftServer server) {
        if (saveTimer > 0) {
            saveTimer--;
            if (saveTimer == 0) {
                if (currentSaveMode == 1) {
                    saveSoft(server, pendingSaveSlot);
                    isSaving = false;
                    for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                        ServerPlayNetworking.send(p, new net.light.stalkermod.network.CloseScreenPayload(0));
                    }
                } else if (currentSaveMode == 2) {
                    performHardSave(server);
                }
                saveTimer = -1;
            }
        }

        if (loadTimer > 0) {
            loadTimer--;

            if (currentLoadMode == 1) {
                if (loadTimer == 30) performSoftLoad(server, pendingLoadSlot);
                if (loadTimer == 0) {
                    for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                        ServerPlayNetworking.send(player, new net.light.stalkermod.network.CloseScreenPayload(0));
                    }
                    currentLoadMode = 0;
                }
            }
            else if (currentLoadMode == 2) {
                if (loadTimer == 0 && server.isDedicated()) {
                    try {
                        Path flagPath = server.getRunDirectory().resolve("restore_backup.txt");
                        Files.writeString(flagPath, "slot_" + pendingLoadSlot);
                    } catch (Exception e) {
                        StalkerMod.LOGGER.error("Не удалось записать restore_backup.txt!", e);
                    }
                    server.stop(false);
                    currentLoadMode = 0;
                }
            }
        }
    }

    private static void performSoftLoad(MinecraftServer server, int slot) {
        long currentTick = server.getOverworld().getTime();
        Path softDir = server.getSavePath(WorldSavePath.ROOT).normalize().resolve("stalker_soft_saves").resolve("slot_" + slot);

        try {
            Path worldFile = softDir.resolve("world.nbt");
            if (Files.exists(worldFile)) {
                NbtCompound worldNbt = NbtIo.readCompressed(worldFile, NbtSizeTracker.ofUnlimitedBytes());

                long timeOfDay = worldNbt.getLong("SavedTimeOfDay");
                for (ServerWorld w : server.getWorlds()) {
                    w.setTimeOfDay(timeOfDay);
                }

                EmissionManager.emissionTimer = worldNbt.getInt("EmissionTimer");
                EmissionManager.isEmissionDamage = worldNbt.getBoolean("IsEmissionDamage");
                EmissionManager.postEffectTimer = worldNbt.getInt("PostEffectTimer");

                EmissionSaveData saveData = EmissionSaveData.get(server.getOverworld());
                saveData.savedTimer = EmissionManager.emissionTimer;
                saveData.savedIsEmissionDamage = EmissionManager.isEmissionDamage;
                saveData.savedPostEffectTimer = EmissionManager.postEffectTimer;
                saveData.markDirty();

                int emissionState;
                if (EmissionManager.emissionTimer > 0 && EmissionManager.emissionTimer <= 2600) {
                    emissionState = EmissionManager.emissionTimer;
                } else if (EmissionManager.postEffectTimer > 0) {
                    emissionState = -EmissionManager.postEffectTimer;
                } else {
                    emissionState = -1;
                }
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                    ServerPlayNetworking.send(p, new EmissionPayload(emissionState));
                }
            }
        } catch (Exception e) {
            StalkerMod.LOGGER.error("Ошибка при чтении состояния мира из мягкого сохранения!", e);
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            try {
                Path playerFile = softDir.resolve(player.getUuidAsString() + ".nbt");
                if (!Files.exists(playerFile)) continue;

                NbtCompound nbt = NbtIo.readCompressed(playerFile, NbtSizeTracker.ofUnlimitedBytes());

                ServerWorld currentWorld = player.getServerWorld();
                net.minecraft.util.math.Box wipeBox = player.getBoundingBox().expand(64.0);

                for (net.minecraft.entity.ItemEntity item : currentWorld.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, wipeBox, i -> true)) {
                    long creationTick = currentTick - item.getItemAge();
                    if (creationTick >= lastSoftSaveTick) {
                        item.discard();
                    }
                }

                Identifier dimId = Identifier.of(nbt.getString("SavedDimension"));
                ServerWorld world = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dimId));

                if (world != null) {
                    double x = nbt.getDouble("SavedX");
                    double y = nbt.getDouble("SavedY");
                    double z = nbt.getDouble("SavedZ");
                    float yaw = nbt.getFloat("SavedYaw");
                    float pitch = nbt.getFloat("SavedPitch");

                    player.teleport(world, x, y, z, yaw, pitch);
                }

                player.clearStatusEffects();
                player.getInventory().clear();
                if (nbt.contains("Inventory", 9)) {
                    player.getInventory().readNbt(nbt.getList("Inventory", 10));
                }
                player.setHealth(nbt.getFloat("Health"));
                player.getHungerManager().readNbt(nbt);

                player.experienceLevel = nbt.getInt("XpLevel");
                player.experienceProgress = nbt.getFloat("XpP");
                player.totalExperience = nbt.getInt("XpTotal");
                player.networkHandler.sendPacket(new ExperienceBarUpdateS2CPacket(player.experienceProgress, player.totalExperience, player.experienceLevel));

                NbtList effects = nbt.getList("SavedEffects", NbtElement.COMPOUND_TYPE);
                for (int i = 0; i < effects.size(); i++) {
                    StatusEffectInstance effect = StatusEffectInstance.fromNbt(effects.getCompound(i));
                    if (effect != null) {
                        player.addStatusEffect(effect);
                    }
                }

                player.markHealthDirty();
                player.currentScreenHandler.sendContentUpdates();
                player.currentScreenHandler.updateToClient();

                player.sendMessage(Text.translatable("message.stalkermod.load_soft", slot), true);

            } catch (Exception e) {
                StalkerMod.LOGGER.error("Ошибка при чтении мягкого сохранения с диска!", e);
            }
        }
    }

    public static void resetState() {
        lastUsedSlot = 1;
        pendingSaveSlot = 1;
        pendingLoadSlot = 1;
        lastSoftSaveTick = 0;
        loadTimer = -1;
        saveTimer = -1;
        currentLoadMode = 0;
        currentSaveMode = 0;
        isSaving = false;
    }
}