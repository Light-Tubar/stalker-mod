package net.light.stalkermod.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import net.light.stalkermod.FileUtil;
import net.light.stalkermod.StalkerMod;

import java.nio.file.Files;
import java.nio.file.Path;

public class StalkerLoadScreen extends Screen {
    private final int mode;
    private int ticksOpen = 0;
    private int waitTimer = 0;
    private long lastPingTime = 0;
    private ServerInfo lastServer;

    private String levelName = "";
    private net.minecraft.server.integrated.IntegratedServer oldServer = null;
    private boolean copyDone = false;

    private static final net.minecraft.util.Identifier BG_TEXTURE = net.minecraft.util.Identifier.of(StalkerMod.MOD_ID, "textures/gui/load_bg.png");
    private static final net.minecraft.util.Identifier SPINNER_TEXTURE = net.minecraft.util.Identifier.of(StalkerMod.MOD_ID, "textures/gui/rad_spinner.png");

    public StalkerLoadScreen(int mode, ServerInfo serverInfo) {
        super(Text.translatable("gui.stalkermod.loading"));
        this.mode = mode;
        this.lastServer = serverInfo;
    }

    public StalkerLoadScreen(int mode, String levelName, net.minecraft.server.integrated.IntegratedServer oldServer) {
        super(Text.translatable("gui.stalkermod.loading"));
        this.mode = mode;
        this.levelName = levelName;
        this.oldServer = oldServer;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return mode == 2;
    }

    @Override
    public void close() {
        if (this.client != null) {
            net.light.stalkermod.StalkerModClient.isHardLoading = false;
            this.client.setScreen(new MultiplayerScreen(new TitleScreen()));
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ticksOpen++;

        if (mode == 4) return;

        if (mode == 1) {
            if (ticksOpen >= 100 && this.client != null) {
                RenderSystem.recordRenderCall(() -> this.client.setScreen(null));
            }
            return;
        }

        if (mode == 2 && lastServer != null) {
            long currentTime = System.currentTimeMillis();
            if (ticksOpen > 100 && currentTime - lastPingTime > 2000) {
                lastPingTime = currentTime;
                reconnect();
            }
            return;
        }

        if (mode == 3) {
            if (oldServer != null && oldServer.getThread() != null && oldServer.getThread().isAlive()) {
                return;
            }

            waitTimer++;
            if (waitTimer > 10 && !copyDone) {
                copyDone = true;

                if (this.client != null && oldServer != null) {
                    String realLevelName = oldServer.getSavePath(net.minecraft.util.WorldSavePath.ROOT).normalize().getFileName().toString();

                    Path savesDir = this.client.getLevelStorage().getSavesDirectory();
                    Path worldDir = savesDir.resolve(realLevelName);

                    Path backupDir = this.client.runDirectory.toPath().resolve("stalker_quicksaves").resolve(this.levelName);

                    if (Files.exists(backupDir)) {
                        try {
                            Path trashDir = savesDir.resolve(realLevelName + "_trash_" + System.currentTimeMillis());
                            Files.move(worldDir, trashDir);

                            FileUtil.copyDirectory(backupDir, worldDir);
                            new Thread(() -> FileUtil.deleteDirectory(trashDir)).start();

                            StalkerMod.LOGGER.info("Мир успешно подменен из квиксейва!");
                        } catch (Exception e) {
                            StalkerMod.LOGGER.error("Ошибка при физической подмене мира", e);
                        }
                    } else {
                        StalkerMod.LOGGER.error("КРИТИЧЕСКАЯ ОШИБКА: Бэкап не найден по пути " + backupDir);
                    }

                    net.light.stalkermod.StalkerModClient.isHardLoading = true;
                    this.client.getToastManager().clear();

                    RenderSystem.recordRenderCall(() -> {
                        this.client.createIntegratedServerLoader().start(realLevelName, () -> this.client.setScreen(new TitleScreen()));
                    });
                }
            }
        }
    }

    private void reconnect() {
        if (this.client == null || lastServer == null) return;
        ServerAddress address = ServerAddress.parse(lastServer.address);

        new Thread(() -> {
            try {
                java.net.Socket socket = new java.net.Socket();
                socket.connect(new java.net.InetSocketAddress(address.getAddress(), address.getPort()), 1000);
                socket.close();

                this.client.execute(() -> {
                    net.light.stalkermod.StalkerModClient.isHardLoading = true;
                    ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), this.client, address, lastServer, false, null);
                });
            } catch (Exception e) {
            }
        }).start();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();

        context.drawTexture(BG_TEXTURE, 0, 0, 0, 0f, 0f, width, height, width, height);

        float time = (float) (System.currentTimeMillis() % 2000L) / 2000.0f;
        float pulse = (float) (Math.sin(time * Math.PI * 2.0) * 0.3 + 0.7);
        int alpha = (int) (pulse * 255) << 24;

        Text text;
        if (mode == 1) text = Text.translatable("message.stalkermod.loading_soft");
        else if (mode == 2) text = Text.translatable("message.stalkermod.loading_hard");
        else if (mode == 4) text = Text.translatable("message.stalkermod.saving_game");
        else text = Text.translatable("message.stalkermod.zone_reload");

        int textWidth = this.textRenderer.getWidth(text);
        context.drawText(this.textRenderer, text, (width - textWidth) / 2, height / 2, alpha | 0xAA0000, true);

        if (mode == 3 && copyDone) {
            Text enterText = Text.translatable("message.stalkermod.entering_world");
            context.drawText(this.textRenderer, enterText, (width - this.textRenderer.getWidth(enterText)) / 2, height / 2 + 20, 0x55FF55, true);
        }

        if (mode == 2) {
            Text escText = Text.translatable("message.stalkermod.press_esc_to_cancel");
            context.drawText(this.textRenderer, escText, (width - this.textRenderer.getWidth(escText)) / 2, height - 30, 0xAAAAAA, true);
        }

        int spinnerSize = 48;
        int spinnerX = width - spinnerSize - 20;
        int spinnerY = height - spinnerSize - 20;

        float angle = (System.currentTimeMillis() % 2000L) / 2000.0f * 360.0f;

        context.getMatrices().push();
        context.getMatrices().translate(spinnerX + spinnerSize / 2.0f, spinnerY + spinnerSize / 2.0f, 0);
        context.getMatrices().multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(angle));
        context.drawTexture(SPINNER_TEXTURE, -spinnerSize / 2, -spinnerSize / 2, 0, 0f, 0f, spinnerSize, spinnerSize, spinnerSize, spinnerSize);
        context.getMatrices().pop();
    }
}