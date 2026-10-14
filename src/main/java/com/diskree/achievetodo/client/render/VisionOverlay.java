package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import org.jetbrains.annotations.NotNull;

/**
 * Blacks out the world while the vision ability is locked, then fades out once it gets unlocked.
 */
@Environment(EnvType.CLIENT)
public class VisionOverlay implements HudElement {

    private static final float FADE_OUT_SPEED = 0.02f;

    private static float alpha = 0.0f;

    public static boolean isVisible() {
        return alpha > 0.0f;
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics, @NotNull DeltaTracker deltaTracker) {
        if (AchieveToDoClient.isAbilityLocked(AbilityType.VISION)) {
            alpha = 1.0f;
        } else if (alpha > 0.0f) {
            alpha = Math.max(0.0f, alpha - FADE_OUT_SPEED * deltaTracker.getRealtimeDeltaTicks());
        }
        if (alpha > 0.0f) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), ARGB.colorFromFloat(alpha, 0.0f, 0.0f, 0.0f));
        }
    }
}
