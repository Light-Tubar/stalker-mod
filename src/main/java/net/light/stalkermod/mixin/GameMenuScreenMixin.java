package net.light.stalkermod.mixin;

import net.light.stalkermod.client.gui.StalkerSavesScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    protected GameMenuScreenMixin(Text title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void addStalkerSavesButton(CallbackInfo ci) {
        if (this.client == null || this.client.player == null) return;
        boolean hasAccess = this.client.player.hasPermissionLevel(2) || this.client.getServer() != null;
        if (!hasAccess) return;

        int maxY = 0;

        for (net.minecraft.client.gui.Element element : this.children()) {
            if (element instanceof ClickableWidget widget) {
                int bottom = widget.getY() + widget.getHeight();
                if (bottom > maxY) {
                    maxY = bottom;
                }
            }
        }

        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.stalkermod.saves.button"), button -> {
            if (this.client != null) {
                this.client.setScreen(new StalkerSavesScreen(this));
            }
        }).dimensions(this.width / 2 - 102, maxY + 4, 204, 20).build());
    }
}