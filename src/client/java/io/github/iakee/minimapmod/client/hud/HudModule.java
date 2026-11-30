package io.github.iakee.minimapmod.client.hud;

import io.github.iakee.minimapmod.MinimapMod;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public final class HudModule {
	public static final Identifier HUD_ELEMENT_ID = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"minimap"
	);

	private static final HudState STATE = new HudState();

	private HudModule() {
	}

	public static void initClient() {
		HudKeybindings.init(STATE);
		HudElementRegistry.addLast(HUD_ELEMENT_ID, new MinimapHudRenderer(STATE));
	}

	public static HudState getState() {
		return STATE;
	}
}
