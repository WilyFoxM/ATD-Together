package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.GriffinCue;
import java.util.*;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.material.PushReaction;

final class GriffinShrine {
    private GriffinShrine() {}

    static final Set<Block> blocks = new LinkedHashSet<>();
    static Block star, eye;
    private static AttachmentType<List<BlockPos>> locations;
    private static final Set<BlockPos> loaded = new HashSet<>();

    static void register() {
        locations =
                AttachmentRegistry.<List<BlockPos>>builder()
                        .persistent(BlockPos.CODEC.listOf())
                        .buildAndRegister(AchieveToDoMod.getIdentifier("griffin_posts"));
        for (String id :
                List.of(
                        "stone",
                        "andesite",
                        "diorite",
                        "chiseled_stone_bricks",
                        "stone_bricks",
                        "spruce_planks")) block(id, Blocks.STONE, Block::new);
        for (String id : List.of("stone_stairs", "diorite_stairs"))
            block(
                    id,
                    Blocks.STONE_STAIRS,
                    p -> new StairBlock(Blocks.STONE.defaultBlockState(), p));
        for (String id : List.of("stone_slab", "diorite_slab"))
            block(id, Blocks.STONE_SLAB, SlabBlock::new);
        for (String id : List.of("stone_brick_wall", "andesite_wall", "deepslate_tile_wall")) {
            var wall = block(id, Blocks.STONE_BRICK_WALL, WallBlock::new);
            if (id.equals("deepslate_tile_wall")) eye = wall;
        }
        block("ladder", Blocks.LADDER, LadderBlock::new);
        block("birch_door", Blocks.BIRCH_DOOR, p -> new DoorBlock(BlockSetType.BIRCH, p));
        block(
                "spruce_trapdoor",
                Blocks.SPRUCE_TRAPDOOR,
                p -> new TrapDoorBlock(BlockSetType.SPRUCE, p));
        star = block("star", Blocks.OCHRE_FROGLIGHT, Block::new);
    }

    private static Block block(
            String id, Block source, Function<BlockBehaviour.Properties, Block> factory) {
        var key =
                ResourceKey.create(Registries.BLOCK, AchieveToDoMod.getIdentifier("griffin_" + id));
        var settings =
                BlockBehaviour.Properties.ofFullCopy(source)
                        .strength(1.5f, 3600000f)
                        .noLootTable()
                        .pushReaction(PushReaction.IMMOVEABLE);
        var block = Blocks.register(key, factory, settings);
        blocks.add(block);
        return block;
    }

    static void track(ServerLevel level, BlockPos post) {
        loaded.add(post);
        remember(level, post);
    }

    static boolean valid(ServerLevel level, BlockPos post) {
        return level.getWorldBorder().isWithinBounds(post)
                && (!level.isLoaded(post) || level.getBlockState(post).is(star));
    }

    static void remember(ServerLevel level, BlockPos post) {
        var known = level.getAttachedOrElse(locations, List.of());
        if (known.contains(post)) return;
        var updated = new ArrayList<>(known);
        updated.add(post);
        level.setAttached(locations, List.copyOf(updated));
    }

    static void unload(ChunkPos chunk) {
        loaded.removeIf(pos -> ChunkPos.containing(pos).equals(chunk));
    }

    static void clear() {
        loaded.clear();
        GriffinWatch.clear();
    }

    // Consult the world's known posts without loading distant chunks on a player interaction.
    static BlockPos nearest(ServerLevel level, BlockPos from) {
        BlockPos result = null;
        double best = Double.POSITIVE_INFINITY;
        for (var post : level.getAttachedOrElse(locations, List.of())) {
            if (!valid(level, post)) continue;
            double distance = Math.hypot(post.getX() - from.getX(), post.getZ() - from.getZ());
            if (distance >= 1 && distance < best) {
                best = distance;
                result = post;
            }
        }
        return result;
    }

    static void tick(ServerLevel level) {
        GriffinWatch.tick(level, loaded);
    }

    static BlockPos nearbyPost(ServerLevel level, BlockPos origin, double radius) {
        return loaded.stream()
                .filter(
                        p ->
                                p.closerThan(origin, radius)
                                        && level.isLoaded(p)
                                        && level.getBlockState(p).is(star))
                .min(Comparator.comparingDouble(p -> p.distSqr(origin)))
                .orElse(null);
    }

    static int preview(ServerPlayer player) {
        return GriffinWatch.preview(player, loaded, GriffinCue.PREVIEW);
    }

    static int starPreview(ServerPlayer player, boolean menu) {
        return GriffinWatch.preview(player, loaded, menu ? GriffinCue.OFFERING : GriffinCue.STAR);
    }

    static void discover(ServerPlayer player) {
        if (player.level().dimension() != Level.OVERWORLD || player.isSpectator()) return;
        for (var post : loaded)
            if (post.closerToCenterThan(player.position(), 44)
                    && player.level().getBlockState(post).is(star)) {
                AngelShrine.award(player, "griffin");
                return;
            }
    }
}
