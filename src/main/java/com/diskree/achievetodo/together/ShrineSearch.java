package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Index actual posts, including admin placements. For unexplored terrain check one start at a time.
 */
final class ShrineSearch {
    private static final AttachmentType<List<BlockPos>> ALTARS =
            AttachmentRegistry.<List<BlockPos>>builder()
                    .persistent(BlockPos.CODEC.listOf())
                    .buildAndRegister(AchieveToDoMod.getIdentifier("angel_locations"));

    static void init() {}

    static void remember(ServerLevel level, BlockPos pos) {
        var known = level.getAttachedOrElse(ALTARS, List.of());
        if (known.contains(pos)) return;
        var copy = new ArrayList<>(known);
        copy.add(pos.immutable());
        level.setAttached(ALTARS, List.copyOf(copy));
    }

    static boolean valid(ServerLevel level, BlockPos pos) {
        return level.getWorldBorder().isWithinBounds(pos)
                && (!level.isLoaded(pos) || level.getBlockState(pos).is(AngelBlocks.altar));
    }

    static BlockPos known(ServerLevel level, BlockPos from) {
        return level.getAttachedOrElse(ALTARS, List.of()).stream()
                .filter(p -> valid(level, p))
                .min(
                        Comparator.comparingDouble(
                                p -> Math.hypot(p.getX() - from.getX(), p.getZ() - from.getZ())))
                .orElse(null);
    }

    private final Deque<ChunkPos> candidates = new ArrayDeque<>();
    private final ShrinePlacement.Kind kind;
    private Structure structure;
    private CompletableFuture<ChunkResult<ChunkAccess>> pending;
    private BlockPos result;

    ShrineSearch(ServerLevel level, BlockPos post, ShrinePlacement.Kind kind) {
        this.kind = kind;
        result =
                switch (kind) {
                    case ANGEL -> known(level, post);
                    case GRIFFIN -> GriffinShrine.nearest(level, post);
                    default -> throw new IllegalArgumentException(kind.id);
                };
        if (result != null) return;
        var id = AchieveToDoMod.getIdentifier(kind.id);
        var holder =
                level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(id).orElse(null);
        if (holder == null || level.getStructureTemplateManager().get(id).isEmpty()) return;
        structure = holder.value();
        var state = level.getChunkSource().getGeneratorState();
        var origin = ChunkPos.containing(post);
        var ordered = new ArrayList<ChunkPos>();
        for (var placement : state.getPlacementsForStructure(holder)) {
            if (!(placement instanceof RandomSpreadStructurePlacement spread)) continue;
            for (int x = -4; x <= 4; x++)
                for (int z = -4; z <= 4; z++) {
                    var c =
                            spread.getPotentialStructureChunk(
                                    state.getLevelSeed(),
                                    origin.x() + x * spread.spacing(),
                                    origin.z() + z * spread.spacing());
                    if (level.getWorldBorder().isWithinBounds(c)) ordered.add(c);
                }
        }
        ordered.sort(
                Comparator.comparingDouble(
                        c -> c.getMiddleBlockPosition(post.getY()).distSqr(post)));
        candidates.addAll(ordered);
    }

    BlockPos result() {
        return result;
    }

    boolean advance(ServerLevel level) {
        if (result != null) return true;
        if (pending != null) {
            if (!pending.isDone()) return false;
            var chunk = pending.join().orElse(null);
            pending = null;
            var start = chunk == null ? null : chunk.getStartForStructure(structure);
            if (start != null
                    && start.isValid()
                    && !start.getPieces().isEmpty()
                    && start.getPieces().getFirst() instanceof PoolElementStructurePiece piece) {
                var altar = piece.getPosition().offset(kind.offset.rotate(piece.getRotation()));
                boolean griffin = kind == ShrinePlacement.Kind.GRIFFIN;
                if (griffin ? GriffinShrine.valid(level, altar) : valid(level, altar)) {
                    if (griffin) GriffinShrine.remember(level, altar);
                    else remember(level, altar);
                    result = altar;
                    return true;
                }
            }
        }
        if (candidates.isEmpty()) return true;
        var c = candidates.removeFirst();
        var source = level.getChunkSource();
        // The server-thread overload waits synchronously. Its off-thread entry schedules
        // the request on the chunk executor and returns a future without blocking a tick.
        pending =
                CompletableFuture.supplyAsync(
                                () ->
                                        source.getChunkFuture(
                                                c.x(), c.z(), ChunkStatus.STRUCTURE_STARTS, true))
                        .thenCompose(f -> f);
        return false;
    }
}
