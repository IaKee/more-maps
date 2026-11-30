package io.github.iakee.minimapmod.waypoint;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class BannerWaypointIndex {
	private final Map<BannerPosKey, Set<Integer>> bannerToMaps = new LinkedHashMap<>();
	private final Map<Integer, Set<BannerPosKey>> mapToBanners = new LinkedHashMap<>();

	public BannerWaypointIndex() {
	}

	public static BannerWaypointIndex fromEntries(Map<BannerPosKey, ? extends Collection<Integer>> entries) {
		BannerWaypointIndex index = new BannerWaypointIndex();
		if (entries != null) {
			for (Map.Entry<BannerPosKey, ? extends Collection<Integer>> entry : entries.entrySet()) {
				BannerPosKey pos = entry.getKey();
				Collection<Integer> mapIds = entry.getValue();
				if (pos == null || mapIds == null) {
					continue;
				}
				for (Integer mapId : mapIds) {
					if (mapId != null) {
						index.add(pos, mapId);
					}
				}
			}
		}
		return index;
	}

	public boolean add(BannerPosKey pos, int mapId) {
		Objects.requireNonNull(pos, "pos");
		Set<Integer> maps = this.bannerToMaps.computeIfAbsent(pos, ignored -> new LinkedHashSet<>());
		boolean changed = maps.add(mapId);
		this.mapToBanners.computeIfAbsent(mapId, ignored -> new LinkedHashSet<>()).add(pos);
		return changed;
	}

	public boolean remove(BannerPosKey pos, int mapId) {
		Objects.requireNonNull(pos, "pos");
		Set<Integer> maps = this.bannerToMaps.get(pos);
		boolean changed = false;
		if (maps != null) {
			changed = maps.remove(mapId);
			if (maps.isEmpty()) {
				this.bannerToMaps.remove(pos);
			}
		}
		Set<BannerPosKey> banners = this.mapToBanners.get(mapId);
		if (banners != null) {
			banners.remove(pos);
			if (banners.isEmpty()) {
				this.mapToBanners.remove(mapId);
			}
		}
		return changed;
	}

	public Set<Integer> removeBanner(BannerPosKey pos) {
		Objects.requireNonNull(pos, "pos");
		Set<Integer> removedMaps = this.bannerToMaps.remove(pos);
		if (removedMaps == null || removedMaps.isEmpty()) {
			return Set.of();
		}
		for (Integer mapId : removedMaps) {
			Set<BannerPosKey> banners = this.mapToBanners.get(mapId);
			if (banners != null) {
				banners.remove(pos);
				if (banners.isEmpty()) {
					this.mapToBanners.remove(mapId);
				}
			}
		}
		return Collections.unmodifiableSet(new LinkedHashSet<>(removedMaps));
	}

	public Set<Integer> getMapsForBanner(BannerPosKey pos) {
		Objects.requireNonNull(pos, "pos");
		Set<Integer> maps = this.bannerToMaps.get(pos);
		if (maps == null || maps.isEmpty()) {
			return Set.of();
		}
		return Collections.unmodifiableSet(new LinkedHashSet<>(maps));
	}

	public Set<BannerPosKey> getBannersForMap(int mapId) {
		Set<BannerPosKey> banners = this.mapToBanners.get(mapId);
		if (banners == null || banners.isEmpty()) {
			return Set.of();
		}
		return Collections.unmodifiableSet(new LinkedHashSet<>(banners));
	}

	public boolean syncMapBanners(int mapId, Collection<BannerPosKey> currentBanners) {
		Set<BannerPosKey> desired = new LinkedHashSet<>();
		if (currentBanners != null) {
			for (BannerPosKey pos : currentBanners) {
				if (pos != null) {
					desired.add(pos);
				}
			}
		}

		Set<BannerPosKey> existing = new LinkedHashSet<>(getBannersForMap(mapId));
		boolean changed = false;

		for (BannerPosKey oldPos : existing) {
			if (!desired.contains(oldPos)) {
				changed |= remove(oldPos, mapId);
			}
		}
		for (BannerPosKey newPos : desired) {
			if (!existing.contains(newPos)) {
				changed |= add(newPos, mapId);
			}
		}
		return changed;
	}

	public Map<BannerPosKey, Set<Integer>> snapshot() {
		Map<BannerPosKey, Set<Integer>> copy = new LinkedHashMap<>();
		for (Map.Entry<BannerPosKey, Set<Integer>> entry : this.bannerToMaps.entrySet()) {
			if (!entry.getValue().isEmpty()) {
				copy.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(entry.getValue())));
			}
		}
		return Collections.unmodifiableMap(copy);
	}

	public int size() {
		return this.bannerToMaps.size();
	}

	public boolean isEmpty() {
		return this.bannerToMaps.isEmpty();
	}
}
