package io.github.iakee.minimapmod.death;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.MinimapMod;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** E10.4: death points of the world, saved as {@code data/minimapmod/minimapmod_death_points.dat}. */
public final class DeathPointsSavedData extends SavedData {
	public static final Codec<DeathPointsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		DeathPoint.CODEC.listOf().optionalFieldOf("points", List.of()).forGetter(data -> List.copyOf(data.index.all()))
	).apply(instance, DeathPointsSavedData::new));

	public static final SavedDataType<DeathPointsSavedData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "minimapmod_death_points"),
		DeathPointsSavedData::new,
		CODEC,
		DataFixTypes.SAVED_DATA_MAP_INDEX
	);

	private final DeathPointIndex index = new DeathPointIndex();

	public DeathPointsSavedData() {
	}

	private DeathPointsSavedData(List<DeathPoint> points) {
		points.forEach(index::add);
	}

	public static DeathPointsSavedData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	/** The index; callers that change it must call {@link #setDirty()}. */
	public DeathPointIndex index() {
		return index;
	}
}
