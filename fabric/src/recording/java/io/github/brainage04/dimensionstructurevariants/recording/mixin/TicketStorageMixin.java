package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariantsFilm;
import java.util.function.BiConsumer;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TicketStorage.class)
abstract class TicketStorageMixin implements DimensionStructureVariantsFilm.IStageTickets {
    @Override
    @Invoker("forEachTicket")
    public abstract void dimensionstructurevariants$forEachTicket(
            BiConsumer<ChunkPos, Ticket> consumer);
}
