package probe;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.ability.DimensionType;
import com.diskree.achievetodo.ability.DimensionalBlockBox;
import com.diskree.achievetodo.ability.LandmarkType;
import com.diskree.achievetodo.ability.Progressions;
import com.diskree.achievetodo.together.AdvancementSync;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// Only in the probe jar. One real criterion award per side per tick, with no rewards.
final class ProgressionProbe {
    private static final Map<AbilityType, Integer> normal = Progressions.getNormalProgression();
    private static final int max = Collections.max(normal.values());
    private static int step = -1;

    static void register() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) ->
                        dispatcher.register(
                                Commands.literal("atdsteps")
                                        .requires(s -> s.getEntity() == null)
                                        .executes(
                                                c -> {
                                                    step = 0;
                                                    return 1;
                                                })));
        ServerTickEvents.START_SERVER_TICK.register(
                server -> {
                    if (step < 0) return;
                    try {
                        tick(server);
                    } catch (Exception | AssertionError e) {
                        step = -1;
                        System.out.println("PROGRESSION: FAIL " + e);
                        e.printStackTrace();
                    }
                });
    }

    private static void tick(MinecraftServer server) throws Exception {
        var list = server.getPlayerList();
        var players =
                List.of(
                        list.getPlayerByName("FoxSolo"),
                        list.getPlayerByName("FoxAlpha"),
                        list.getPlayerByName("FoxBeta"));
        var all =
                server.getAdvancements().getAllAdvancements().stream()
                        .filter(AdvancementSync::isSynced)
                        .toList();
        if (step == 0) {
            Files.write(
                    Path.of("synced.txt"),
                    all.stream()
                            .map(h -> h.id().toString())
                            .filter(id -> !id.startsWith("blazeandcave:probe/"))
                            .sorted()
                            .toList());
            Files.write(
                    Path.of("thresholds.txt"),
                    normal.entrySet().stream()
                            .sorted(Map.Entry.comparingByValue())
                            .map(e -> e.getValue() + " " + e.getKey().name())
                            .toList());
        }
        int team = -1;
        for (var player : players) {
            int count = 0, steps = 0;
            for (var h : all) {
                if (!player.getAdvancements().getOrStartProgress(h).isDone()) continue;
                count++;
                if (h.id().getPath().startsWith("probe/step")) steps++;
            }
            if (steps != step)
                throw new AssertionError(
                        player.getScoreboardName() + " step " + step + " got " + steps);
            if (player != players.getFirst()) {
                if (team != -1 && count != team) throw new AssertionError("different team scores");
                team = count;
            }
            if (step == 0) {
                System.out.println("baseline " + player.getScoreboardName() + " " + count);
                // Check the zero state too, even if BACAP awarded points on joining.
                var atd = AchieveToDoMod.getServer();
                for (int i = 0; i < count; i++) {
                    atd.setObtainedCount(player, i);
                    verify(player, i);
                }
                atd.setObtainedCount(player, count);
            }
            verify(player, count);
            if (count == 471 || count == 505 || count == 506) checkFrame(player, count);
        }
        if (step == max) {
            System.out.println(
                    "PROGRESSION: PASS solo and team through "
                            + max
                            + " points, "
                            + normal.size()
                            + " abilities");
            step = -1;
            return;
        }
        var holder =
                Objects.requireNonNull(
                        server.getAdvancements()
                                .get(Identifier.parse("blazeandcave:probe/step" + step)));
        for (var p : List.of(players.getFirst(), players.get(1 + step % 2))) {
            if (!p.getAdvancements().award(holder, "done"))
                throw new AssertionError("award failed " + step);
        }
        step++;
    }

    // Exercise the real useOn path for an incomplete frame in a one-block stronghold fixture.
    private static void checkFrame(ServerPlayer player, int count) {
        var atd = AchieveToDoMod.getServer();
        var world = player.level();
        var pos = player.blockPosition().above(8);
        var original = world.getBlockState(pos);
        var hand = InteractionHand.MAIN_HAND;
        var held = player.getItemInHand(hand);
        var box =
                new DimensionalBlockBox(
                        DimensionType.findByWorld(world.dimension()), new BoundingBox(pos));
        var region = Map.of(LandmarkType.STRONGHOLD, Set.of(box));
        atd.onLandmarksLoadedStatusChanged(world, player.chunkPosition(), region, true);
        try {
            world.setBlockAndUpdate(pos, Blocks.END_PORTAL_FRAME.defaultBlockState());
            player.setItemInHand(hand, new ItemStack(Items.ENDER_EYE));
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            Items.ENDER_EYE.useOn(new UseOnContext(player, hand, hit));
            boolean inserted = world.getBlockState(pos).getValue(EndPortalFrameBlock.HAS_EYE);
            System.out.println(
                    "FRAME " + player.getScoreboardName() + " " + count + " inserted=" + inserted);
            if (inserted != (count >= normal.get(AbilityType.INTERACT_INSIDE_STRONGHOLD)))
                throw new AssertionError("Unexpected frame state at " + count);
        } finally {
            player.setItemInHand(hand, held);
            world.setBlockAndUpdate(pos, original);
            atd.onLandmarksLoadedStatusChanged(world, player.chunkPosition(), region, false);
        }
    }

    private static void verify(ServerPlayer player, int score) {
        for (var ability : AbilityType.values()) {
            boolean expected = score < normal.get(ability);
            if (AchieveToDoMod.isAbilityLocked(player, ability, true) != expected)
                throw new AssertionError(
                        player.getScoreboardName()
                                + " score "
                                + score
                                + " "
                                + ability
                                + " expected locked="
                                + expected);
        }
    }
}
