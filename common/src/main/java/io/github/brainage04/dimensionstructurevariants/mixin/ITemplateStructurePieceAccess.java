package io.github.brainage04.dimensionstructurevariants.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The id of a template piece's template ({@code TemplateStructurePiece.java:69-71}), which a piece
 * keeps across a resource reload, unlike the template object ({@code
 * StructureTemplateManager.java:116-118}).
 */
@Mixin(TemplateStructurePiece.class)
public interface ITemplateStructurePieceAccess {
    @Invoker("makeTemplateLocation")
    Identifier dimensionstructurevariants$templateLocation();
}
