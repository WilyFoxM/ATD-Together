package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;

/** Stage the admin placement over ticks. Validate the occupied cells before touching the world. */
final class ShrinePlacement {
    enum Kind {
        ANGEL("angel", "Ангел", "Алтарь", new BlockPos(54, 1, 58), 25),
        EAGLE("eagle", "Орёл", "Постамент", new BlockPos(8, 1, 14), 8),
        GRIFFIN("griffin", "Грифон", "Постамент Грифона", new BlockPos(10, 1, 25), 14);
        final String id, title, label;
        final BlockPos offset;
        final int depth;

        Kind(String id, String title, String label, BlockPos offset, int depth) {
            this.id = id;
            this.title = title;
            this.label = label;
            this.offset = offset;
            this.depth = depth;
        }
    }

    private final Kind kind;
    private static ShrinePlacement pending;
    private final ServerLevel level;
    private final CommandSourceStack source;
    private final List<StructureTemplate.StructureBlockInfo> blocks = new ArrayList<>();
    private final BlockPos altar;
    private final net.minecraft.world.level.levelgen.structure.BoundingBox bounds;
    private int cursor;
    private boolean placing;

    private ShrinePlacement(
            CommandSourceStack source,
            BlockPos altar,
            Rotation rotation,
            StructureTemplate template,
            Kind kind) {
        this.kind = kind;
        this.source = source;
        this.level = source.getLevel();
        this.altar = altar;
        var settings =
                new StructurePlaceSettings()
                        .setRotation(rotation)
                        .setKnownShape(true)
                        .setIgnoreEntities(true);
        var origin = altar.subtract(kind.offset.rotate(rotation));
        bounds = template.getBoundingBox(settings, origin);
        var materials =
                switch (kind) {
                    case ANGEL -> AngelBlocks.stones;
                    case EAGLE -> AngelBlocks.eagle;
                    case GRIFFIN -> GriffinShrine.blocks;
                };
        for (var block : materials) blocks.addAll(template.filterBlocks(origin, settings, block));
        blocks.sort(
                Comparator.comparingLong(
                        info -> ChunkPos.pack(info.pos().getX() >> 4, info.pos().getZ() >> 4)));
    }

    static int spawn(CommandSourceStack source, Kind kind) {
        var level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD)
            return fail(source, "Статуи доступны только в Верхнем мире.");
        if (pending != null) return fail(source, "Уже идёт установка статуи.");
        var template =
                level.getStructureTemplateManager()
                        .get(AchieveToDoMod.getIdentifier(kind.id))
                        .orElse(null);
        if (template == null)
            return fail(
                    source,
                    "Не найден шаблон achievetodo:"
                            + kind.id
                            + ". Установите набор структур ивента.");
        var direction =
                source.getPlayer() == null ? Direction.NORTH : source.getPlayer().getDirection();
        var rotation =
                switch (direction) {
                    case SOUTH -> Rotation.CLOCKWISE_180;
                    case EAST -> Rotation.CLOCKWISE_90;
                    case WEST -> Rotation.COUNTERCLOCKWISE_90;
                    default -> Rotation.NONE;
                };
        var front = BlockPos.containing(source.getPosition()).relative(direction, 18);
        var center = front.relative(direction, kind.depth);
        int y =
                Math.max(
                        level.getHeight(
                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                front.getX(),
                                front.getZ()),
                        level.getHeight(
                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                center.getX(),
                                center.getZ()));
        if (y + template.getSize().getY() - 1 > level.getMaxY() || y <= level.getMinY())
            return fail(source, "Недостаточно места по высоте. Выберите равнину.");
        var job =
                new ShrinePlacement(
                        source,
                        new BlockPos(front.getX(), y + 1, front.getZ()),
                        rotation,
                        template,
                        kind);
        var marker =
                switch (kind) {
                    case ANGEL -> AngelBlocks.altar;
                    case EAGLE -> AngelBlocks.wind;
                    case GRIFFIN -> GriffinShrine.star;
                };
        if (job.blocks.isEmpty()
                || job.blocks.stream()
                        .noneMatch(b -> b.pos().equals(job.altar) && b.state().is(marker)))
            return fail(source, "В шаблоне отсутствует точка взаимодействия.");
        pending = job;
        source.sendSuccess(
                () -> Component.literal("Проверка площадки · " + job.blocks.size() + " блоков"),
                false);
        return 1;
    }

    private static int fail(CommandSourceStack s, String text) {
        s.sendFailure(Component.literal(text));
        return 0;
    }

    static void clear() {
        pending = null;
    }

    static void tick() {
        if (pending == null) return;
        try {
            pending.advance();
        } catch (RuntimeException e) {
            Together.LOGGER.error("Cannot place shrine", e);
            fail(pending.source, "Ошибка установки статуи. Проверьте журнал сервера.");
            pending = null;
        }
    }

    private void advance() {
        long until = System.nanoTime() + 4000000L;
        int end = Math.min(cursor + 1024, blocks.size());
        while (cursor < end) {
            var info = blocks.get(cursor++);
            var pos = info.pos();
            if (!level.getWorldBorder().isWithinBounds(pos)) {
                fail(source, "Площадка выходит за границу мира.");
                pending = null;
                return;
            }
            var state = level.getBlockState(pos);
            if (!state.isAir()
                    && (!state.canBeReplaced()
                            || state.hasBlockEntity()
                            || !state.getFluidState().isEmpty())) {
                fail(
                        source,
                        "Место занято на "
                                + pos.toShortString()
                                + ". Выберите ровную открытую площадку.");
                pending = null;
                return;
            }
            if (placing) {
                level.setBlock(pos, info.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                AngelShrine.track(level, pos, info.state());
            }
            if (System.nanoTime() >= until) return;
        }
        if (cursor != blocks.size()) return;
        if (!placing) {
            placing = true;
            cursor = 0;
            return;
        }
        ShrineSpawns.placed(level, bounds);
        source.sendSuccess(
                () ->
                        Palette.accent(
                                kind.title
                                        + " установлен. "
                                        + kind.label
                                        + " · "
                                        + altar.toShortString()),
                true);
        pending = null;
    }
}
