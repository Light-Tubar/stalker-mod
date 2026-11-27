package net.light.stalkermod.client.gui;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.light.stalkermod.StalkerMod;
import net.light.stalkermod.StalkerModClient;
import net.light.stalkermod.network.SaveActionPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class StalkerSavesScreen extends Screen {
    private final Screen parent;
    private int selectedMode;
    private int initialMode;

    public StalkerSavesScreen(Screen parent) {
        super(Text.translatable("gui.stalkermod.saves.title"));
        this.parent = parent;

        MinecraftClient client = MinecraftClient.getInstance();
        int mode = 2;
        if (client.getServer() != null) {
            mode = client.getServer().getGameRules().getInt(StalkerMod.SAVE_MODE);
        } else if (client.world != null) {
            mode = client.world.getGameRules().getInt(StalkerMod.SAVE_MODE);
        }

        this.initialMode = mode;
        this.selectedMode = mode;
    }

    private void applyModeChangeIfNeeded() {
        if (this.selectedMode != this.initialMode && this.client != null && this.client.player != null) {
            if (this.client.player.hasPermissionLevel(2)) {
                this.client.player.networkHandler.sendCommand("stalkersave mode " + this.selectedMode);
            } else {
                this.client.player.sendMessage(Text.translatable("message.stalkermod.no_permission"), true);
            }
            this.initialMode = this.selectedMode;
        }
    }

    @Override
    protected void init() {
        int startY = this.height / 2 - 80;

        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.stalkermod.saves.mode_" + selectedMode), button -> {
            selectedMode++;
            if (selectedMode > 2) selectedMode = 0;
            this.clearAndInit();
        }).dimensions(this.width / 2 - 100, startY, 200, 20).build());

        if (selectedMode != 0) {
            String[] cache = selectedMode == 1 ? StalkerModClient.softSavesCache : StalkerModClient.hardSavesCache;

            for (int i = 1; i <= 5; i++) {
                int slot = i;
                int y = startY + 30 + (i - 1) * 24;

                String timeString = cache[slot - 1];
                boolean hasSave = !timeString.isEmpty();

                Text slotText;
                if (hasSave) {
                    slotText = Text.translatable("gui.stalkermod.saves.slot", slot)
                            .append(Text.literal(timeString))
                            .formatted(Formatting.GREEN);
                } else {
                    slotText = Text.translatable("gui.stalkermod.saves.slot", slot)
                            .append(" ")
                            .append(Text.translatable("gui.stalkermod.saves.empty"))
                            .formatted(Formatting.GRAY);
                }

                this.addDrawableChild(ButtonWidget.builder(slotText, b -> {}).dimensions(this.width / 2 - 150, y, 100, 20).build()).active = false;

                this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.stalkermod.saves.save"), button -> {
                    applyModeChangeIfNeeded();
                    ClientPlayNetworking.send(new SaveActionPayload(1, slot, selectedMode));
                    this.client.setScreen(null);
                }).dimensions(this.width / 2 - 40, y, 80, 20).build());

                ButtonWidget loadBtn = this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.stalkermod.saves.load"), button -> {
                    applyModeChangeIfNeeded();
                    ClientPlayNetworking.send(new SaveActionPayload(2, slot, selectedMode));
                    this.client.setScreen(null);
                }).dimensions(this.width / 2 + 50, y, 80, 20).build());

                loadBtn.active = hasSave;
            }
        }

        this.addDrawableChild(ButtonWidget.builder(ScreenTexts.BACK, button -> {
            this.client.setScreen(this.parent);
        }).dimensions(this.width / 2 - 100, this.height - 30, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 15, 0xFFFFFF);

        if (selectedMode == 0) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("command.stalkermod.save.mode_0"), this.width / 2, this.height / 2, 0xFFFFFF);
        }

        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void removed() {
        super.removed();
        applyModeChangeIfNeeded();
    }
}