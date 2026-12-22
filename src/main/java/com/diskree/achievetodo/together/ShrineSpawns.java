package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;

/** Server-thread only. Use actual rotated pieces, not the larger terrain blending box. */
public final class ShrineSpawns {
    private static final AttachmentType<List<BoundingBox>> PLACED =
            AttachmentRegistry.<List<BoundingBox>>builder()
                    .persistent(BoundingBox.CODEC.listOf())
                    .buildAndRegister(AchieveToDoMod.getIdentifier("placed_shrines"));
    private static final Long2ObjectOpenHashMap<List<BoundingBox>> zones =
            new Long2ObjectOpenHashMap<>();
    private static final Map<BlockPos, ShrinePlacement.Kind> legacy = new HashMap<>();

    private record Origin(Structure structure, long key) {}

    private static final Set<Origin> resolved = new HashSet<>();
    private static boolean initialized;

    private static final Set<BoundingBox> newlyIndexed = new HashSet<>();
    private static final Set<Entity> pendingRemoval = new HashSet<>();

    static void init() {
        // Entity storage is loaded separately from terrain. Never mutate the entity
        // manager inside its tracking callback.
        ServerEntityEvents.ENTITY_LOAD.register(
                (entity, level) -> {
                    if (blocked(level, entity.getType(), entity.blockPosition()))
                        pendingRemoval.add(entity);
                });
        ServerTickEvents.END_SERVER_TICK.register(server -> clean(server.overworld()));
    }

    private static void clean(ServerLevel level) {
        // The inverse ordering also occurs with old command placements: their bounds
        // may only become known after the orientation markers finish loading.
        if (!newlyIndexed.isEmpty()) {
            for (var area : newlyIndexed) {
                pendingRemoval.addAll(
                        level.getEntities(
                                (Entity) null,
                                AABB.of(area),
                                e ->
                                        e.getType().getCategory() == MobCategory.MONSTER
                                                && area.isInside(e.blockPosition())));
            }
            newlyIndexed.clear();
        }
        if (pendingRemoval.isEmpty()) return;
        var batch = List.copyOf(pendingRemoval);
        pendingRemoval.clear();
        for (var entity : batch) {
            if (!entity.isRemoved()
                    && entity.level() == level
                    && blocked(level, entity.getType(), entity.blockPosition())) entity.discard();
        }
    }

    static void clear() {
        newlyIndexed.clear();
        pendingRemoval.clear();
        zones.clear();
        resolved.clear();
        legacy.clear();
        initialized = false;
    }

    private static void index(BoundingBox box) {
        // Allow for sloping foundations, the top surface and a short apron around the plinth.
        var area = box.inflatedBy(4, 3, 4);
        newlyIndexed.add(area);
        for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++)
            for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
                var list = zones.computeIfAbsent(ChunkPos.pack(x, z), k -> new ArrayList<>());
                if (!list.contains(area)) list.add(area);
            }
    }

    static void placed(ServerLevel level, BoundingBox box) {
        var old = level.getAttachedOrElse(PLACED, List.of());
        if (old.contains(box)) return;
        var updated = new ArrayList<>(old);
        updated.add(box);
        level.setAttached(PLACED, List.copyOf(updated));
        index(box);
    }

    private static boolean shrine(ServerLevel level, Structure structure) {
        var key = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
        if (key == null) return false;
        for (var kind : ShrinePlacement.Kind.values())
            if (key.equals(AchieveToDoMod.getIdentifier(kind.id))) return true;
        return false;
    }

    static void load(ServerLevel level, LevelChunk chunk) {
        if (!initialized) {
            level.getAttachedOrElse(PLACED, List.of()).forEach(ShrineSpawns::index);
            initialized = true;
        }
        // A wing can load without the origin chunk. Resolve its references once, outside
        // the spawn loop. Only the structure starts are needed, never the full terrain.
        for (var entry : chunk.getAllReferences().entrySet()) {
            var structure = entry.getKey();
            if (entry.getValue().isEmpty() || !shrine(level, structure)) continue;
            for (long key : entry.getValue()) {
                var origin = new Origin(structure, key);
                if (!resolved.add(origin)) continue;
                var cp = ChunkPos.unpack(key);
                var source =
                        key == chunk.getPos().pack()
                                ? chunk
                                : level.getChunk(
                                        cp.x(),
                                        cp.z(),
                                        net.minecraft.world.level.chunk.status.ChunkStatus
                                                .STRUCTURE_STARTS,
                                        false);
                var start = source == null ? null : source.getStartForStructure(structure);
                if (start == null || !start.isValid()) {
                    resolved.remove(origin);
                    continue;
                }
                for (var piece : start.getPieces()) index(piece.getBoundingBox());
            }
        }
    }

    private static boolean inside(BlockPos pos) {
        var list = zones.get(ChunkPos.pack(pos));
        if (list != null) for (var box : list) if (box.isInside(pos)) return true;
        return false;
    }

    public static boolean blocked(ServerLevel level, EntityType<?> type, BlockPos pos) {
        return level.dimension() == Level.OVERWORLD
                && type.getCategory() == MobCategory.MONSTER
                && inside(pos);
    }

    // Older command placements have no structure start. Recover their rotation once
    // both the pedestal and its orientation markers are loaded.
    static void marker(BlockPos post, ShrinePlacement.Kind kind) {
        if (!inside(post)) legacy.put(post.immutable(), kind);
    }

    static void recover(ServerLevel level, Set<BlockPos> eyes) {
        if (legacy.isEmpty()) return;
        legacy.entrySet()
                .removeIf(
                        entry -> {
                            var post = entry.getKey();
                            if (inside(post) || !level.isLoaded(post)) return true;
                            var kind = entry.getValue();
                            int yaw =
                                    switch (kind) {
                                        case ANGEL -> AngelWatch.orientation(post, eyes);
                                        case EAGLE -> EagleShrine.rotation(level, post);
                                        case GRIFFIN -> GriffinWatch.orientation(level, post);
                                    };
                            if (yaw < 0) return false;
                            var turn =
                                    switch (yaw) {
                                        case 1 -> Rotation.COUNTERCLOCKWISE_90;
                                        case 2 -> Rotation.CLOCKWISE_180;
                                        case 3 -> Rotation.CLOCKWISE_90;
                                        default -> Rotation.NONE;
                                    };
                            var origin = post.subtract(kind.offset.rotate(turn));
                            level.getStructureTemplateManager()
                                    .get(AchieveToDoMod.getIdentifier(kind.id))
                                    .ifPresent(
                                            template ->
                                                    placed(
                                                            level,
                                                            template.getBoundingBox(
                                                                    new StructurePlaceSettings()
                                                                            .setRotation(turn),
                                                                    origin)));
                            return true;
                        });
    }
}
