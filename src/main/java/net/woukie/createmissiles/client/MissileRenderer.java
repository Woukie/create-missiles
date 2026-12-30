package net.woukie.createmissiles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.entity.MissileEntity;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import net.woukie.createmissiles.registry.PartModels;
import net.woukie.createmissiles.registry.PartTypes;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

public class MissileRenderer extends EntityRenderer<MissileEntity> {
    private record BakedKey(MissilePartModel model, int stage) {}
    private static final Map<BakedKey, ModelPart> BAKED_PARTS = new HashMap<>();

    static void clearBakedParts() {
        BAKED_PARTS.clear();
    }

    public MissileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public void render(@NotNull MissileEntity entity, float f, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource multiBufferSource, int i) {
        WarheadType warheadType = (WarheadType) PartTypes.get(entity.getWarheadType());
        ChassisType chassisType = (ChassisType) PartTypes.get(entity.getChassisType());
        ThrusterType thrusterType = (ThrusterType) PartTypes.get(entity.getThrusterType());

        poseStack.pushPose();
        Vector3f offset = new Vector3f(0, entity.getBaseOffset() * 16, 0);
        Vector3f rotation = entity.getRenderRotation(partialTick);

        if (thrusterType != null)
            renderPart(poseStack, multiBufferSource, i, PartModels.getModel(thrusterType.getResourceLocation()), entity.getThrusterBuildPercent(), offset, rotation);

        if (chassisType != null)
            renderPart(poseStack, multiBufferSource, i, PartModels.getModel(chassisType.getResourceLocation()), entity.getChassisBuildPercent(), offset, rotation);

        if (warheadType != null)
            renderPart(poseStack, multiBufferSource, i, PartModels.getModel(warheadType.getResourceLocation()), entity.getWarheadBuildPercent(), offset, rotation);

        super.render(entity, f, partialTick, poseStack, multiBufferSource, i);
        poseStack.popPose();
    }

    private static void renderPart(@NotNull PoseStack poseStack, @NotNull MultiBufferSource multiBufferSource, int i, MissilePartModel model, int buildPercent, Vector3f offset, Vector3f rotation) {
        int stage = model.getStage(buildPercent);

        var attachments = model.getAttachements(stage);
        offset.add(attachments.get("bottom"));

        ModelPart part = BAKED_PARTS.computeIfAbsent(new BakedKey(model, stage), key -> key.model().getLayerDefinition(key.stage()).bakeRoot());
        part.resetPose();
        part.offsetRotation(new Vector3f(rotation));
        Vector3f vec = new Vector3f(offset);
        part.offsetPos(vec.rotateX(rotation.x).rotateY(rotation.y).rotateZ(rotation.z));
        VertexConsumer warheadVertexConsumer = multiBufferSource.getBuffer(RenderType.entityTranslucent(model.getTexture(stage)));
        part.render(poseStack, warheadVertexConsumer, i, OverlayTexture.NO_OVERLAY);

        if (attachments.containsKey("top")) offset.add(attachments.get("top"));
    }

    public @NotNull ResourceLocation getTextureLocation(@NotNull MissileEntity entity) {
        return ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "textures/entity/gunpowder_thruster.png");
    }
}
