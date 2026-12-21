package net.woukie.createmissiles.block.navigationpanel.messages;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.block.navigationpanel.NavigationPanelBlockEntity;
import net.woukie.createmissiles.block.navigationpanel.NavigationPanelInstanceTracker;

public record SetLaunchParametersMessage(int sourceX, int sourceY, int sourceZ, float initialVelocity, int ignitionTick, int pitchoverTick) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SetLaunchParametersMessage> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "navigation_panel_set_launch_parameters"));

    public static final StreamCodec<ByteBuf, SetLaunchParametersMessage> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            SetLaunchParametersMessage::sourceX,
            ByteBufCodecs.INT,
            SetLaunchParametersMessage::sourceY,
            ByteBufCodecs.INT,
            SetLaunchParametersMessage::sourceZ,
            ByteBufCodecs.FLOAT,
            SetLaunchParametersMessage::initialVelocity,
            ByteBufCodecs.VAR_INT,
            SetLaunchParametersMessage::ignitionTick,
            ByteBufCodecs.VAR_INT,
            SetLaunchParametersMessage::pitchoverTick,
            SetLaunchParametersMessage::new
    );

    public void apply(final IPayloadContext context) {
        Player player = context.player();
        NavigationPanelBlockEntity blockEntity = NavigationPanelInstanceTracker.get(player.level(), new BlockPos(sourceX, sourceY, sourceZ));

        if (blockEntity == null || initialVelocity < 0 || ignitionTick < 0 || pitchoverTick < 0)
            return;

        blockEntity.setLaunchParameters(initialVelocity, ignitionTick, pitchoverTick);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
