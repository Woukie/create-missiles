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

public record ClickCycleSolutionMessage(int sourceX, int sourceY, int sourceZ) implements CustomPacketPayload {
    public static final Type<ClickCycleSolutionMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "navigation_panel_click_cycle_solution"));

    public static final StreamCodec<ByteBuf, ClickCycleSolutionMessage> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT,
            ClickCycleSolutionMessage::sourceX,
            ByteBufCodecs.INT,
            ClickCycleSolutionMessage::sourceY,
            ByteBufCodecs.INT,
            ClickCycleSolutionMessage::sourceZ,
            ClickCycleSolutionMessage::new
    );

    public void apply(final IPayloadContext context) {
        Player player = context.player();
        NavigationPanelBlockEntity blockEntity = NavigationPanelInstanceTracker.get(player.level(), new BlockPos(sourceX, sourceY, sourceZ));
        if (blockEntity != null) blockEntity.cycleSolution();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
