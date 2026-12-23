package com.diskree.achievetodo.server;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.BuildConfig;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.ability.DimensionType;
import com.diskree.achievetodo.ability.DimensionalBlockBox;
import com.diskree.achievetodo.ability.LandmarkType;
import com.diskree.achievetodo.ability.generation.AbilityAdvancementsGenerator;
import com.diskree.achievetodo.client.InternalPack;
import com.diskree.achievetodo.client.Utils;
import com.diskree.achievetodo.injection.extension.main.ChunkExtension;
import com.diskree.achievetodo.injection.extension.main.LevelInfoExtension;
import com.diskree.achievetodo.injection.extension.main.StructureStartExtension;
import com.diskree.achievetodo.networking.c2s.DemystifyAbilityPayload;
import com.diskree.achievetodo.networking.s2c.*;
import com.diskree.achievetodo.together.Together;
import com.diskree.achievetodo.tracking.TrackedScoreType;
import com.diskree.achievetodo.tracking.TrackedStatisticsDataType;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.NotNull;

public class AchieveToDoServer implements ServerModInitializer {

    private Map<AbilityType, Integer> abilitiesConfiguration;
    private final Map<UUID, Integer> obtainedAdvancementsCountByPlayers =
            new Object2IntOpenHashMap<>();

    private final LandmarkIndex landmarkIndex = new LandmarkIndex();
    private final Map<LandmarkType, Set<UUID>> playersByLockedLandmarkTypes = new HashMap<>();

    private final Map<TrackedScoreType, Map<UUID, Integer>> trackedScores = new HashMap<>();
    private final Map<TrackedStatisticsDataType, Map<UUID, Integer>> trackedStats = new HashMap<>();

    /** True only when a previously synced player crosses one or more unlock thresholds. */
    public boolean setObtainedCount(@NotNull ServerPlayer player, int obtainedCount) {
        if (isNotReady()) return false;
        boolean unlocked = false;
        UUID playerUuid = player.getUUID();
        int oldCount =
                obtainedAdvancementsCountByPlayers.getOrDefault(playerUuid, Integer.MIN_VALUE);
        if (oldCount == obtainedCount) return false;
        obtainedAdvancementsCountByPlayers.put(playerUuid, obtainedCount);
        Set<LandmarkType> unlockedLandmarkTypes = null;
        Map<LandmarkType, Set<DimensionalBlockBox>> lockedLandmarks = null;

        for (AbilityType abilityType : AbilityType.values()) {
            int requiredCount = abilitiesConfiguration.get(abilityType);
            if (requiredCount == Constants.Progression.INITIALLY_UNLOCKED_FLAG) continue;
            boolean permanent = requiredCount == Constants.Progression.PERMANENTLY_LOCKED_FLAG;
            boolean isLock;
            if (permanent) {
                if (oldCount != Integer.MIN_VALUE || abilityType.getLandmarkType() == null)
                    continue;
                isLock = true;
            } else if (obtainedCount >= requiredCount && oldCount < requiredCount) {
                isLock = false;
            } else if (oldCount == Integer.MIN_VALUE
                    || obtainedCount < requiredCount && oldCount >= requiredCount) {
                isLock = true;
            } else {
                continue;
            }
            if (!isLock && oldCount != Integer.MIN_VALUE) unlocked = true;
            if (!permanent) setAbilityLocked(player, abilityType, isLock);
            LandmarkType landmarkType = abilityType.getLandmarkType();
            if (landmarkType != null) {
                if (isLock) {
                    playersByLockedLandmarkTypes
                            .computeIfAbsent(landmarkType, k -> new HashSet<>())
                            .add(playerUuid);
                    var dimensionalBlockBoxes = landmarkIndex.snapshot(landmarkType);
                    if (!dimensionalBlockBoxes.isEmpty()) {
                        if (lockedLandmarks == null) {
                            lockedLandmarks = new HashMap<>();
                        }
                        lockedLandmarks.put(landmarkType, dimensionalBlockBoxes);
                    }
                } else {
                    Set<UUID> players = playersByLockedLandmarkTypes.get(landmarkType);
                    if (players != null && players.remove(playerUuid) && players.isEmpty()) {
                        playersByLockedLandmarkTypes.remove(landmarkType);
                    }
                    if (unlockedLandmarkTypes == null) {
                        unlockedLandmarkTypes = new HashSet<>();
                    }
                    unlockedLandmarkTypes.add(landmarkType);
                }
            }
        }
        ServerPlayNetworking.send(player, new SyncObtainedAdvancementsCountPayload(obtainedCount));
        if (unlockedLandmarkTypes != null) {
            ServerPlayNetworking.send(
                    player, new LandmarkTypesUnlockedPayload(unlockedLandmarkTypes));
        }
        if (lockedLandmarks != null) {
            ServerPlayNetworking.send(
                    player, new LandmarksLockedStatusChangedPayload(lockedLandmarks, true));
        }
        return unlocked;
    }

    public void setScore(
            @NotNull ServerPlayer player, @NotNull TrackedScoreType progressType, int progress) {
        if (progressType.isPercentage()) {
            progress =
                    Math.max(
                            0,
                            Math.min(
                                    100,
                                    (int) ((progress * 100.0) / progressType.getFinalValue())));
        }
        var progressByPlayers =
                trackedScores.computeIfAbsent(progressType, k -> new Object2IntOpenHashMap<>());
        Integer currentProgress = progressByPlayers.get(player.getUUID());
        if (currentProgress == null || !currentProgress.equals(progress)) {
            progressByPlayers.put(player.getUUID(), progress);
            ServerPlayNetworking.send(
                    player, new ScoreProgressChangedPayload(progressType, progress));
        }
    }

    public void setStat(
            @NotNull ServerPlayer player,
            @NotNull TrackedStatisticsDataType statType,
            int progress) {
        if (statType.isPercentage()) {
            progress =
                    Math.max(
                            0,
                            Math.min(100, (int) ((progress * 100.0) / statType.getFinalValue())));
        }
        var progressByPlayers =
                trackedStats.computeIfAbsent(statType, k -> new Object2IntOpenHashMap<>());
        Integer currentProgress = progressByPlayers.get(player.getUUID());
        if (currentProgress == null || !currentProgress.equals(progress)) {
            progressByPlayers.put(player.getUUID(), progress);
            ServerPlayNetworking.send(
                    player, new StatisticsDataProgressChangedPayload(statType, progress));
        }
    }

    public boolean isNotReady() {
        return abilitiesConfiguration == null;
    }

    public boolean isAbilityLocked(@NotNull ServerPlayer player, @NotNull AbilityType abilityType) {
        return isAbilityLocked(player, abilityType, false);
    }

    public boolean isAbilityLocked(
            @NotNull ServerPlayer player, @NotNull AbilityType abilityType, boolean checkOnly) {
        if (player.isCreative() || player.isSpectator()) {
            return false;
        }
        if (isNotReady()) {
            return true;
        }
        int obtainedCount =
                obtainedAdvancementsCountByPlayers.getOrDefault(
                        player.getUUID(), Integer.MIN_VALUE);
        int requiredCount = abilitiesConfiguration.get(abilityType);
        if (requiredCount == Constants.Progression.INITIALLY_UNLOCKED_FLAG
                || requiredCount != Constants.Progression.PERMANENTLY_LOCKED_FLAG
                        && obtainedCount >= requiredCount) {
            return false;
        }
        if (!checkOnly) {
            Component lockedMessageText;
            if (requiredCount == Constants.Progression.PERMANENTLY_LOCKED_FLAG) {
                lockedMessageText = abilityType.buildPermanentlyLockedMessage();
            } else {
                int leftCount = requiredCount - obtainedCount;
                lockedMessageText = abilityType.buildUnlockProgressMessage(leftCount);
            }
            player.sendOverlayMessage(lockedMessageText);
            demystifyAbility(player, abilityType);
        }
        return true;
    }

    public boolean isTargetInLockedLandmark(
            @NotNull ServerPlayer actor,
            @NotNull DimensionType targetDimensionType,
            @NotNull AABB targetBox) {
        if (actor.isCreative() || actor.isSpectator() || playersByLockedLandmarkTypes.isEmpty())
            return false;
        LandmarkType landmarkType =
                landmarkIndex.find(
                        targetDimensionType,
                        Utils.toBlockBox(targetBox),
                        actor.getUUID(),
                        playersByLockedLandmarkTypes);
        if (landmarkType == null) return false;
        AbilityType ability = AbilityType.findByLandmarkType(landmarkType);
        if (ability == null || !isAbilityLocked(actor, ability, true)) return false;
        ServerPlayNetworking.send(
                actor, new CheckTargetInLockedLandmarkPayload(targetDimensionType, targetBox));
        return true;
    }

    public void onLandmarksLoadedStatusChanged(
            @NotNull ServerLevel world,
            @NotNull ChunkPos chunkPos,
            @NotNull Map<LandmarkType, Set<DimensionalBlockBox>> landmarks,
            boolean isLoaded) {
        if (isNotReady()) {
            return;
        }
        // World generation may run on a worker. Chunk load will index the final feature list.
        if (!world.getServer().isSameThread()) return;
        Map<LandmarkType, Set<DimensionalBlockBox>> changed = new EnumMap<>(LandmarkType.class);
        for (var entry : landmarks.entrySet()) {
            LandmarkType type = entry.getKey();
            AbilityType ability = AbilityType.findByLandmarkType(type);
            if (ability == null
                    || abilitiesConfiguration.get(ability)
                            == Constants.Progression.INITIALLY_UNLOCKED_FLAG) continue;
            for (var box : entry.getValue()) {
                if (landmarkIndex.update(type, box, isLoaded)) {
                    changed.computeIfAbsent(type, k -> new HashSet<>()).add(box);
                }
            }
        }
        if (changed.isEmpty()) return;
        HashMap<UUID, Set<LandmarkType>> landmarkTypesByPlayers = new HashMap<>();
        for (LandmarkType type : changed.keySet()) {
            Set<UUID> playerUuids = playersByLockedLandmarkTypes.get(type);
            if (playerUuids == null) {
                continue;
            }
            for (UUID playerUuid : playerUuids) {
                landmarkTypesByPlayers.computeIfAbsent(playerUuid, k -> new HashSet<>()).add(type);
            }
        }
        PlayerList playerManager = world.getServer().getPlayerList();
        for (UUID playerUuid : landmarkTypesByPlayers.keySet()) {
            ServerPlayer player = playerManager.getPlayer(playerUuid);
            if (player == null) {
                continue;
            }
            Set<LandmarkType> landmarkTypes = landmarkTypesByPlayers.get(playerUuid);
            HashMap<LandmarkType, Set<DimensionalBlockBox>> landmarksToSync = new HashMap<>();
            for (LandmarkType landmarkType : landmarkTypes) {
                landmarksToSync
                        .computeIfAbsent(landmarkType, k -> new HashSet<>())
                        .addAll(changed.get(landmarkType));
            }
            ServerPlayNetworking.send(
                    player, new LandmarksLockedStatusChangedPayload(landmarksToSync, isLoaded));
        }
    }

    public void onLandmarkResized(
            @NotNull ServerLevel world,
            @NotNull ChunkPos chunkPos,
            LandmarkType landmarkType,
            DimensionalBlockBox oldDimensionalBlockBox,
            DimensionalBlockBox newDimensionalBlockBox) {
        if (!world.getServer().isSameThread()) {
            world.getServer()
                    .execute(
                            () ->
                                    onLandmarkResized(
                                            world,
                                            chunkPos,
                                            landmarkType,
                                            oldDimensionalBlockBox,
                                            newDimensionalBlockBox));
            return;
        }
        if (!landmarkIndex.update(landmarkType, oldDimensionalBlockBox, false)) return;
        landmarkIndex.update(landmarkType, newDimensionalBlockBox, true);
        Set<UUID> playerUuids = playersByLockedLandmarkTypes.get(landmarkType);
        if (playerUuids == null) {
            return;
        }
        PlayerList playerManager = world.getServer().getPlayerList();
        for (UUID playerUuid : playerUuids) {
            ServerPlayer player = playerManager.getPlayer(playerUuid);
            if (player == null) {
                continue;
            }
            ServerPlayNetworking.send(
                    player,
                    new LockedLandmarkResizedPayload(
                            landmarkType,
                            oldDimensionalBlockBox.dimensionType(),
                            oldDimensionalBlockBox.blockBox(),
                            newDimensionalBlockBox.blockBox()));
        }
    }

    @Override
    public void onInitializeServer() {
        Together.register();
        registerInternalDataPacks();
        registerPayloads();
        ServerLifecycleEvents.SERVER_STARTING.register(
                server -> {
                    if (server.getWorldData().getLevelSettings()
                            instanceof LevelInfoExtension levelInfoExtension) {
                        abilitiesConfiguration =
                                levelInfoExtension.achievetodo$getAbilitiesConfiguration(
                                        server.getWorldGenSettings().options().seed());
                        AchieveToDoMod.logger.info("Abilities configuration loaded");
                    }
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> {
                    abilitiesConfiguration = null;
                    obtainedAdvancementsCountByPlayers.clear();
                    landmarkIndex.clear();
                    playersByLockedLandmarkTypes.clear();
                    trackedScores.clear();
                    trackedStats.clear();
                });

        ServerChunkEvents.CHUNK_LOAD.register(
                (world, chunk, generated) -> onChunkLoadedStatusChanged(world, chunk, true));
        ServerChunkEvents.CHUNK_UNLOAD.register(
                (world, chunk) -> onChunkLoadedStatusChanged(world, chunk, false));

        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {
                    ServerPlayer player = handler.player;
                    if (isNotReady()) {
                        player.connection.disconnect(
                                Component.literal(BuildConfig.MOD_NAME + " is not ready yet"));
                        return;
                    }
                    ServerPlayNetworking.send(
                            player, new SyncAbilitiesConfigurationPayload(abilitiesConfiguration));
                    Together.join(player);
                    ScoreHolder scoreHolder = ScoreHolder.forNameOnly(player.getScoreboardName());
                    Scoreboard scoreboard = player.level().getScoreboard();
                    for (var entry : TrackedScoreType.SCORES.entrySet()) {
                        if (scoreboard.getObjective(entry.getKey()) == null) continue;
                        ReadOnlyScoreInfo scoreboardScore =
                                scoreboard.getPlayerScoreInfo(
                                        scoreHolder, scoreboard.getObjective(entry.getKey()));
                        if (scoreboardScore != null) {
                            int score = scoreboardScore.value();
                            for (TrackedScoreType type : entry.getValue()) {
                                setScore(
                                        player,
                                        type,
                                        type.fixScore(scoreboard, scoreHolder, score));
                            }
                        }
                    }
                    ServerStatsCounter serverStatHandler = player.getStats();
                    for (var entry : TrackedStatisticsDataType.STATISTICS_DATA.entrySet()) {
                        int statValue = serverStatHandler.getValue(entry.getKey());
                        for (TrackedStatisticsDataType trackedStatisticsDataType :
                                entry.getValue()) {
                            setStat(player, trackedStatisticsDataType, statValue);
                        }
                    }
                });
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    UUID playerUuid = handler.player.getUUID();
                    obtainedAdvancementsCountByPlayers.remove(playerUuid);
                    for (Map<UUID, Integer> players : trackedScores.values()) {
                        players.remove(playerUuid);
                    }
                    for (Map<UUID, Integer> players : trackedStats.values()) {
                        players.remove(playerUuid);
                    }
                    for (Set<UUID> players : playersByLockedLandmarkTypes.values()) {
                        players.remove(playerUuid);
                    }
                });
    }

    private static void registerInternalDataPacks() {
        FabricLoader.getInstance()
                .getModContainer(BuildConfig.MOD_ID)
                .ifPresent(
                        modContainer -> {
                            for (InternalPack internalPack : InternalPack.values()) {
                                ResourceLoader.registerBuiltinPack(
                                        Identifier.parse(internalPack.getDatapackName()),
                                        modContainer,
                                        PackActivationType.NORMAL);
                            }
                        });
    }

    private void registerPayloads() {
        ServerPlayNetworking.registerGlobalReceiver(
                DemystifyAbilityPayload.ID,
                (payload, context) ->
                        context.player()
                                .level()
                                .getServer()
                                .execute(
                                        () ->
                                                demystifyAbility(
                                                        context.player(), payload.abilityType())));
    }

    private void onChunkLoadedStatusChanged(
            @NotNull ServerLevel world, @NotNull ChunkAccess chunk, boolean isLoaded) {
        DimensionType dimensionType = DimensionType.findByWorld(world.dimension());
        if (dimensionType == null) {
            return;
        }
        Map<LandmarkType, Set<DimensionalBlockBox>> landmarks = null;
        for (StructureStart structureStart : chunk.getAllStarts().values()) {
            if (structureStart instanceof StructureStartExtension structureStartExtension) {
                LandmarkType landmarkType = structureStartExtension.achievetodo$getLandmarkType();
                BoundingBox landmarkBlockBox =
                        structureStartExtension.achievetodo$getLandmarkBlockBox();
                if (landmarkType != null && landmarkBlockBox != null) {
                    if (landmarks == null) {
                        landmarks = new HashMap<>();
                    }
                    landmarks
                            .computeIfAbsent(landmarkType, k -> new HashSet<>())
                            .add(new DimensionalBlockBox(dimensionType, landmarkBlockBox));
                }
            }
        }
        if (chunk instanceof ChunkExtension chunkExtension) {
            Map<LandmarkType, Set<DimensionalBlockBox>> featureLandmarks =
                    chunkExtension.achievetodo$getFeatureLandmarks();
            if (featureLandmarks != null) {
                if (landmarks == null) {
                    landmarks = new HashMap<>();
                }
                for (var entry : featureLandmarks.entrySet()) {
                    landmarks
                            .computeIfAbsent(entry.getKey(), k -> new HashSet<>())
                            .addAll(entry.getValue());
                }
            }
        }
        if (landmarks != null) {
            onLandmarksLoadedStatusChanged(world, chunk.getPos(), landmarks, isLoaded);
        }
    }

    private void demystifyAbility(@NotNull ServerPlayer player, @NotNull AbilityType ability) {
        AdvancementHolder advancement =
                player.level()
                        .getServer()
                        .getAdvancements()
                        .get(AbilityAdvancementsGenerator.buildAdvancementId(ability));
        if (advancement == null) return;
        player.getAdvancements()
                .award(advancement, AbilityAdvancementsGenerator.DEMYSTIFIED_CRITERION);
    }

    private void setAbilityLocked(
            @NotNull ServerPlayer player, @NotNull AbilityType ability, boolean isLocked) {
        AdvancementHolder advancement =
                player.level()
                        .getServer()
                        .getAdvancements()
                        .get(AbilityAdvancementsGenerator.buildAdvancementId(ability));
        if (advancement == null) return;
        PlayerAdvancements advancementTracker = player.getAdvancements();
        if (isLocked) {
            advancementTracker.revoke(advancement, AbilityAdvancementsGenerator.UNLOCKED_CRITERION);
        } else {
            for (String criterion :
                    advancementTracker.getOrStartProgress(advancement).getRemainingCriteria()) {
                advancementTracker.award(advancement, criterion);
            }
        }
    }
}
