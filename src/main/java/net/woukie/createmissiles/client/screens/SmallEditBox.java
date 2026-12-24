package net.woukie.createmissiles.client.screens;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.jetbrains.annotations.NotNull;

public class SmallEditBox extends EditBox {
    private static final float SCALE = 0.5f;
    private static final WidgetSprites SPRITES = new WidgetSprites(ResourceLocation.withDefaultNamespace("widget/text_field"), ResourceLocation.withDefaultNamespace("widget/text_field_highlighted"));

    private int borderColour = 0xFFFFFFFF;

    public SmallEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        setBordered(false);
    }

    @Override
    public int getInnerWidth() {
        return (int) ((width - 4) / SCALE);
    }

    @Override
    public void renderWidget(@NotNull GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) return;
        gui.setColor(FastColor.ARGB32.red(borderColour) / 255f, FastColor.ARGB32.green(borderColour) / 255f, FastColor.ARGB32.blue(borderColour) / 255f, 1);
        gui.blitSprite(SPRITES.get(isActive(), isFocused()), getX(), getY(), width, height);
        gui.setColor(1, 1, 1, 1);

        gui.pose().pushPose();
        gui.pose().translate(getX() + 2, getY() + 1, 0);
        gui.pose().scale(SCALE, SCALE, 1);
        gui.pose().translate(-getX(), -getY(), 0);
        super.renderWidget(gui, mouseX, mouseY, partialTick);
        gui.pose().popPose();
    }

    public void setBorderColour(int borderColour) {
        this.borderColour = borderColour;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        super.onClick(getX() + (mouseX - getX() - 2) / SCALE, mouseY);
    }
}