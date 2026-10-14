package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.ability.DimensionType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.client.gui.DesignCodePalette;
import com.diskree.achievetodo.client.gui.LockedLandmarkBox;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.TimeUnit;

/**
 * Draws the force field around the locked landmark the camera is inside of, using the vanilla world border pipeline.
 */
@Environment(EnvType.CLIENT)
public class LockedLandmarkBorderRenderer {

    private static final long ANIMATION_DURATION = TimeUnit.SECONDS.toMillis(6);
    private static final float FADE_IN_DURATION = TimeUnit.SECONDS.toMillis(10);
    private static final int FACES_COUNT = 6;
    private static final int VERTICES_PER_FACE = 4;
    private static final int INDICES_PER_FACE = 6;

    private static LockedLandmarkBorderRenderer instance;

    private @Nullable GpuBuffer vertexBuffer;
    private final RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);

    private @Nullable LockedLandmarkBox lastLockedLandmarkBox;
    private long lastFrameTime = Util.getMillis();
    private float fadeAlpha;
    private boolean isVisible;
    private final Vector3f boxOffset = new Vector3f();
    private @Nullable AbstractTexture texture;

    public static LockedLandmarkBorderRenderer getInstance() {
        if (instance == null) {
            instance = new LockedLandmarkBorderRenderer();
        }
        return instance;
    }

    public void prepare(@NotNull Vec3 cameraPos) {
        long now = Util.getMillis();
        long elapsed = now - lastFrameTime;
        lastFrameTime = now;
        isVisible = false;

        LockedLandmarkBox foundBox = null;
        AABB paddedBox = null;
        ClientLevel level = Minecraft.getInstance().level;
        DimensionType dimensionType = level != null ? DimensionType.findByWorld(level.dimension()) : null;
        if (dimensionType != null) {
            for (LockedLandmarkBox lockedLandmarkBox : AchieveToDoClient.getLockedLandmarkBoxes()) {
                if (lockedLandmarkBox.dimensionType() != dimensionType) {
                    continue;
                }
                AABB box = lockedLandmarkBox.box();
                double padding = box.getXsize() > 1.0 && box.getYsize() > 1.0 && box.getZsize() > 1.0 ? 0.5 : 0.001;
                AABB padded = box.deflate(padding);
                if (cameraPos.x < padded.minX || cameraPos.x >= padded.maxX ||
                    cameraPos.y < padded.minY || cameraPos.y >= padded.maxY ||
                    cameraPos.z < padded.minZ || cameraPos.z >= padded.maxZ
                ) {
                    continue;
                }
                foundBox = lockedLandmarkBox;
                paddedBox = padded;
                break;
            }
        }

        if (foundBox == null) {
            fadeAlpha = 0.0f;
            lastLockedLandmarkBox = null;
            return;
        }
        if (foundBox.equals(lastLockedLandmarkBox)) {
            fadeAlpha = Math.min(1.0f, fadeAlpha + elapsed / FADE_IN_DURATION);
        } else {
            fadeAlpha = 0.0f;
        }
        lastLockedLandmarkBox = foundBox;
        if (fadeAlpha <= 0.0f) {
            return;
        }

        uploadBox(paddedBox);
        boxOffset.set(
            (float) (paddedBox.minX - cameraPos.x),
            (float) (paddedBox.minY - cameraPos.y),
            (float) (paddedBox.minZ - cameraPos.z)
        );
        indices.requestIndexCount(FACES_COUNT * INDICES_PER_FACE);
        texture = Minecraft.getInstance().getTextureManager().getTexture(WorldBorderRenderer.FORCEFIELD_LOCATION);
        isVisible = true;
    }

    public void render(RenderPass renderPass) {
        draw(renderPass, RenderPipelines.WORLD_BORDER);
    }

    public void renderOit(OitStage stage, RenderPass renderPass) {
        draw(renderPass, RenderPipelines.OIT_WORLD_BORDER.getPipeline(stage));
    }

    private void draw(RenderPass renderPass, RenderPipeline pipeline) {
        if (!isVisible || texture == null || vertexBuffer == null) {
            return;
        }
        float animationOffset = (float) (Util.getMillis() % ANIMATION_DURATION) / ANIMATION_DURATION;
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(
            RenderSystem.getModelViewMatrixCopy(),
            new Vector4f(
                ARGB.redFloat(DesignCodePalette.IN_WORLD_RGB),
                ARGB.greenFloat(DesignCodePalette.IN_WORLD_RGB),
                ARGB.blueFloat(DesignCodePalette.IN_WORLD_RGB),
                fadeAlpha
            ),
            boxOffset,
            new Matrix4f().translation(animationOffset, animationOffset, 0.0f)
        );
        GpuBuffer indexBuffer = indices.getBuffer();
        renderPass.pushDebugGroup(() -> "AchieveToDo locked landmark border");
        renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setUniform("DynamicTransforms", dynamicTransforms);
        renderPass.setIndexBuffer(indexBuffer, indices.type());
        renderPass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
        renderPass.setVertexBuffer(0, vertexBuffer.slice());
        renderPass.drawIndexed(FACES_COUNT * INDICES_PER_FACE, 1, 0, 0, 0);
        renderPass.popDebugGroup();
    }

    private void uploadBox(@NotNull AABB box) {
        int vertexSize = DefaultVertexFormat.POSITION_TEX.getVertexSize();
        int bufferSize = FACES_COUNT * VERTICES_PER_FACE * vertexSize;
        if (vertexBuffer == null) {
            vertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "AchieveToDo locked landmark border vertex buffer",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
                bufferSize
            );
        }
        float sx = (float) box.getXsize();
        float sy = (float) box.getYsize();
        float sz = (float) box.getZsize();
        // The force field texture repeats every two blocks
        float ux = sx * 0.5f;
        float uy = sy * 0.5f;
        float uz = sz * 0.5f;
        try (ByteBufferBuilder byteBufferBuilder = ByteBufferBuilder.exactlySized(bufferSize)) {
            BufferBuilder b = new BufferBuilder(byteBufferBuilder, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
            // Floor
            b.addVertex(0, 0, 0).setUv(0, 0);
            b.addVertex(sx, 0, 0).setUv(ux, 0);
            b.addVertex(sx, 0, sz).setUv(ux, uz);
            b.addVertex(0, 0, sz).setUv(0, uz);
            // Roof
            b.addVertex(0, sy, 0).setUv(0, 0);
            b.addVertex(0, sy, sz).setUv(0, uz);
            b.addVertex(sx, sy, sz).setUv(ux, uz);
            b.addVertex(sx, sy, 0).setUv(ux, 0);
            // North wall
            b.addVertex(0, 0, 0).setUv(0, uy);
            b.addVertex(0, sy, 0).setUv(0, 0);
            b.addVertex(sx, sy, 0).setUv(ux, 0);
            b.addVertex(sx, 0, 0).setUv(ux, uy);
            // South wall
            b.addVertex(0, 0, sz).setUv(0, uy);
            b.addVertex(sx, 0, sz).setUv(ux, uy);
            b.addVertex(sx, sy, sz).setUv(ux, 0);
            b.addVertex(0, sy, sz).setUv(0, 0);
            // West wall
            b.addVertex(0, 0, 0).setUv(0, uy);
            b.addVertex(0, 0, sz).setUv(uz, uy);
            b.addVertex(0, sy, sz).setUv(uz, 0);
            b.addVertex(0, sy, 0).setUv(0, 0);
            // East wall
            b.addVertex(sx, 0, 0).setUv(0, uy);
            b.addVertex(sx, sy, 0).setUv(0, 0);
            b.addVertex(sx, sy, sz).setUv(uz, 0);
            b.addVertex(sx, 0, sz).setUv(uz, uy);
            try (MeshData meshData = b.buildOrThrow()) {
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(vertexBuffer.slice(), meshData.vertexBuffer());
            }
        }
    }
}
