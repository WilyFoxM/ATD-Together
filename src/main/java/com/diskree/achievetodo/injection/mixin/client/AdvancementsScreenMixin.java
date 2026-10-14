package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.generation.AbilityAdvancementsGenerator;
import com.diskree.achievetodo.client.gui.AdvancementsTabType;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementTabType;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Mixin(AdvancementsScreen.class)
public abstract class AdvancementsScreenMixin extends Screen {

    @Unique
    private static final Identifier ADVANCEMENTS_TAB_MYSTIFIED_MASK_TEXTURE =
        AchieveToDoMod.getIdentifier("advancements_tab_mystified_mask");

    @Unique
    private static final float MYSTIFIED_TAB_ALPHA = 0.3f;

    @Unique
    private boolean isMystifiedTab(@NotNull AdvancementTab tab) {
        Identifier advancementId = tab.getRootAdvancement().id();
        for (AdvancementsTabType advancementsTabType : AdvancementsTabType.values()) {
            if (advancementsTabType.getMystifiedTabId().equals(advancementId)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static @NotNull Identifier getUnselectedTabSprite(@NotNull AdvancementTabType type, int index) {
        String position = switch (type) {
            case ABOVE -> "above";
            case BELOW -> "below";
            case LEFT -> "left";
            case RIGHT -> "right";
        };
        boolean isHorizontal = type == AdvancementTabType.ABOVE || type == AdvancementTabType.BELOW;
        String part;
        if (index == 0) {
            part = isHorizontal ? "left" : "top";
        } else if (index == type.getMax() - 1) {
            part = isHorizontal ? "right" : "bottom";
        } else {
            part = "middle";
        }
        return Identifier.withDefaultNamespace("advancements/tab_" + position + "_" + part);
    }

    @Unique
    private @NotNull Collection<AdvancementTab> withAbilitiesTabFirst(@NotNull Collection<AdvancementTab> tabs) {
        List<AdvancementTab> sortedTabs = new ArrayList<>(tabs.size());
        for (AdvancementTab tab : tabs) {
            if (AdvancementsTabType.findByAdvancement(tab.getRootAdvancement().id()) == AdvancementsTabType.ABILITIES) {
                sortedTabs.addFirst(tab);
            } else {
                sortedTabs.add(tab);
            }
        }
        return sortedTabs;
    }

    public AdvancementsScreenMixin() {
        super(null);
    }

    @Shadow
    @Final
    private Map<AdvancementHolder, AdvancementTab> tabs;

    @Inject(
        method = "onAdvancementsUpdated",
        at = @At("TAIL")
    )
    public void addMystifiedTabs(CallbackInfo ci) {
        if (minecraft == null) {
            return;
        }
        AdvancementsScreen advancementsScreen = (AdvancementsScreen) (Object) this;
        for (AdvancementsTabType advancementsTabType : AdvancementsTabType.values()) {
            boolean hasRealTab = tabs.keySet().stream().anyMatch(advancement ->
                AdvancementsTabType.findByAdvancement(advancement.id()) == advancementsTabType
            );
            if (hasRealTab) {
                continue;
            }
            ClientAsset.ResourceTexture background = new ClientAsset.ResourceTexture(
                Identifier.withDefaultNamespace(
                    "block/" + BuiltInRegistries.BLOCK.getKey(AbilityAdvancementsGenerator.TAB_BACKGROUND).getPath()
                )
            );
            DisplayInfo advancementDisplay = new DisplayInfo(
                new ItemStackTemplate(Items.BARRIER),
                advancementsTabType.getMystifiedTabTooltipText(),
                Component.empty(),
                Optional.of(background),
                AdvancementType.TASK,
                false,
                false,
                false
            );
            AdvancementNode placedAdvancement = new AdvancementNode(
                Advancement.Builder
                    .recipeAdvancement()
                    .display(advancementDisplay)
                    .build(advancementsTabType.getMystifiedTabId()),
                null
            );
            AdvancementWidget rootWidget = AdvancementWidget.createWidget(minecraft, placedAdvancement);
            if (rootWidget == null) {
                continue;
            }
            tabs.put(
                placedAdvancement.holder(),
                new AdvancementTab(
                    minecraft,
                    advancementsScreen,
                    advancementsTabType.getPosition(),
                    advancementsTabType.getOrder(),
                    rootWidget,
                    advancementDisplay.icon(),
                    advancementDisplay.title(),
                    background.texturePath()
                )
            );
        }
    }

    @WrapOperation(
        method = {"init", "onAdvancementsUpdated"},
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Map;values()Ljava/util/Collection;"
        )
    )
    public Collection<AdvancementTab> setAbilitiesTabOpenedByDefault(
        Map<AdvancementHolder, AdvancementTab> tabs,
        @NotNull Operation<Collection<AdvancementTab>> original
    ) {
        return withAbilitiesTabFirst(original.call(tabs));
    }

    @WrapOperation(
        method = "mouseClicked",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;isMouseOver(IIDD)Z"
        )
    )
    public boolean disallowClickOnMystifiedTab(
        @NotNull AdvancementTab tab,
        int screenX,
        int screenY,
        double mouseX,
        double mouseY,
        Operation<Boolean> original
    ) {
        return !isMystifiedTab(tab) && original.call(tab, screenX, screenY, mouseX, mouseY);
    }

    @WrapOperation(
        method = "extractWindow",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;extractTab(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIZ)V"
        )
    )
    public void renderMystifiedTab(
        AdvancementTab tab,
        GuiGraphicsExtractor context,
        int x,
        int y,
        int mouseX,
        int mouseY,
        boolean selected,
        @NotNull Operation<Void> original
    ) {
        if (!isMystifiedTab(tab)) {
            original.call(tab, context, x, y, mouseX, mouseY, selected);
            return;
        }
        AdvancementTabType type = tab.getType();
        int index = tab.getIndex();
        int tabX = x + type.getX(index);
        int tabY = y + type.getY(index);
        context.blitSprite(
            RenderPipelines.GUI_TEXTURED,
            getUnselectedTabSprite(type, index),
            tabX,
            tabY,
            type.getWidth(),
            type.getHeight(),
            MYSTIFIED_TAB_ALPHA
        );
        int maskX = tabX;
        int maskY = tabY;
        switch (type) {
            case ABOVE -> {
                maskX += 6;
                maskY += 9;
            }
            case BELOW -> {
                maskX += 6;
                maskY += 6;
            }
            case LEFT -> {
                maskX += 10;
                maskY += 6;
            }
            case RIGHT -> {
                maskX += 6;
                maskY += 5;
            }
        }
        context.blitSprite(
            RenderPipelines.GUI_TEXTURED,
            ADVANCEMENTS_TAB_MYSTIFIED_MASK_TEXTURE,
            maskX,
            maskY,
            16,
            16,
            MYSTIFIED_TAB_ALPHA
        );
    }

    @WrapOperation(
        method = "extractWindow",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;extractIcon(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"
        )
    )
    public void hideMystifiedTabIcon(
        AdvancementTab tab,
        GuiGraphicsExtractor context,
        int x,
        int y,
        @NotNull Operation<Void> original
    ) {
        if (!isMystifiedTab(tab)) {
            original.call(tab, context, x, y);
        }
    }
}
