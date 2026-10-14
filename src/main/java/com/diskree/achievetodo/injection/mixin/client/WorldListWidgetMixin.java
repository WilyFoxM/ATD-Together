package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.ExternalPack;
import com.diskree.achievetodo.client.Utils;
import com.diskree.achievetodo.client.gui.ErrorScreen;
import com.diskree.achievetodo.client.gui.ExternalPackDownloader;
import com.diskree.achievetodo.server.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Stream;

@Mixin(WorldSelectionList.WorldListEntry.class)
public abstract class WorldListWidgetMixin {

    @Unique
    private void showUnknownError() {
        minecraft.gui.setScreen(new ErrorScreen(screen, "error.unknown"));
    }

    @Unique
    private void showIntegrityCheckFailed() {
        minecraft.gui.setScreen(new ErrorScreen(screen, "error.integrity_check_failed"));
    }

    @Shadow
    @Final
    LevelSummary summary;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private SelectWorldScreen screen;

    @Shadow
    public abstract void joinWorld();

    @Inject(
        method = "joinWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/minecraft/Minecraft;createWorldOpenFlows()Lnet/minecraft/minecraft/gui/screens/worldselection/WorldOpenFlows;",
            shift = At.Shift.BEFORE
        ),
        cancellable = true
    )
    public void checkPacks(@NotNull CallbackInfo ci) {
        Path worldPacksDirectory;
        try (LevelStorageSource.LevelStorageAccess session = minecraft.getLevelSource().validateAndCreateAccess(summary.getLevelId())) {
            worldPacksDirectory = session.getLevelPath(LevelResource.DATAPACK_DIR);
        } catch (Exception e) {
            showUnknownError();
            ci.cancel();
            return;
        }
        if (worldPacksDirectory == null || Files.notExists(worldPacksDirectory)) {
            showIntegrityCheckFailed();
            ci.cancel();
            return;
        }
        List<String> worldPackFileNames;
        try (Stream<Path> stream = Files.list(worldPacksDirectory)) {
            worldPackFileNames = stream
                .filter(Files::isRegularFile)
                .filter(path -> path.toString().endsWith(Constants.FileExtension.ZIP))
                .map(path -> path.getFileName().toString())
                .toList();
        } catch (IOException e) {
            showUnknownError();
            ci.cancel();
            return;
        }
        if (worldPackFileNames.isEmpty()) {
            showIntegrityCheckFailed();
            ci.cancel();
            return;
        }
        List<String> installedPackFileNames = new ArrayList<>(worldPackFileNames);
        List<String> allPackFileNames = Arrays.stream(ExternalPack.values()).map(ExternalPack::getFileName).toList();
        installedPackFileNames.retainAll(allPackFileNames);
        List<ExternalPack> externalPacksToCheck = installedPackFileNames.stream()
            .map(ExternalPack::mapFromFileName)
            .filter(Objects::nonNull)
            .sorted(Comparator.comparingInt(Enum::ordinal))
            .toList();
        if (externalPacksToCheck.isEmpty()) {
            showIntegrityCheckFailed();
            ci.cancel();
            return;
        }
        Path globalPacksDirectory = new File(minecraft.gameDirectory, "datapacks").toPath();
        if (Files.notExists(globalPacksDirectory)) {
            try {
                Files.createDirectory(globalPacksDirectory);
            } catch (IOException e) {
                showUnknownError();
                ci.cancel();
                return;
            }
        }
        for (ExternalPack externalPack : externalPacksToCheck) {
            Path worldPack = worldPacksDirectory.resolve(externalPack.getFileName());
            if (Utils.calculateSHA1(worldPack).equals(externalPack.getSha1())) {
                continue;
            }
            Path globalPack = globalPacksDirectory.resolve(externalPack.getFileName());
            if (Files.exists(globalPack) && Utils.calculateSHA1(globalPack).equals(externalPack.getSha1())) {
                try {
                    Files.copy(globalPack, worldPack, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    showUnknownError();
                    ci.cancel();
                    return;
                }
                joinWorld();
                ci.cancel();
                continue;
            }
            minecraft.gui.setScreen(new ExternalPackDownloader(screen, externalPack, isFileDownloaded -> {
                if (isFileDownloaded) {
                    try {
                        Files.copy(globalPack, worldPack, StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        showUnknownError();
                    }
                    joinWorld();
                }
            }, true));
            ci.cancel();
        }
    }
}
