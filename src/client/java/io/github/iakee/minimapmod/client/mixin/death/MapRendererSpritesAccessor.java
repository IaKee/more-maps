package io.github.iakee.minimapmod.client.mixin.death;

import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MapRenderer.class)
public interface MapRendererSpritesAccessor {
	@Accessor("decorationSprites")
	TextureAtlas minimapmod$getDecorationSprites();
}
