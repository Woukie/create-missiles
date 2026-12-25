package net.woukie.createmissiles.client.screens;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.MultiblockHelper;
import net.woukie.createmissiles.inventory.NavigationPanelMenu;
import net.woukie.createmissiles.missiles.MissileStats;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import net.woukie.createmissiles.missiles.trajectories.AimableTrajectorySolver;
import net.woukie.createmissiles.missiles.trajectories.BallisticTrajectory;
import net.woukie.createmissiles.registry.PartTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2d;
import org.joml.Vector3d;

import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public class NavigationPanelScreen extends AbstractContainerScreen<NavigationPanelMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/container/navigation_panel.png");
    private static final ResourceLocation MAP_ERROR = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/map_error.png");
    private static final ResourceLocation NO_MAP = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/no_map.png");
    private static final ResourceLocation MAP_TARGET_HORIZONTAL = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/target_horizontal.png");
    private static final ResourceLocation MAP_TARGET_VERTICAL = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/target_vertical.png");
    private static final ResourceLocation MAP_TARGET = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/target_marker.png");
    private static final ResourceLocation TRAJECTORY_NO_MAP = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/trajectory_no_map.png");
    private static final ResourceLocation TRAJECTORY_TARGET_LOADING = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/trajectory_target_loading.png");
    private static final ResourceLocation INVALID_SETUP = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/invalid_setup.png");
    private static final ResourceLocation FUEL = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/fuel.png");
    private static final ResourceLocation ROCKET_ARROW = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/rocket_arrow.png");
    private static final ResourceLocation MIN_THRUST_DURATION = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/min_thrust_duration.png");

    private static final ResourceLocation SOLUTION_BUTTON = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/solution_button.png");
    private static final ResourceLocation SOLUTION_BUTTON_HOVER = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/solution_button_hover.png");
    private static final ResourceLocation TRAJECTORY_SETTINGS_BUTTON = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/trajectory_settings_button.png");
    private static final ResourceLocation TRAJECTORY_SETTINGS_BUTTON_HOVER = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/trajectory_settings_button_hover.png");
    private static final ResourceLocation LAUNCH_SETTINGS_BUTTON = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/launch_settings_button.png");
    private static final ResourceLocation LAUNCH_SETTINGS_BUTTON_HOVER = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/launch_settings_button_hover.png");
    private static final ResourceLocation APPLY_BUTTON = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/apply_button.png");
    private static final ResourceLocation APPLY_BUTTON_HOVER = ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/gui/sprites/container/apply_button_hover.png");


    private static final int mapLeft = 8;
    private static final int mapTop = 16;
    private static final int mapWidth = 54;
    private static final int mapHeight = 54;

    private static final int fuelLeft = 110;
    private static final int fuelTop = 23;
    private static final int fuelWidth = 1;
    private static final int fuelHeight = 47;
    private static final int fuelClickMargin = 1;
    private static final int burnTimeRightGap = 3;

    private static final int trajectoryLeft = 114;
    private static final int trajectoryTop = 16;
    private static final int trajectoryWidth = 53;
    private static final int trajectoryHeight = 53;
    private static final int trajectoryPadding = 2;

    private static final int arrowWidth = 1;
    private static final int arrowHeight = 9;

    private static final int launchBoxesWidth = 14;

    private static final int launchPreviewLeft = 115;
    private static final int launchPreviewTop = 17;
    private static final int launchPreviewHeight = 51;

    private static final int launchNoteHeight = 6;
    private static final int launchNoteLeft = trajectoryLeft + 10;
    private static final int launchNotePadding = 1;

    private static final int applyButtonLeft = 157;
    private static final int applyButtonTop = 28;
    private static final int applyButtonWidth = 10;
    private static final int applyButtonHeight = 5;

    private static final int cyclePageButtonLeft = 157;
    private static final int cyclePageButtonTop = 17;
    private static final int cyclePageButtonWidth = 10;
    private static final int cyclePageButtonHeight = 10;

    private static final int cycleSolutionsButtonLeft = 146;
    private static final int cycleSolutionsButtonTop = 17;
    private static final int cycleSolutionsButtonWidth = 10;
    private static final int cycleSolutionsButtonHeight = 10;

    private double currentMapCrosshairX = 0;
    private double currentMapCrosshairZ = 0;
    private double currentFuel1 = 0;
    private double currentFuel2 = 0;

    // 0 trajectory, 1 launch settings
    private int page = 0;

    private static final int graphSize = Math.min(trajectoryWidth, trajectoryHeight) - trajectoryPadding * 2;

    private final boolean[] graphCurve = new boolean[graphSize * graphSize];
    private boolean hasGraph = false;
    private int graphStartLine, graphTargetX, graphTargetY;
    private double lastFuelPercent = 0;
    private double distanceToTarget = Double.NaN;
    private double flightTime = Double.NaN;
    private BlockPos lastTargetPos = new BlockPos(0, 0, 0);
    private BlockPos lastLaunchPadCentre = new BlockPos(0, 0, 0);
    private double lastLaunchAngle = 0;
    private float lastInitialVelocity = 0;
    private int lastIgnitionTick = 0;
    private int lastPitchoverTick = 0;

    private SmallEditBox tbLaunchVelocity, tbPitchoverTime, tbIgnitionTime;

    private record LaunchSample(int tick, double altitude, double pitch) {}
    private final List<LaunchSample> launchSamples = new ArrayList<>();

    public NavigationPanelScreen(NavigationPanelMenu abstractContainerMenu, Inventory inventory, Component component) {
        super(abstractContainerMenu, inventory, component);
    }

    @Override
    protected void init() {
        super.init();

        var launchVelText = Component.translatable("gui.createmissiles.navigation_panel.initial_velocity_tooltip");
        var pitchoverText = Component.translatable("gui.createmissiles.navigation_panel.pitchover_start_time_tooltip");
        var ignitionText = Component.translatable("gui.createmissiles.navigation_panel.ignition_start_time_tooltip");

        tbLaunchVelocity = makeBox(
                new SmallEditBox(this.font, 0, 0, launchBoxesWidth, 6, launchVelText),
                positiveFloatFilter(40),
                0xFFFF0000,
                launchVelText
        );
        tbPitchoverTime = makeBox(
                new SmallEditBox(this.font, 0, 0, launchBoxesWidth, 6, pitchoverText),
                positiveFloatFilter(Float.MAX_VALUE),
                0xFF00FF00,
                pitchoverText
        );
        tbIgnitionTime = makeBox(
                new SmallEditBox(this.font, 0, 0, launchBoxesWidth, 6, ignitionText),
                positiveFloatFilter(Float.MAX_VALUE),
                0xFF0000FF,
                ignitionText
        );

        resetLaunchBoxes();
    }

    private SmallEditBox makeBox(SmallEditBox box, Predicate<String> filter, int colour, Component message) {
        box.setFilter(filter);
        box.setMaxLength(10);
        box.setFocused(false);
        box.setVisible(false);
        box.setBorderColour(colour);
        box.setTooltip(Tooltip.create(message));
        this.addRenderableWidget(box);
        return box;
    }

    private void resetLaunchBoxes() {
        tbLaunchVelocity.setValue(String.valueOf(getMenu().getInitialVelocity()));
        tbIgnitionTime.setValue(String.valueOf(getMenu().getIgnitionTick() / 20f));
        tbPitchoverTime.setValue(String.valueOf(getMenu().getPitchoverTick() / 20f));
    }

    private void linkLaunchTimes() {
        if (parseTickBox(tbPitchoverTime) <= parseTickBox(tbIgnitionTime)) return;
        if (getFocused() == tbPitchoverTime) tbIgnitionTime.setValue(String.valueOf(parseTickBox(tbPitchoverTime) / 20f));
        else if (getFocused() == tbIgnitionTime) tbPitchoverTime.setValue(String.valueOf(parseTickBox(tbIgnitionTime) / 20f));
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        var changedListener = getFocused() != null && getFocused() != listener;
        if (changedListener) linkLaunchTimes();
        super.setFocused(listener);
    }

    private void sendLaunchParameters() {
        getMenu().setLaunchParameters(parseVelocityBox(tbLaunchVelocity), parseTickBox(tbIgnitionTime), parseTickBox(tbPitchoverTime));
    }

    @Override
    public void render(@NotNull GuiGraphics gui, int i, int j, float f) {
        super.render(gui, i, j, f);
        this.renderTooltip(gui, i, j);

        renderCrosshair(gui);
    }

    @Override
    protected void renderBg(GuiGraphics gui, float f, int i, int j) {
        gui.pose().pushPose();
        gui.pose().translate(leftPos, topPos, 0);

        gui.blit(BACKGROUND, 0, 0, 0, 0, this.imageWidth, this.imageHeight);

        if (lastInitialVelocity != getMenu().getInitialVelocity() || lastPitchoverTick != getMenu().getPitchoverTick() || lastIgnitionTick != getMenu().getIgnitionTick()) resetLaunchBoxes();
        simulateTrajectory();

        if (renderProblems(gui)) {
            renderPageButton(gui, i, j, f);
            setLaunchBoxesVisible(page == 1);
            if (page == 0) renderTrajectoryPage(gui, i, j, f);
            else renderLaunchPage(gui, i, j);
        } else {
            setLaunchBoxesVisible(false);
        }

        renderFuel(gui);
        renderMap(gui);
        gui.pose().popPose();
    }

    private void setLaunchBoxesVisible(boolean visible) {
        for (SmallEditBox box : new SmallEditBox[]{tbLaunchVelocity, tbPitchoverTime, tbIgnitionTime}) {
            box.setVisible(visible);
            if (!visible && box.isFocused()) {
                box.setFocused(false);
                if (getFocused() == box) setFocused(null);
            }
        }
    }

    private void renderPageButton(GuiGraphics gui, int i, int j, float f) {
        PoseStack poseStack = gui.pose();
        poseStack.pushPose();
        var hovering = isHovering(cyclePageButtonLeft, cyclePageButtonTop, cyclePageButtonWidth, cyclePageButtonHeight, i, j);
        ResourceLocation resource;
        if (hovering) resource = page == 0 ? LAUNCH_SETTINGS_BUTTON_HOVER : TRAJECTORY_SETTINGS_BUTTON_HOVER;
        else resource = page == 0 ? LAUNCH_SETTINGS_BUTTON : TRAJECTORY_SETTINGS_BUTTON;

        gui.blit(
                resource,
                cyclePageButtonLeft, cyclePageButtonTop,
                0, 0,
                cyclePageButtonWidth, cyclePageButtonHeight,
                cyclePageButtonWidth, cyclePageButtonHeight
        );
        poseStack.popPose();
    }

    private void renderApplyButton(GuiGraphics gui, int i, int j) {
        PoseStack poseStack = gui.pose();
        poseStack.pushPose();
        var hovering = isHovering(applyButtonLeft, applyButtonTop, applyButtonWidth, applyButtonHeight, i, j);
        ResourceLocation resource;
        resource = hovering ? APPLY_BUTTON_HOVER : APPLY_BUTTON;

        gui.blit(
                resource,
                applyButtonLeft, applyButtonTop,
                0, 0,
                applyButtonWidth, applyButtonHeight,
                applyButtonWidth, applyButtonHeight
        );
        poseStack.popPose();
    }

    @Override
    public boolean mouseClicked(double x, double z, int i) {
        if (page == 0 && getMenu().hasMultipleSolutions() && isHovering(cycleSolutionsButtonLeft, cycleSolutionsButtonTop, cycleSolutionsButtonWidth, cycleSolutionsButtonHeight, x, z)) {
            getMenu().cycleSolutions();
        }

        if (editedLaunchParams() && isHovering(applyButtonLeft, applyButtonTop, applyButtonWidth, applyButtonHeight, x, z)) {
            sendLaunchParameters();
        }

        if (isHovering(cyclePageButtonLeft, cyclePageButtonTop, cyclePageButtonWidth, cyclePageButtonHeight, x, z)) {
            page = (page + 1) % 2;
        }

        if (isHovering(mapLeft, mapTop, mapWidth, mapHeight, x, z)) {
            double mapCrosshairX = (x - leftPos - mapLeft) * (128D / mapWidth);
            double mapCrosshairZ = (z - topPos - mapTop) * (128D / mapHeight);

            ItemStack map = getMenu().getMap();
            if (minecraft == null ||
                    minecraft.level == null ||
                    map == null ||
                    MapItem.getSavedData(map, minecraft.level) == null
            )
                return super.mouseClicked(x, z, i);

            getMenu().clickMap(mapCrosshairX, mapCrosshairZ);
        }

        if (isHovering(fuelLeft - fuelClickMargin, fuelTop - fuelClickMargin, fuelWidth + 2 * fuelClickMargin, fuelHeight + 2 * fuelClickMargin, x, z)) {
            double fuelClickZ = z - topPos - fuelTop;
            getMenu().clickFuel((float) (1 - fuelClickZ / fuelHeight));
        }

        return super.mouseClicked(x, z, i);
    }

    private boolean editedLaunchParams() {
        return getMenu().getPitchoverTick() != parseTickBox(tbPitchoverTime) || getMenu().getIgnitionTick() != parseTickBox(tbIgnitionTime) || getMenu().getInitialVelocity() != parseVelocityBox(tbLaunchVelocity);
    }

    private void renderMap(GuiGraphics gui) {
        assert minecraft != null && minecraft.level != null;

        ItemStack mapItem = getMenu().getMap();
        if (mapItem == null){
            gui.blit(NO_MAP, mapLeft, mapTop, 5, 0, 0, mapWidth, mapHeight, mapWidth, mapHeight);
            return;
        }

        MapId mapId = mapItem.get(DataComponents.MAP_ID);
        MapItemSavedData mapData = mapId != null ? MapItem.getSavedData(mapId, minecraft.level) : null;
        if(mapId == null || mapData == null) {
            gui.blit(MAP_ERROR, mapLeft, mapTop, 5, 0, 0, mapWidth, mapHeight, mapWidth, mapHeight);
            return;
        }

        gui.pose().pushPose();
        gui.pose().translate(mapLeft, mapTop, 1);
        gui.pose().scale((float) mapWidth / 128, (float) mapHeight / 128, 1);
        this.minecraft.gameRenderer.getMapRenderer().render(gui.pose(), gui.bufferSource(), mapId, mapData, true, 15728880);
        gui.pose().popPose();
    }

    private void renderCrosshair(GuiGraphics gui) {
        int targetMapCrosshairX = getMenu().getMapCrosshairX();
        int targetMapCrosshairZ = getMenu().getMapCrosshairZ();

        currentMapCrosshairX += (targetMapCrosshairX - currentMapCrosshairX) * 0.1F;
        currentMapCrosshairZ += (targetMapCrosshairZ - currentMapCrosshairZ) * 0.1F;

        int scaledX = (int) (currentMapCrosshairX * mapWidth / 128);
        int scaledY = (int) (currentMapCrosshairZ * mapHeight / 128);

        gui.pose().pushPose();
        gui.pose().translate(mapLeft + leftPos, mapTop + topPos, 10);

        // Scissor ignores poses
        int scissorLeft = leftPos + mapLeft;
        int scissorTop = topPos + mapTop;
        gui.enableScissor(scissorLeft - 1, scissorTop - 1, scissorLeft + mapWidth + 1, scissorTop + mapHeight + 1);

        gui.blit(MAP_TARGET, scaledX - 4, scaledY - 4, 2, 0, 0, 9, 9, 9, 9);

        gui.pose().pushPose();
        gui.pose().translate(0, 0, 1);
        gui.blit(MAP_TARGET_VERTICAL, scaledX - 2, -4, 1, 0, 0, 5, 62, 5 ,62);
        gui.blit(MAP_TARGET_HORIZONTAL, -4, scaledY - 2, 1, 0, 0, 62, 5, 62, 5);
        gui.pose().popPose();

        gui.disableScissor();
        gui.pose().popPose();
    }

    private boolean renderProblems(GuiGraphics gui) {
        assert minecraft != null;

        if (!getMenu().launchPadExists() || getMenu().assemblyPanelAbsent()){
            gui.blit(INVALID_SETUP, trajectoryLeft, trajectoryTop, 5, 0, 0, trajectoryWidth, trajectoryHeight, trajectoryWidth, trajectoryHeight);
            return false;
        }

        ItemStack mapItem = getMenu().getMap();
        if (mapItem == null){
            gui.blit(TRAJECTORY_NO_MAP, trajectoryLeft, trajectoryTop, 5, 0, 0, trajectoryWidth, trajectoryHeight, trajectoryWidth, trajectoryHeight);
            return false;
        }

        BlockPos source = getMenu().getSource();
        BlockPos target = getMenu().getTarget();

        if (source == null || target == null) {
            gui.blit(TRAJECTORY_TARGET_LOADING, trajectoryLeft, trajectoryTop, 5, 0, 0, trajectoryWidth, trajectoryHeight, trajectoryWidth, trajectoryHeight);
            return false;
        }

        ItemStack warhead = getMenu().getWarhead();
        ItemStack chassis = getMenu().getChassis();
        ItemStack thruster = getMenu().getThruster();

        if (warhead == null || chassis == null || thruster == null) {
            gui.blit(INVALID_SETUP, trajectoryLeft, trajectoryTop, 5, 0, 0, trajectoryWidth, trajectoryHeight, trajectoryWidth, trajectoryHeight);
            return false;
        }

        return hasGraph;
    }

    private void renderLaunchPage(GuiGraphics gui, int mouseX, int mouseY) {
        if (launchSamples.isEmpty()) return;

        if (editedLaunchParams()) {
            renderApplyButton(gui, mouseX, mouseY);
        }

        double bottom = Double.POSITIVE_INFINITY, top = Double.NEGATIVE_INFINITY;
        for (LaunchSample sample : launchSamples) {
            bottom = Math.min(bottom, sample.altitude);
            top = Math.max(top, sample.altitude);
        }
        double span = top - bottom;

        List<LaunchSample> grayPoints = new ArrayList<>();
        int lastY = 0;
        Integer redY = null, greenY = null, blueY = null;
        double greenAltitude = 0, blueAltitude = 0;
        for (int i = 0; i < launchSamples.size(); i++) {
            LaunchSample sample = launchSamples.get(i);
            var y = altitudeToPixel(sample.altitude, bottom, span);
            if (i == 0) redY = y;
            if (sample.tick == getMenu().getPitchoverTick()) {
                greenY = y;
                greenAltitude = sample.altitude - launchSamples.getFirst().altitude;
            }
            if (sample.tick == getMenu().getIgnitionTick()) {
                blueY = y;
                blueAltitude = sample.altitude - launchSamples.getFirst().altitude;
            }
            var isLast = i == launchSamples.size() - 1;
            if (!grayPoints.isEmpty() && !isLast && Math.abs(y - lastY) < 3) continue;
            grayPoints.add(sample);
            lastY = y;
        }

        // Arrows

        double initialPitch = launchSamples.getFirst().pitch;
        double totalTurn = getMenu().getLaunchAngle() - initialPitch;
        for (LaunchSample sample : grayPoints) {
            if (sample.tick < getMenu().getPitchoverTick()) continue;
            double proportion = Math.abs(totalTurn) > 1E-3 ? Mth.clamp((sample.pitch - initialPitch) / totalTurn, 0, 1) : 1;
            int colour = FastColor.ARGB32.lerp((float) proportion, 0x00FFFFFF, 0xFFFFFFFF);
            renderArrow(gui, altitudeToPixel(sample.altitude, bottom, span), sample.pitch, colour);
            if (Math.abs(proportion - 1) < 0.1) break;
        }

        // Dots

        for (LaunchSample sample : grayPoints) {
            int y = altitudeToPixel(sample.altitude, bottom, span);
            gui.fill(launchPreviewLeft, y, launchPreviewLeft + 1, y + 1, 0x77FFFFFF);
        }

        gui.fill(launchPreviewLeft, redY, launchPreviewLeft + 1, redY + 1, 0xFFFF0000);
        if (greenY != null) gui.fill(launchPreviewLeft, greenY, launchPreviewLeft + 1, greenY + 1, 0xFF00FF00);
        if (blueY != null) gui.fill(launchPreviewLeft, blueY, launchPreviewLeft + 1, blueY + 1, 0xFF0000FF);

        // notes

        var reserved = new ArrayList<Integer>();
        var redNoteY = getUnreservedNoteY(reserved, redY);
        var blueNoteY = getUnreservedNoteY(reserved, blueY != null ? blueY : launchPreviewTop + launchPreviewHeight);
        var greenNoteY = getUnreservedNoteY(reserved, greenY != null ? greenY : launchPreviewTop + launchPreviewHeight);

        tbLaunchVelocity.setPosition(leftPos + launchNoteLeft, topPos + redNoteY);
        tbPitchoverTime.setPosition(leftPos + launchNoteLeft, topPos + greenNoteY);
        tbIgnitionTime.setPosition(leftPos + launchNoteLeft, topPos + blueNoteY);

        gui.pose().pushPose();
        gui.pose().scale(0.5f, 0.5f, 1);

        var textX = (launchNoteLeft + launchBoxesWidth + 1) * 2;
        var greenAltitudeFormatted = new DecimalFormat("#0").format(greenAltitude);
        var blueAltitudeFormatted = new DecimalFormat("#0").format(blueAltitude);
        gui.drawString(this.font, Component.translatable("gui.createmissiles.navigation_panel.initial_velocity"), textX, redNoteY * 2 + 2, 0xFFFFFF);
        gui.drawString(this.font, Component.translatable("gui.createmissiles.navigation_panel.pitchover_start_time", greenAltitudeFormatted), textX, greenNoteY * 2 + 2, 0xFFFFFF);
        gui.drawString(this.font, Component.translatable("gui.createmissiles.navigation_panel.ignition_start_time", blueAltitudeFormatted), textX, blueNoteY * 2 + 2, 0xFFFFFF);

        gui.pose().popPose();
    }

    private Integer getUnreservedNoteY(ArrayList<Integer> reserved, int target) {
        var noteSpan = launchNoteHeight + launchNotePadding;
        var noteCenter = launchNoteHeight * 0.5d;
        var closest = IntStream.rangeClosed(launchPreviewTop, launchPreviewTop + launchPreviewHeight - launchNoteHeight + 1)
                .boxed()
                .filter(i -> reserved.stream().allMatch(j -> Math.abs(i - j) >= noteSpan))
                .min(Comparator.comparingDouble(i -> Math.abs(i + noteCenter - target)));
        closest.ifPresent(reserved::add);
        return closest.orElse(launchPreviewTop + launchPreviewHeight);
    }

    private void renderArrow(GuiGraphics gui, int pointY, double pitch, int colour) {
        gui.pose().pushPose();
        gui.pose().translate(launchPreviewLeft + 0.5f, pointY + 0.5f, 0);
        gui.pose().mulPose(Axis.ZP.rotationDegrees((float) (90 - pitch)));
        gui.pose().translate(-arrowWidth / 2f, -arrowHeight + 0.5, 0);
        RenderSystem.enableBlend();
        gui.setColor(FastColor.ARGB32.red(colour) / 255f, FastColor.ARGB32.green(colour) / 255f, FastColor.ARGB32.blue(colour) / 255f, FastColor.ARGB32.alpha(colour) / 255f);
        gui.blit(ROCKET_ARROW, 0, 0, 0, 0, 0, arrowWidth, arrowHeight, arrowWidth, arrowHeight);
        gui.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        gui.pose().popPose();
    }

    private static int altitudeToPixel(double altitude, double bottom, double span) {
        return launchPreviewTop + launchPreviewHeight - (span > 1E-3 ? (int) Math.round((altitude - bottom) / span * launchPreviewHeight) : 0);
    }

    private static double parseBox(SmallEditBox box) {
        try {
            return box.getValue().isEmpty() ? 0 : Double.parseDouble(box.getValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int parseTickBox(SmallEditBox box) {
        return (int) Math.round(parseBox(box) * 20);
    }

    private static float parseVelocityBox(SmallEditBox box) {
        return (float) parseBox(box);
    }

    private void renderTrajectoryPage(GuiGraphics gui, int mouseX, int mouseY, float f) {
        renderSolutionButton(gui, mouseX, mouseY, f);

        gui.pose().pushPose();
        gui.pose().translate(trajectoryLeft + trajectoryPadding, trajectoryTop + trajectoryPadding, 0);

        gui.hLine(0, graphSize - 1, graphStartLine, 0x77FFFFFF);
        for (int i = 0; i < graphCurve.length; i++) {
            if (!graphCurve[i]) continue;
            int x = i % graphSize, y = i / graphSize;
            gui.fill(x, y, x + 1, y + 1, 0xFFFFFFFF);
        }
        gui.fill(graphTargetX - 1, graphTargetY - 1, graphTargetX + 2, graphTargetY + 2, 0xFF00FF00);

        gui.pose().pushPose();
        gui.pose().scale(0.5f, 0.5f, 1);
        float redness = -(float) Math.pow(-(distanceToTarget / 10 + 1), -1);
        int colour = FastColor.ARGB32.lerp(redness, 0xFF0000, 0x00FF00);
        gui.drawString(
                this.font,
                new DecimalFormat("#0.00").format(distanceToTarget) + "m",
                0,
                0,
                colour
        );
        gui.drawString(
                this.font,
                new DecimalFormat("#0.00").format(flightTime) + "s",
                0,
                this.font.lineHeight,
                0xFFFFFF
        );
        gui.drawString(
                this.font,
                new DecimalFormat("#0.00").format(getMenu().getLaunchAngle()) + "°",
                0,
                this.font.lineHeight*2,
                0xFFFFFF
        );
        gui.pose().popPose();
        gui.pose().popPose();
    }

    private void renderFuel(GuiGraphics gui) {
        currentFuel1 += (getMenu().getFuelPercent() - currentFuel2) * 0.1;
        currentFuel2 += (currentFuel1 - currentFuel2) * 0.1;

        int barHeight = fuelHeight - (int)(currentFuel2 * fuelHeight);
        barHeight = Math.clamp(barHeight, 1, fuelHeight);

        gui.pose().pushPose();
        gui.pose().translate(fuelLeft, fuelTop, 0);
        gui.blit(FUEL, 0, barHeight, 0, 0, barHeight, fuelWidth, fuelHeight - barHeight, fuelWidth, barHeight);
        gui.blit(MIN_THRUST_DURATION, -2, barHeight - 2, 0, 0, 0, 3, 3, 3, 3);
        renderBurnTime(gui, barHeight);
        gui.pose().popPose();
    }

    private void renderBurnTime(GuiGraphics gui, int barHeight) {
        if (!(PartTypes.get(getMenu().getWarhead()) instanceof WarheadType warheadType
                && PartTypes.get(getMenu().getChassis()) instanceof ChassisType chassisType
                && PartTypes.get(getMenu().getThruster()) instanceof ThrusterType thrusterType)) return;

        double burnTime = Mth.clamp(currentFuel2, 0, 1) * new MissileStats(warheadType, chassisType, thrusterType).getBurnTime();
        String text = new DecimalFormat("#0.00").format(burnTime) + "s";

        gui.pose().pushPose();
        gui.pose().translate(-burnTimeRightGap, barHeight, 0);
        gui.pose().scale(0.5f, 0.5f, 1);
        gui.drawString(this.font, text, -this.font.width(text), -this.font.lineHeight / 2, 0x404040, false);
        gui.pose().popPose();
    }

    private void renderSolutionButton(GuiGraphics guiGraphics, int i, int j, float f) {
        if (getMenu().hasMultipleSolutions()) {
            PoseStack poseStack = guiGraphics.pose();
            poseStack.pushPose();
            ResourceLocation resource = isHovering(cycleSolutionsButtonLeft, cycleSolutionsButtonTop, cycleSolutionsButtonWidth, cycleSolutionsButtonHeight, i, j) ? SOLUTION_BUTTON_HOVER : SOLUTION_BUTTON;
            guiGraphics.blit(
                    resource,
                    cycleSolutionsButtonLeft, cycleSolutionsButtonTop,
                    0, 0,
                    cycleSolutionsButtonWidth, cycleSolutionsButtonHeight,
                    cycleSolutionsButtonWidth, cycleSolutionsButtonHeight
            );
            poseStack.popPose();
        }
    }

    private void simulateTrajectory() {
        assert minecraft != null && minecraft.level != null;
        BlockPos target = getMenu().getTarget();
        BlockPos launchPadCentre = MultiblockHelper.findLaunchPadCentre(getMenu().getSource(), minecraft.level);
        if (target == null || launchPadCentre == null) {
            distanceToTarget = Double.NaN;
            hasGraph = false;
            return;
        }

        WarheadType warheadType = (WarheadType) PartTypes.get(getMenu().getWarhead());
        ChassisType chassisType = (ChassisType) PartTypes.get(getMenu().getChassis());
        ThrusterType thrusterType = (ThrusterType) PartTypes.get(getMenu().getThruster());
        if (warheadType == null || chassisType == null || thrusterType == null) {
            hasGraph = false;
            distanceToTarget = Double.NaN;
            return;
        }

        double launchAngle = getMenu().getLaunchAngle();
        float initialVelocity = getMenu().getInitialVelocity();
        int ignitionTick = getMenu().getIgnitionTick();
        int pitchoverTick = getMenu().getPitchoverTick();
        if (hasGraph &&
                target.equals(lastTargetPos) &&
                launchPadCentre.equals(lastLaunchPadCentre) &&
                lastFuelPercent == getMenu().getFuelPercent() &&
                Double.compare(lastLaunchAngle, launchAngle) == 0 &&
                Float.compare(lastInitialVelocity, initialVelocity) == 0 &&
                lastIgnitionTick == ignitionTick &&
                lastPitchoverTick == pitchoverTick
        ) return;
        lastTargetPos = target;
        lastLaunchPadCentre = launchPadCentre;
        lastFuelPercent = getMenu().getFuelPercent();
        lastLaunchAngle = launchAngle;
        lastInitialVelocity = initialVelocity;
        lastIgnitionTick = ignitionTick;
        lastPitchoverTick = pitchoverTick;

        hasGraph = false;
        distanceToTarget = Double.NaN;
        flightTime = Double.NaN;
        launchSamples.clear();

        if (Double.isNaN(launchAngle)) return;

        Vector3d start = new Vector3d(launchPadCentre.getX(), launchPadCentre.getY(), launchPadCentre.getZ()).add(.5, .5, .5);
        Vector3d end = new Vector3d(target.getX(), target.getY(), target.getZ()).add(.5, .5, .5);
        double directionX = end.x - start.x;
        double directionZ = end.z - start.z;
        double horizontalDistance = Math.sqrt(directionX * directionX + directionZ * directionZ);

        BallisticTrajectory trajectory = new BallisticTrajectory(
                start, end,
                warheadType, chassisType, thrusterType,
                launchAngle,
                getMenu().getFuelPercent(),
                initialVelocity,
                ignitionTick,
                pitchoverTick
        );

        List<Vector2d> path = new ArrayList<>();
        var ticks = new AtomicLong();
        AimableTrajectorySolver.Flight flight = AimableTrajectorySolver.simulate(trajectory, launchAngle, simulated -> {
            Vector3d position = simulated.getPosition();
            if (simulated instanceof BallisticTrajectory ballistic && ballistic.getTick() <= getMenu().getIgnitionTick())
                launchSamples.add(new LaunchSample(ballistic.getTick(), position.y, ballistic.getPitch()));
            double offsetX = position.x - start.x;
            double offsetZ = position.z - start.z;
            double distance = horizontalDistance > 0
                    ? (offsetX * directionX + offsetZ * directionZ) / horizontalDistance
                    : Math.sqrt(offsetX * offsetX + offsetZ * offsetZ);
            ticks.getAndIncrement();
            path.add(new Vector2d(distance, position.y));
        });
        if (path.isEmpty()) return;

        distanceToTarget = flight.miss();
        flightTime = (double) ticks.get() / 20;
        buildGraph(path, start.y, new Vector2d(horizontalDistance, end.y));
    }

    private void buildGraph(List<Vector2d> path, double startY, Vector2d target) {
        Vector2d apex = path.getFirst();
        for (Vector2d point : path) {
            if (point.y > apex.y) apex = point;
        }

        double left = 0;
        double bottom = Math.min(startY, target.y);
        double right = Math.max(target.x, apex.x);
        double top = Math.max(apex.y, target.y);
        double span = Math.max(Math.max(right - left, top - bottom), 1);
        double scale = (graphSize - 1) / span;

        Arrays.fill(graphCurve, false);
        double lastX = (path.getFirst().x - left) * scale;
        double lastY = (graphSize - 1) - (path.getFirst().y - bottom) * scale;
        for (Vector2d point : path) {
            double x = (point.x - left) * scale;
            double y = (graphSize - 1) - (point.y - bottom) * scale;
            int steps = (int) Math.ceil(Math.max(Math.abs(x - lastX), Math.abs(y - lastY)));
            for (int i = 0; i <= steps; i++) {
                double t = steps == 0 ? 1 : (double) i / steps;
                int pixelX = (int) Math.round(lastX + (x - lastX) * t);
                int pixelY = (int) Math.round(lastY + (y - lastY) * t);
                if (pixelX < 0 || pixelX >= graphSize || pixelY < 0 || pixelY >= graphSize) continue;
                graphCurve[pixelY * graphSize + pixelX] = true;
            }
            lastX = x;
            lastY = y;
        }

        graphStartLine = (int) Math.round((graphSize - 1) - (startY - bottom) * scale);
        graphTargetX = (int) Math.round((target.x - left) * scale);
        graphTargetY = (int) Math.round((graphSize - 1) - (target.y - bottom) * scale);
        hasGraph = true;
    }

    private static @NotNull Predicate<String> positiveFloatFilter(float max) {
        return s -> {
            if (s.isEmpty() || s.equals(".")) return true;
            try {
                var f = Float.parseFloat(s);
                return f >= 0 && Float.isFinite(f) && f <= max;
            } catch (NumberFormatException e) {
                return false;
            }
        };
    }
}
