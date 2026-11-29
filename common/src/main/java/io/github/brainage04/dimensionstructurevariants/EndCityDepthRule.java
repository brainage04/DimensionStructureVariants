package io.github.brainage04.dimensionstructurevariants;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The depth rule of End cities in Overworld oceans: a city whose floor lies under more water than
 * its tallest building rises above the surface would be a seabed ruin whose towers hardly show, so
 * it is not generated. This is this mod's policy, not vanilla's or FloodedEnd's. Dropping it means
 * deleting this class, its one call in {@link EndCityAtSea} and {@code EndCityDepthGameTests}.
 */
final class EndCityDepthRule {
    /**
     * Blocks of water over the floor a city may have for each block its tallest building rises
     * above the water surface. One keeps at least half of the city's height in the air.
     */
    static final int MAX_WATER_DEPTH_PER_BLOCK_ABOVE_SURFACE = 1;

    private EndCityDepthRule() {}

    /**
     * Whether the city is refused. The ship is left out, because it is moved to the water surface.
     *
     * @param floorY the y the city stands on
     * @param waterSurfaceY the y of the topmost water block over the floor
     */
    static boolean refuses(
            List<StructurePiece> pieces,
            Structure.GenerationContext context,
            int floorY,
            int waterSurfaceY) {
        StructureTemplate ship =
                context.structureTemplateManager().getOrCreate(EndShipMooring.SHIP_TEMPLATE);
        int top = floorY;
        for (StructurePiece piece : pieces) {
            if (EndShipMooring.isShip(piece, ship)) continue;
            top = Math.max(top, piece.getBoundingBox().maxY());
        }
        return (top - waterSurfaceY) * MAX_WATER_DEPTH_PER_BLOCK_ABOVE_SURFACE
                < waterSurfaceY - floorY;
    }
}
