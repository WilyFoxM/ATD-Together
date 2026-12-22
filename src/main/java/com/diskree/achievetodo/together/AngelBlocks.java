package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

final class AngelBlocks {
    private AngelBlocks() {}

    static final Set<Block> stones = new LinkedHashSet<>();
    static Block altar, eye, wind, guide;
    static final Set<Block> eagle = new LinkedHashSet<>();

    static void register() {
        for (String name :
                List.of(
                        "smooth_stone",
                        "cracked_stone_bricks",
                        "polished_diorite",
                        "diorite",
                        "polished_andesite",
                        "stone_bricks",
                        "gold",
                        "quartz")) stone(name, 16, 0);
        stone("ochre_froglight", 16, 15);
        stone("dark_oak_leaves", 16, 0);
        stone("end_rod", 4, 14);
        stone("rod_down", 4, 14);
        stone("diorite_wall", 8, 0);
        eye = stone("eye", 16, 0);
        altar = stone("altar", 16, 15);
        for (String name :
                List.of(
                        "slate",
                        "stone",
                        "edge",
                        "black",
                        "slab",
                        "cobslab",
                        "tip",
                        "slab_top",
                        "cobslab_top",
                        "carpet")) eagle.add(registerStone("eagle_" + name, 16, 0));
        eagle.add(registerStone("eagle_eye", 6, 8));
        for (String kind : List.of("wall", "rib", "tilewall", "hook")) {
            var id =
                    ResourceKey.create(
                            Registries.BLOCK, AchieveToDoMod.getIdentifier("eagle_" + kind));
            var settings =
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILE_WALL)
                            .strength(1.5f, 3600000f)
                            .noLootTable()
                            .pushReaction(PushReaction.IMMOVEABLE);
            eagle.add(Blocks.register(id, WallBlock::new, settings));
        }
        for (String kind : List.of("stairs", "cobstairs", "tilestairs")) {
            var id =
                    ResourceKey.create(
                            Registries.BLOCK, AchieveToDoMod.getIdentifier("eagle_" + kind));
            var settings =
                    BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_TILE_STAIRS)
                            .strength(1.5f, 3600000f)
                            .noLootTable()
                            .pushReaction(PushReaction.IMMOVEABLE);
            eagle.add(
                    Blocks.register(
                            id,
                            p -> new StairBlock(Blocks.DEEPSLATE_TILES.defaultBlockState(), p),
                            settings));
        }
        var hopperId =
                ResourceKey.create(Registries.BLOCK, AchieveToDoMod.getIdentifier("eagle_hopper"));
        eagle.add(
                Blocks.register(
                        hopperId,
                        DecorativeHopper::new,
                        BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                                .noOcclusion()
                                .strength(1.5f, 3600000f)
                                .noLootTable()
                                .pushReaction(PushReaction.IMMOVEABLE)));
        wind = registerStone("eagle_wind", 16, 15);
        guide = registerStone("eagle_guide", 16, 0);
        eagle.add(wind);
        eagle.add(guide);
    }

    private static Block stone(String name, int width, int light) {
        var block = registerStone("angel_" + name, width, light);
        stones.add(block);
        return block;
    }

    private static Block registerStone(String id, int width, int light) {
        var key = ResourceKey.create(Registries.BLOCK, AchieveToDoMod.getIdentifier(id));
        var props =
                BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                        .strength(1.5f, 3600000f)
                        .noLootTable()
                        .pushReaction(PushReaction.IMMOVEABLE)
                        .lightLevel(state -> light);
        VoxelShape shape =
                switch (id) {
                    case "eagle_slab", "eagle_tip", "eagle_cobslab" -> Block.column(16, 0, 8);

                    case "eagle_slab_top", "eagle_cobslab_top" -> Block.column(16, 8, 16);
                    case "eagle_carpet" -> Block.column(16, 0, 1);
                    case "eagle_eye" -> Block.column(6, 0, 9);
                    default -> width == 16 ? Shapes.block() : Block.column(width, 0, 16);
                };
        if (shape != Shapes.block() || id.equals("angel_dark_oak_leaves")) props.noOcclusion();
        var block =
                Blocks.register(
                        key,
                        p ->
                                new Block(p) {
                                    @Override
                                    protected VoxelShape getShape(
                                            BlockState state,
                                            BlockGetter level,
                                            BlockPos pos,
                                            CollisionContext ctx) {
                                        return shape;
                                    }
                                },
                        props);
        return block;
    }

    // The beak and talons use the hopper silhouette without an inventory or ticker.
    private static final class DecorativeHopper extends Block {
        DecorativeHopper(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(
                    defaultBlockState()
                            .setValue(HopperBlock.FACING, net.minecraft.core.Direction.DOWN));
        }

        @Override
        protected void createBlockStateDefinition(
                StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HopperBlock.FACING);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(
                    HopperBlock.FACING, rotation.rotate(state.getValue(HopperBlock.FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.setValue(
                    HopperBlock.FACING, mirror.mirror(state.getValue(HopperBlock.FACING)));
        }

        @Override
        protected VoxelShape getShape(
                BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return Blocks.HOPPER
                    .defaultBlockState()
                    .setValue(HopperBlock.FACING, state.getValue(HopperBlock.FACING))
                    .getShape(level, pos, ctx);
        }
    }
}
