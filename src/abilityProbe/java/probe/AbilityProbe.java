package probe;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.ability.DimensionType;
import com.diskree.achievetodo.ability.DimensionalBlockBox;
import com.diskree.achievetodo.ability.generation.AbilityAdvancementsGenerator;
import com.diskree.achievetodo.server.AchieveToDoServer;
import com.diskree.achievetodo.server.Constants.Progression;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// Only loaded in the disposable duo world. Runs synchronously on the server thread.
public final class AbilityProbe implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        ProgressionProbe.register();
        TickProbe.register();
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) ->
                        dispatcher.register(
                                Commands.literal("atdprobe")
                                        .requires(source -> source.getEntity() == null)
                                        .executes(
                                                context -> {
                                                    var player =
                                                            context
                                                                    .getSource()
                                                                    .getServer()
                                                                    .getPlayerList()
                                                                    .getPlayers()
                                                                    .stream()
                                                                    .filter(
                                                                            p ->
                                                                                    p.getScoreboardName()
                                                                                            .equals(
                                                                                                    "FoxBeta"))
                                                                    .findFirst()
                                                                    .orElseThrow();
                                                    try {
                                                        runChecks(player);
                                                    } catch (ReflectiveOperationException e) {
                                                        throw new IllegalStateException(e);
                                                    }
                                                    return 1;
                                                })));
    }

    private static void runChecks(ServerPlayer player) throws ReflectiveOperationException {
        var server = AchieveToDoMod.getServer();
        var field = AchieveToDoServer.class.getDeclaredField("abilitiesConfiguration");
        field.setAccessible(true);
        var original = field.get(server);
        var config = new EnumMap<AbilityType, Integer>(AbilityType.class);
        for (var ability : AbilityType.values()) {
            config.put(ability, 100000);
        }
        field.set(server, config);
        int hidden = 0;
        int landmarks = 0;
        try {
            for (var ability : AbilityType.values()) {
                var id = AbilityAdvancementsGenerator.buildAdvancementId(ability);
                var holder = player.level().getServer().getAdvancements().get(id);
                var criterion =
                        player.getAdvancements()
                                .getOrStartProgress(holder)
                                .getCriterion(AbilityAdvancementsGenerator.DEMYSTIFIED_CRITERION);
                boolean known = criterion.isDone();
                if (!known) hidden++;
                if (!AchieveToDoMod.isAbilityLocked(player, ability, true)
                        || criterion.isDone() != known) {
                    throw new AssertionError("Silent check failed for " + ability);
                }
                if (!AchieveToDoMod.isAbilityLocked(player, ability) || !criterion.isDone()) {
                    throw new AssertionError("Progress lock failed for " + ability);
                }
                config.put(ability, Progression.PERMANENTLY_LOCKED_FLAG);
                if (!AchieveToDoMod.isAbilityLocked(player, ability)) {
                    throw new AssertionError("Permanent lock failed for " + ability);
                }
                if (ability.getLandmarkType() != null) {
                    var pos = player.blockPosition().above(200);
                    var box =
                            new DimensionalBlockBox(
                                    DimensionType.findByWorld(player.level().dimension()),
                                    new BoundingBox(pos));
                    var region = Map.of(ability.getLandmarkType(), Set.of(box));
                    server.onLandmarksLoadedStatusChanged(
                            player.level(), player.chunkPosition(), region, true);
                    try {
                        if (!AchieveToDoMod.isTargetInLockedLandmark(player, player.level(), pos)) {
                            throw new AssertionError("Landmark check failed for " + ability);
                        }
                        landmarks++;
                    } finally {
                        server.onLandmarksLoadedStatusChanged(
                                player.level(), player.chunkPosition(), region, false);
                    }
                }
                config.put(ability, Progression.INITIALLY_UNLOCKED_FLAG);
                if (AchieveToDoMod.isAbilityLocked(player, ability)) {
                    throw new AssertionError("Unlocked check failed for " + ability);
                }
                ability.getTitle().getString();
                ability.getDescription().getString();
                ability.getUnlockToastType().getToastTitle().getString();
            }
            if (hidden == 0) throw new AssertionError("No hidden abilities tested");
            System.out.println("PASS landmark checks " + landmarks);
        } finally {
            field.set(server, original);
        }
        System.out.println("PASS ability checks " + config.size() + ", initially hidden " + hidden);
    }
}
