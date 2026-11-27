package net.light.stalkermod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class GeigerSoundManager {
    private static int cooldown = 0;

    private static final SoundEvent[] CLICKS = {
            StalkerMod.GEIGER_1,
            StalkerMod.GEIGER_2,
            StalkerMod.GEIGER_3,
            StalkerMod.GEIGER_4
    };

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null || client.isPaused()) return;

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        float maxRadInfluence = 0.0f;
        Vec3d pos = client.player.getPos();
        Box searchBox = client.player.getBoundingBox().expand(15.0);

        for (Entity entity : client.world.getOtherEntities(client.player, searchBox, e ->
                (e instanceof EffectZoneEntity && ((EffectZoneEntity) e).type == 1))) {

            EffectZoneEntity zone = (EffectZoneEntity) entity;
            Box zoneBox = zone.getZoneBox();
            float strength = zone.strength;

            double dx = Math.max(0, Math.max(zoneBox.minX - pos.x, pos.x - zoneBox.maxX));
            double dy = Math.max(0, Math.max(zoneBox.minY - pos.y, pos.y - zoneBox.maxY));
            double dz = Math.max(0, Math.max(zoneBox.minZ - pos.z, pos.z - zoneBox.maxZ));
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (dist == 0) {
                if (strength > maxRadInfluence) maxRadInfluence = strength;
            } else if (dist < 15.0) {
                float influence = strength * (float) Math.pow(1.0 - (dist / 15.0), 2);
                if (influence > maxRadInfluence) maxRadInfluence = influence;
            }
        }

        float invRad = StalkerMod.getInventoryRadiation(client.player);
        float totalRad = maxRadInfluence + invRad;

        if (totalRad > 0.01f) {
            double clickProbability = Math.min(0.8, totalRad * 0.08);

            if (client.world.random.nextDouble() < clickProbability) {
                SoundEvent randomSound = CLICKS[client.world.random.nextInt(CLICKS.length)];

                float volume = 0.05f + Math.min(0.2f, totalRad * 0.02f);
                float pitch = 0.9f + client.world.random.nextFloat() * 0.2f;

                client.world.playSound(
                        client.player.getX(), client.player.getY(), client.player.getZ(),
                        randomSound,
                        net.minecraft.sound.SoundCategory.AMBIENT,
                        volume, pitch, false
                );

                cooldown = 6 + client.world.random.nextInt(4);
            }
        }
    }
}