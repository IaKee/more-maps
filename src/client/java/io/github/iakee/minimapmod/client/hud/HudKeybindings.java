package io.github.iakee.minimapmod.client.hud;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.iakee.minimapmod.MinimapMod;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class HudKeybindings {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
		Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "hud")
	);

	public static final String KEY_TOGGLE = "minimapmod.hud.key.toggle";
	public static final String KEY_ZOOM_IN = "minimapmod.hud.key.zoom_in";
	public static final String KEY_ZOOM_OUT = "minimapmod.hud.key.zoom_out";

	private static KeyMapping toggleHudKey;
	private static KeyMapping zoomInKey;
	private static KeyMapping zoomOutKey;

	private HudKeybindings() {
	}

	public static void init(HudState hudState) {
		toggleHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			KEY_TOGGLE,
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_H,
			CATEGORY
		));
		zoomInKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			KEY_ZOOM_IN,
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_EQUALS,
			CATEGORY
		));
		zoomOutKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			KEY_ZOOM_OUT,
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_MINUS,
			CATEGORY
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleHudKey.consumeClick()) {
				hudState.toggleVisible();
			}
			while (zoomInKey.consumeClick()) {
				hudState.zoomIn();
			}
			while (zoomOutKey.consumeClick()) {
				hudState.zoomOut();
			}
		});
	}
}
