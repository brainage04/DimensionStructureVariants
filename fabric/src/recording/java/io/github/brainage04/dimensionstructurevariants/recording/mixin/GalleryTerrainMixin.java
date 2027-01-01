package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.brainage04.dimensionstructurevariants.PlacementGallery;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The normal cylindrical fog is centred on the eye and also clips high aerial views by Y. */
@Mixin(ShaderManager.class)
abstract class GalleryTerrainMixin {
    @ModifyExpressionValue(
            method = "loadShader",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
    private static String gallery$terrain(final String source, final Identifier path) {
        if (!PlacementGallery.requested() || !path.getPath().equals("shaders/core/terrain.vsh")) {
            return source;
        }
        // film-setting: fade the last two chunks on each side of the square, not the structure
        final String original = "cylindricalVertexDistance = fog_cylindrical_distance(pos);";
        if (!source.contains(original)) {
            throw new IllegalStateException(
                    "Terrain shader no longer exposes the gallery fog distance");
        }
        return source.replace(
                original,
                """
                vec2 edge = abs(pos.xz + vec2(FogEnvironmentalStart - 2048.0, FogEnvironmentalEnd - 4096.0));
                cylindricalVertexDistance = FogEnvironmentalStart > 1024.0
                    ? max(edge.x, edge.y) : fog_cylindrical_distance(pos);
                """);
    }
}
