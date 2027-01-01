package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.entity.TriHeadBeamEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// 三首协同审判能量射线渲染：相机朝向交叉双平面，外层光晕 + 中层本色光柱 + 内核亮条
public class TriHeadBeamRenderer extends EntityRenderer<TriHeadBeamEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/holy_beam.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int[][] TYPE_COLORS = {
            {255, 205, 90},   // gold
            {255, 248, 225},  // white
            {255, 60, 70}     // crimson
    };
    // 从外到内：宽光晕 / 外层光柱 / 中层光柱 / 内核亮条
    private static final float[] LAYER_WIDTH = {2.2F, 1.2F, 0.55F, 0.22F};
    private static final float[] LAYER_ALPHA = {0.3F, 0.55F, 0.9F, 1.0F};
    private static final float FADE_TICKS = 9.0F;
    // 黑暗终审：外层暗金能量边缘 + 极粗黑色主光束（第三层半宽与碰撞半径 1.2 格一致）
    private static final float[] DARK_LAYER_WIDTH = {3.8F, 2.1F, 1.2F, 0.55F};
    private static final float[] DARK_LAYER_ALPHA = {0.22F, 0.55F, 0.94F, 1.0F};
    private static final int[][] DARK_LAYER_COLORS = {
            {150, 105, 30},
            {110, 78, 22},
            {8, 6, 10},
            {22, 16, 24}
    };
    private static final float DARK_FADE_TICKS = 10.0F;

    public TriHeadBeamRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(TriHeadBeamEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(TriHeadBeamEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (!entity.isFired() || entity.getClientFiredTick() < 0) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }
        boolean darkFinale = entity.getBeamType() == TriHeadBeamEntity.TYPE_DARK;
        float age = entity.tickCount + partialTick - entity.getClientFiredTick();
        float lifetime = darkFinale
                ? SeraphimStats.TRI_HEAD_DARK_LIFETIME_TICKS : SeraphimStats.TRI_HEAD_BEAM_LIFETIME_TICKS;
        float revealTicks = darkFinale
                ? SeraphimStats.TRI_HEAD_DARK_REVEAL_TICKS : SeraphimStats.TRI_HEAD_BEAM_REVEAL_TICKS;
        float fadeTicks = darkFinale ? DARK_FADE_TICKS : FADE_TICKS;
        float reveal = Mth.clamp(age / revealTicks, 0.0F, 1.0F);
        reveal = 1.0F - (1.0F - reveal) * (1.0F - reveal);
        float fade = 1.0F - Mth.clamp((age - (lifetime - fadeTicks)) / fadeTicks, 0.0F, 1.0F);
        if (fade <= 0.0F) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }

        Vec3 origin = entity.getOrigin();
        Vec3 end = entity.getEnd();
        Vec3 delta = end.subtract(origin);
        double length = delta.length();
        if (length < 1.0E-3D) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }
        Vec3 dir = delta.scale(1.0D / length);
        Vec3 renderPos = entity.getPosition(partialTick);
        Vec3 startLocal = origin.subtract(renderPos);
        Vec3 visibleEnd = startLocal.add(dir.scale(length * reveal));

        Vec3 camPos = this.entityRenderDispatcher.camera.getPosition();
        Vec3 toCam = camPos.subtract(origin);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0E-6D) {
            side = new Vec3(0.0D, 1.0D, 0.0D);
        }
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        int[] color = TYPE_COLORS[Mth.clamp(entity.getBeamType(), 0, TYPE_COLORS.length - 1)];
        float pulse = 0.9F + 0.12F * Mth.sin(age * 1.4F);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        PoseStack.Pose pose = poseStack.last();

        float[] widths = darkFinale ? DARK_LAYER_WIDTH : LAYER_WIDTH;
        float[] alphas = darkFinale ? DARK_LAYER_ALPHA : LAYER_ALPHA;
        for (int layer = 0; layer < widths.length; layer++) {
            float halfWidth = widths[layer] * pulse;
            float alpha = alphas[layer] * fade;
            // 宽光晕随外扩额外变淡，避免遮住内核
            if (layer == 0) {
                alpha *= 0.75F + 0.25F * Mth.cos(age * 0.9F);
            }
            int r;
            int g;
            int b;
            if (darkFinale) {
                int[] darkColor = DARK_LAYER_COLORS[Mth.clamp(layer, 0, DARK_LAYER_COLORS.length - 1)];
                r = darkColor[0];
                g = darkColor[1];
                b = darkColor[2];
            } else if (layer == widths.length - 1) {
                r = 255;
                g = 255;
                b = 255;
            } else {
                r = color[0];
                g = color[1];
                b = color[2];
            }
            emitCrossedQuads(consumer, pose, startLocal, visibleEnd, side, up, halfWidth, r, g, b, alpha);
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void emitCrossedQuads(VertexConsumer consumer, PoseStack.Pose pose, Vec3 start, Vec3 end,
                                         Vec3 side, Vec3 upAxis, float halfWidth,
                                         int r, int g, int b, float alpha) {
        int alphaInt = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        emitQuad(consumer, pose, start, end, side.scale(halfWidth), r, g, b, alphaInt);
        emitQuad(consumer, pose, start, end, upAxis.scale(halfWidth), r, g, b, alphaInt);
    }

    private static void emitQuad(VertexConsumer consumer, PoseStack.Pose pose, Vec3 start, Vec3 end, Vec3 halfAcross,
                                 int r, int g, int b, int alpha) {
        Vec3 a = start.subtract(halfAcross);
        Vec3 c = start.add(halfAcross);
        Vec3 d = end.add(halfAcross);
        Vec3 e = end.subtract(halfAcross);
        vertex(consumer, pose, a, 0.0F, 0.0F, r, g, b, alpha);
        vertex(consumer, pose, c, 1.0F, 0.0F, r, g, b, alpha);
        vertex(consumer, pose, d, 1.0F, 1.0F, r, g, b, alpha);
        vertex(consumer, pose, e, 0.0F, 1.0F, r, g, b, alpha);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 pos, float u, float v,
                               int r, int g, int b, int alpha) {
        consumer.addVertex(pose.pose(), (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor(r, g, b, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
