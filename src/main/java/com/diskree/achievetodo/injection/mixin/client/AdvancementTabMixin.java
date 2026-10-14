package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.ability.AbilitiesHierarchyLayerType;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.client.gui.AdvancementsTabType;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(AdvancementTab.class)
public abstract class AdvancementTabMixin {

    @Unique
    private final Map<AbilityType, AdvancementWidget> pendingAbilityWidgets = new HashMap<>();

    @Unique
    private final Map<AbilityType, AdvancementWidget> deferredAbilityWidgets = new HashMap<>();

    @Shadow
    @Final
    private Map<AdvancementHolder, AdvancementWidget> widgets;

    @Shadow
    protected abstract void addWidget(AdvancementWidget widget);

    @Unique
    private boolean isAbilitiesTab() {
        AdvancementTab tab = (AdvancementTab) (Object) this;
        return AdvancementsTabType.findByAdvancement(tab.getRootAdvancement().id()) == AdvancementsTabType.ABILITIES;
    }

    @Unique
    private @Nullable AdvancementWidget findAbilityWidget(AbilityType abilityType) {
        AdvancementWidget widget = pendingAbilityWidgets.get(abilityType);
        if (widget != null) {
            return widget;
        }
        for (var entry : widgets.entrySet()) {
            if (AbilityType.findByAdvancement(entry.getKey()) == abilityType) {
                return entry.getValue();
            }
        }
        return null;
    }

    @Inject(
        method = "create",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void setCustomTabsLayout(
        Minecraft client,
        AdvancementsScreen screen,
        int index,
        @NotNull AdvancementNode rootNode,
        CallbackInfoReturnable<AdvancementTab> cir
    ) {
        DisplayInfo advancementDisplay = rootNode.advancement().display().orElse(null);
        if (advancementDisplay == null || advancementDisplay.background().isEmpty()) {
            cir.setReturnValue(null);
            return;
        }
        AdvancementsTabType tab = AdvancementsTabType.findByAdvancement(rootNode);
        if (tab == null) {
            cir.setReturnValue(null);
            return;
        }
        if (tab == AdvancementsTabType.ABILITIES) {
            int childrenCount = 0;
            for (AbilitiesHierarchyLayerType layerType : AbilitiesHierarchyLayerType.values()) {
                childrenCount += layerType.getRowsCount();
            }
            rootNode.setLocation(rootNode.x(), (float) (childrenCount / 2));
        }
        AdvancementWidget rootWidget = AdvancementWidget.createWidget(client, rootNode);
        if (rootWidget == null) {
            cir.setReturnValue(null);
            return;
        }
        cir.setReturnValue(new AdvancementTab(
            client,
            screen,
            tab.getPosition(),
            tab.getOrder(),
            rootWidget,
            advancementDisplay.icon(),
            advancementDisplay.title(),
            advancementDisplay.background().get().texturePath()
        ));
    }

    @Inject(
        method = "addAdvancement",
        at = @At("HEAD")
    )
    public void placeAbilityInRow(@NotNull AdvancementNode advancement, CallbackInfo ci) {
        if (!isAbilitiesTab()) {
            return;
        }
        AbilityType abilityType = AbilityType.findByAdvancement(advancement);
        List<List<AbilityType>> rows = AchieveToDoClient.getAbilityRows();
        if (abilityType == null || rows == null) {
            return;
        }
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<AbilityType> row = rows.get(rowIndex);
            int columnIndex = row.indexOf(abilityType);
            if (columnIndex == 0) {
                advancement.setLocation(advancement.x(), rowIndex);
                return;
            }
            if (columnIndex > 0) {
                advancement.setLocation(columnIndex + 1, rowIndex);
                return;
            }
        }
    }

    @WrapOperation(
        method = "addAdvancement",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;addWidget(Lnet/minecraft/client/gui/screens/advancements/AdvancementWidget;)V"
        )
    )
    public void chainAbilitiesInRows(
        AdvancementTab tab,
        @NotNull AdvancementWidget advancementWidget,
        @NotNull Operation<Void> original
    ) {
        AbilityType abilityTypeToAdd = isAbilitiesTab() ? AbilityType.findByAdvancement(advancementWidget.getAdvancement()) : null;
        List<List<AbilityType>> rows = AchieveToDoClient.getAbilityRows();
        if (abilityTypeToAdd == null || rows == null) {
            original.call(tab, advancementWidget);
            return;
        }
        boolean isFirstInRow = rows.stream().anyMatch(row -> !row.isEmpty() && row.getFirst() == abilityTypeToAdd);
        pendingAbilityWidgets.put(abilityTypeToAdd, advancementWidget);
        if (isFirstInRow) {
            original.call(tab, advancementWidget);
        } else {
            // Linked to the previous ability in its row once all abilities are known
            deferredAbilityWidgets.put(abilityTypeToAdd, advancementWidget);
        }
        if (pendingAbilityWidgets.size() != AbilityType.values().length) {
            return;
        }
        for (List<AbilityType> row : rows) {
            for (int columnIndex = 1; columnIndex < row.size(); columnIndex++) {
                AdvancementWidget currentWidget = deferredAbilityWidgets.remove(row.get(columnIndex));
                if (currentWidget == null) {
                    continue;
                }
                AdvancementWidget parentWidget = findAbilityWidget(row.get(columnIndex - 1));
                if (parentWidget != null) {
                    currentWidget.parent = parentWidget;
                    parentWidget.addChild(currentWidget);
                }
                original.call(tab, currentWidget);
            }
        }
        for (AdvancementWidget remainingWidget : deferredAbilityWidgets.values()) {
            original.call(tab, remainingWidget);
        }
        deferredAbilityWidgets.clear();
    }
}
