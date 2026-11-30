package io.github.iakee.minimapmod.waypoint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.MinimapMod;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class BannerWaypointIndexSavedData extends SavedData {
	private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
		BannerPosKey.CODEC.fieldOf("banner").forGetter(Entry::banner),
		Codec.INT.listOf().fieldOf("map_ids").forGetter(Entry::mapIds)
	).apply(instance, Entry::new));

	public static final Codec<BannerWaypointIndexSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		ENTRY_CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(BannerWaypointIndexSavedData::toEntries)
	).apply(instance, BannerWaypointIndexSavedData::fromEntryList));

	public static final SavedDataType<BannerWaypointIndexSavedData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "banner_waypoints"),
		BannerWaypointIndexSavedData::new,
		CODEC,
		DataFixTypes.SAVED_DATA_MAP_INDEX
	);

	private final BannerWaypointIndex index;

	public BannerWaypointIndexSavedData() {
		this(new BannerWaypointIndex());
	}

	private BannerWaypointIndexSavedData(BannerWaypointIndex index) {
		this.index = index;
	}

	public static BannerWaypointIndexSavedData get(ServerLevel level) {
		MinecraftServer server = level.getServer();
		ServerLevel storageLevel = server != null ? server.overworld() : level;
		return storageLevel.getDataStorage().computeIfAbsent(TYPE);
	}

	public boolean add(BannerPosKey pos, int mapId) {
		boolean changed = this.index.add(pos, mapId);
		if (changed) {
			setDirty();
		}
		return changed;
	}

	public boolean remove(BannerPosKey pos, int mapId) {
		boolean changed = this.index.remove(pos, mapId);
		if (changed) {
			setDirty();
		}
		return changed;
	}

	public Set<Integer> removeBanner(BannerPosKey pos) {
		Set<Integer> removed = this.index.removeBanner(pos);
		if (!removed.isEmpty()) {
			setDirty();
		}
		return removed;
	}

	public Set<Integer> getMapsForBanner(BannerPosKey pos) {
		return this.index.getMapsForBanner(pos);
	}

	public Set<BannerPosKey> getBannersForMap(int mapId) {
		return this.index.getBannersForMap(mapId);
	}

	public boolean syncMapBanners(int mapId, Collection<BannerPosKey> currentBanners) {
		boolean changed = this.index.syncMapBanners(mapId, currentBanners);
		if (changed) {
			setDirty();
		}
		return changed;
	}

	public BannerWaypointIndex index() {
		return this.index;
	}

	private List<Entry> toEntries() {
		Map<BannerPosKey, Set<Integer>> snapshot = this.index.snapshot();
		List<Entry> list = new ArrayList<>(snapshot.size());
		for (Map.Entry<BannerPosKey, Set<Integer>> entry : snapshot.entrySet()) {
			if (!entry.getValue().isEmpty()) {
				list.add(new Entry(entry.getKey(), List.copyOf(entry.getValue())));
			}
		}
		return list;
	}

	private static BannerWaypointIndexSavedData fromEntryList(List<Entry> entries) {
		Map<BannerPosKey, List<Integer>> map = new LinkedHashMap<>();
		if (entries != null) {
			for (Entry entry : entries) {
				if (entry != null && entry.banner() != null && entry.mapIds() != null) {
					map.put(entry.banner(), entry.mapIds());
				}
			}
		}
		return new BannerWaypointIndexSavedData(BannerWaypointIndex.fromEntries(map));
	}

	private record Entry(BannerPosKey banner, List<Integer> mapIds) {
	}
}
