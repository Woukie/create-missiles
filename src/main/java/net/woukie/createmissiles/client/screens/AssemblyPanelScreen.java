package net.woukie.createmissiles.client.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.inventory.AssemblyPanelMenu;
import net.woukie.createmissiles.missiles.MissileStats;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.MissilePartType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import net.woukie.createmissiles.registry.PartTypes;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;

public class AssemblyPanelScreen extends AbstractContainerScreen<AssemblyPanelMenu>  {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/container/assembly_panel.png");
    private static final ResourceLocation CHALK_UNDERLAY = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/chalk_underlay.png");
    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.##");

    private static final int underlayLeft = 77;
    private static final int underlayTop = 24;
    private static final int underlayWidth = 79;
    private static final int underlayHeight = 38;

    private static final int missileMidlineLeft = 0;
    private static final int missileMidlineTop = 11;
    private static final int missileMidlineWidth = 47;

    private static final int mainTextLeft = 48;
    private static final int mainTextTop = 1;

    private static final int lengthTextLeft = 23;
    private static final int lengthTextTop = 27;

    private static final int burnTextLeft = 59;
    private static final int burnTextTop = 19;

    public AssemblyPanelScreen(AssemblyPanelMenu abstractContainerMenu, Inventory inventory, Component component) {
        super(abstractContainerMenu, inventory, component);
    }

    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int i, int j, float f) {
        super.render(guiGraphics, i, j, f);
        this.renderTooltip(guiGraphics, i, j);
        this.renderStats(guiGraphics);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float f, int i, int j) {
        guiGraphics.blit(BACKGROUND, leftPos, topPos, 0, 0, this.imageWidth, this.imageHeight);
    }

    private void renderStats(GuiGraphics gui) {
        MissilePartType warhead = PartTypes.get(getMenu().getSlot(0).getItem());
        MissilePartType chassis = PartTypes.get(getMenu().getSlot(1).getItem());
        MissilePartType thruster = PartTypes.get(getMenu().getSlot(2).getItem());
        if (!(warhead instanceof WarheadType warheadType && chassis instanceof ChassisType chassisType && thruster instanceof ThrusterType thrusterType)) return;

        MissileStats stats = new MissileStats(warheadType, chassisType, thrusterType);
        var lengthText = Component.translatable("gui.createmissiles.assembly_panel.length", FORMAT.format(stats.getLength()));
        var massRatioText = Component.translatable("gui.createmissiles.assembly_panel.mass_ratio", FORMAT.format(stats.getWetMass()), FORMAT.format(stats.getDryMass()));
        var twrText = Component.translatable("gui.createmissiles.assembly_panel.twr", FORMAT.format(stats.getThrustToWeight()));
        var deltaVText = Component.translatable("gui.createmissiles.assembly_panel.delta_v", FORMAT.format(stats.getDeltaV()));
        var burnTimeText = Component.translatable("gui.createmissiles.assembly_panel.burn_time", FORMAT.format(stats.getBurnTime()));

        // Centering. mass ratio is always the rightmost one. probably
        var rightOverflow = Math.max(0, this.font.width(massRatioText) / 2 + mainTextLeft - underlayWidth);

        var adjustedLeft = leftPos + underlayLeft - rightOverflow / 2;
        var adjustedTop = topPos + underlayTop;

        gui.blit(CHALK_UNDERLAY, adjustedLeft, adjustedTop, 0, 0, underlayWidth, underlayHeight, underlayWidth, underlayHeight);

        gui.pose().pushPose();
        gui.pose().translate(adjustedLeft, adjustedTop, 0);
        renderMarker(gui, stats.getCentreOfPressure() / stats.getLength(), 0xFF5C5CFF);
        renderMarker(gui, stats.getCentreOfMass(stats.getPropellantMass()) / stats.getLength(), 0xFFFF5C5C);
        gui.pose().scale(0.5f, 0.5f, 1);
        gui.drawString(this.font, lengthText, lengthTextLeft*2 - this.font.width(lengthText) / 2, lengthTextTop*2, 0xFFFFFF, false);
        gui.drawString(this.font, massRatioText, mainTextLeft*2, mainTextTop*2, 0xFFFFFF, false);
        gui.drawString(this.font, twrText, mainTextLeft*2, mainTextTop*2 + this.font.lineHeight, 0xFFFFFF, false);
        gui.drawString(this.font, deltaVText, mainTextLeft*2, mainTextTop*2 + this.font.lineHeight * 2, 0xFFFFFF, false);
        gui.drawString(this.font, burnTimeText, burnTextLeft*2 - this.font.width(burnTimeText) / 2, burnTextTop*2 - font.lineHeight, 0xFFFFFF, false);
        gui.pose().popPose();
    }

    private void renderMarker(GuiGraphics gui, double proportionFromNose, int colour) {
        int x = missileMidlineLeft + (int) Math.round((1 - proportionFromNose) * missileMidlineWidth - 2 / 2d);
        gui.fill(x, missileMidlineTop, x + 2, missileMidlineTop + 2, colour);
    }
}
