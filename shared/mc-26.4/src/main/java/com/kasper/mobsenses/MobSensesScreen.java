package com.kasper.mobsenses;

import com.kasper.mobsenses.client.SettingsScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Concrete settings screen for Minecraft 26.4+ (single-arg {@link GuiGraphicsExtractor} rendering, 4-arg scroll).
 */
public final class MobSensesScreen extends SettingsScreen {

    public MobSensesScreen(Screen parent) {
        super(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        ExtractorCanvas canvas = new ExtractorCanvas(graphics, this.font);
        paintBackdrop(canvas);
        super.extractRenderState(graphics);
        paint(canvas, graphics.mouseX(), graphics.mouseY());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return onScroll(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
