package io.github.iakee.minimapmod.client.waypoint;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.waypoint.WaypointLogic;
import io.github.iakee.minimapmod.waypoint.WaypointRenderPlanner;
import io.github.iakee.minimapmod.waypoint.WaypointSyncPayload;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the banner waypoints of the carried maps in the 3D world: a translucent vertical beam in the banner
 * colour plus a see-through label with the banner name (if any) and the distance in blocks.
 */
public final class WaypointWorldRenderer {
	/** Waypoints farther than this are drawn at this distance (scaled), so they never hit the far plane / fog. */
	private static final double CLAMP_DISTANCE = 96.0;
	/** Beyond this distance the label keeps a constant on-screen size. */
	private static final double LABEL_NEAR_DISTANCE = 10.0;
	/** Beyond this distance the beam keeps a constant on-screen width. */
	private static final double BEAM_NEAR_DISTANCE = 24.0;
	private static final float BEAM_HALF_WIDTH = 0.12F;
	private static final float BEAM_HEIGHT = 96.0F;
	private static final float LABEL_HEIGHT = 2.2F;
	private static final int BEAM_ALPHA = 0x70;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** Color of death waypoints: pale blue-white, unlike any banner color. */
	public static final int DEATH_COLOR = 0xDCE4FF;

	private WaypointWorldRenderer() {
	}

	public static void render(LevelRenderContext context) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null) {
			return;
		}
		List<WaypointSyncPayload.MapEntry> maps = ClientWaypointStore.maps();
		CameraRenderState camera = context.levelState().cameraRenderState;
		if (camera == null || camera.pos == null) {
			return;
		}

		Set<Integer> carried = carriedMapIds(player.getInventory());
		List<WaypointRenderPlanner.Candidate<Component>> candidates = new ArrayList<>();
		for (WaypointSyncPayload.MapEntry entry : maps) {
			if (!carried.contains(entry.mapId())) {
				continue;
			}
			for (MapBanner banner : entry.banners()) {
				candidates.add(new WaypointRenderPlanner.Candidate<>(
					entry.dimension(),
					banner.pos().getX(),
					banner.pos().getY(),
					banner.pos().getZ(),
					banner.color().getTextureDiffuseColor() & 0xFFFFFF,
					banner.name().orElse(null)
				));
			}
		}
		addDeathCandidates(player.getInventory(), candidates);
		if (candidates.isEmpty()) {
			return;
		}

		ModConfig.Waypoint config = ModConfig.get().waypoint();
		Vec3 cameraPos = camera.pos;
		List<WaypointRenderPlanner.Planned<Component>> planned = WaypointRenderPlanner.plan(
			candidates,
			minecraft.level.dimension().identifier().toString(),
			cameraPos.x,
			cameraPos.y,
			cameraPos.z,
			config.maxRenderDistance(),
			config.hideWithin(),
			WaypointRenderPlanner.MAX_RENDERED_WAYPOINTS
		);
		if (planned.isEmpty()) {
			return;
		}

		PoseStack poseStack = context.poseStack();
		SubmitNodeCollector collector = context.submitNodeCollector();
		for (WaypointRenderPlanner.Planned<Component> waypoint : planned) {
			submitWaypoint(poseStack, collector, camera, cameraPos, waypoint);
		}
	}

	private static void submitWaypoint(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState camera,
		Vec3 cameraPos,
		WaypointRenderPlanner.Planned<Component> waypoint
	) {
		double dx = waypoint.x() + 0.5 - cameraPos.x;
		double dy = waypoint.y() - cameraPos.y;
		double dz = waypoint.z() + 0.5 - cameraPos.z;
		double[] clamped = WaypointRenderPlanner.clampToCamera(dx, dy, dz, CLAMP_DISTANCE);
		float clampScale = (float) clamped[3];

		poseStack.pushPose();
		poseStack.translate(clamped[0], clamped[1], clamped[2]);
		poseStack.scale(clampScale, clampScale, clampScale);

		float beamHalfWidth = BEAM_HALF_WIDTH * WaypointRenderPlanner.labelScale(waypoint.distance(), BEAM_NEAR_DISTANCE);
		int beamColor = WaypointLogic.withAlpha(waypoint.colorRgb(), BEAM_ALPHA);
		collector.submitCustomGeometry(
			poseStack,
			RenderTypes.debugQuads(),
			(pose, consumer) -> beam(pose, consumer, beamHalfWidth, BEAM_HEIGHT, beamColor)
		);

		float labelScale = WaypointRenderPlanner.labelScale(waypoint.distance(), LABEL_NEAR_DISTANCE);
		poseStack.translate(0.0F, LABEL_HEIGHT, 0.0F);
		poseStack.scale(labelScale, labelScale, labelScale);
		collector.submitNameTag(poseStack, Vec3.ZERO, 0, label(waypoint), false, FULL_BRIGHT, camera);

		poseStack.popPose();
	}

	static Component label(WaypointRenderPlanner.Planned<Component> waypoint) {
		String distance = Integer.toString(waypoint.displayDistance());
		if (waypoint.label() == null) {
			return Component.translatableWithFallback("minimapmod.waypoint.distance", "%s m", distance);
		}
		Component name = waypoint.label().copy().withColor(WaypointLogic.readableTextColor(waypoint.colorRgb()));
		return Component.translatableWithFallback("minimapmod.waypoint.label", "%s (%s m)", name, distance);
	}

	private static void beam(PoseStack.Pose pose, VertexConsumer consumer, float halfWidth, float height, int argb) {
		float x0 = -halfWidth;
		float x1 = halfWidth;
		float z0 = -halfWidth;
		float z1 = halfWidth;
		float y0 = 0.0F;
		float y1 = height;
		// north
		quad(pose, consumer, argb, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
		// south
		quad(pose, consumer, argb, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
		// west
		quad(pose, consumer, argb, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
		// east
		quad(pose, consumer, argb, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
	}

	private static void quad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		int argb,
		float ax, float ay, float az,
		float bx, float by, float bz,
		float cx, float cy, float cz,
		float dx, float dy, float dz
	) {
		consumer.addVertex(pose, ax, ay, az).setColor(argb);
		consumer.addVertex(pose, bx, by, bz).setColor(argb);
		consumer.addVertex(pose, cx, cy, cz).setColor(argb);
		consumer.addVertex(pose, dx, dy, dz).setColor(argb);
	}

	/** D41: death locations written on the carried maps, once per death, in their own color. */
	private static void addDeathCandidates(Inventory inventory, List<WaypointRenderPlanner.Candidate<Component>> out) {
		Set<java.util.UUID> seen = new java.util.HashSet<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			for (ModComponents.DeathMarker marker : MapStateQuery.deathMarkers(inventory.getItem(slot))) {
				if (seen.add(marker.deathId())) {
					out.add(new WaypointRenderPlanner.Candidate<>(marker.dimension(), marker.x(), marker.y(), marker.z(),
						DEATH_COLOR, Component.translatable("minimapmod.death.marker_name", marker.ownerName())));
				}
			}
		}
	}

	private static Set<Integer> carriedMapIds(Inventory inventory) {
		Set<Integer> ids = new HashSet<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || !stack.is(Items.FILLED_MAP) || MapStateQuery.isHistorical(stack)) {
				continue;
			}
			MapId id = stack.get(DataComponents.MAP_ID);
			if (id != null) {
				ids.add(id.id());
			}
		}
		return ids;
	}
}
