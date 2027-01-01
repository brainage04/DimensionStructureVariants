package io.github.brainage04.dimensionstructurevariants.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// Template id survives resource reloads, unlike the template object
// (TemplateStructurePiece.java:69-71, StructureTemplateManager.java:116-118).
@Mixin(TemplateStructurePiece.class)
public interface ITemplateStructurePieceAccess {
    @Invoker("makeTemplateLocation")
    Identifier dimensionstructurevariants$templateLocation();
}
