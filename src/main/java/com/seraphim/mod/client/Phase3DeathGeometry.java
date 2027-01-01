package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

// 第三阶段死亡终幕自定义几何特效（纯几何，不依赖贴图/粒子）：六翼残余黑金碎片 + 核心黑金闪光
final class Phase3DeathGeometry {
    private static final float TAU = (float) (Math.PI * 2.0D);
    private static final int SHARD_COUNT = 112;
    private static final int SPIKE_COUNT = 26;

    private Phase3DeathGeometry() {}

    static void render(SeraphimPhase3Entity entity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource) {
        float ticks = entity.getPhase3DeathTicks() + partialTick;
        renderWingShards(ticks, poseStack, bufferSource);
        renderCoreFlash(ticks, poseStack, bufferSource);
    }

    private static void renderWingShards(float ticks, PoseStack poseStack, MultiBufferSource bufferSource) {
        if (ticks < SeraphimStats.PHASE3_DEATH_SHARD_START - 4.0F) {
            return;
        }
        // BufferSource 使用同一个共享 ByteBufferBuilder，不同 RenderType 不能同时持有 consumer，
        // 必须每轮只取一种 RenderType 并写完该轮全部顶点，否则切换时前一个 BufferBuilder 会被提前 endBatch
        PoseStack.Pose pose = poseStack.last();
        renderWingShardPass(ticks, pose, bufferSource.getBuffer(RenderType.dragonRaysDepth()), false);
        renderWingShardPass(ticks, pose, bufferSource.getBuffer(RenderType.dragonRays()), true);
    }

    private static void renderWingShardPass(float ticks, PoseStack.Pose pose, VertexConsumer consumer,
                                            boolean glowPass) {
        float modelSink = shardSinkPixels(ticks) / 16.0F;
        for (int i = 0; i < SHARD_COUNT; ++i) {
            float h1 = hash(i, 1);
            float h2 = hash(i, 2);
            float h3 = hash(i, 3);
            float h4 = hash(i, 4);
            float h5 = hash(i, 5);
            float h6 = hash(i, 6);
            float h7 = hash(i, 7);
            float h8 = hash(i, 8);
            int tier = Math.min(2, (int) (h4 * 3.0F));
            int side = (i & 1) == 0 ? 1 : -1;

            // 碎片生成与对应层翅膀消散时间窗一致（下层 84 刻 → 上层 100 刻起，持续约 2 秒）
            int tierStart = tier == 0 ? SeraphimStats.PHASE3_DEATH_WING_LOWER_START
                    : tier == 1 ? SeraphimStats.PHASE3_DEATH_WING_MIDDLE_START
                    : SeraphimStats.PHASE3_DEATH_WING_UPPER_START;
            float birth = tierStart + h1 * 42.0F - 4.0F;
            float life = 24.0F + h2 * 14.0F;
            float age = ticks - birth;
            if (age < 0.0F || age > life || ticks > SeraphimStats.PHASE3_DEATH_SHARD_END + 36) {
                continue;
            }
            float age01 = age / life;
            float fadeIn = Mth.clamp(age / 3.0F, 0.0F, 1.0F);
            float fadeOut = 1.0F - age01;
            float fade = fadeIn * fadeOut * fadeOut;
            int alpha = Mth.clamp((int) (fade * 255.0F), 0, 255);
            if (alpha <= 2) {
                continue;
            }

            // 起始位置沿对应翼层空间分布：越靠外侧翼越远、越靠上层越高
            float baseY = tier == 0 ? 2.78F : tier == 1 ? 3.10F : 3.46F;
            float baseZ = tier == 0 ? 0.45F : tier == 1 ? 0.28F : 0.10F;
            float startX = side * (0.85F + h3 * 2.45F);
            float startY = baseY + h5 * 1.05F;
            float startZ = baseZ + (h6 - 0.5F) * 1.1F;
            float drift = age;
            float px = startX + side * (0.010F + h6 * 0.016F) * drift;
            float py = startY + (0.012F + h5 * 0.022F) * drift - modelSink * 0.35F * age01;
            float pz = startZ + (h7 - 0.5F) * 0.022F * drift;

            float size = (0.10F + 0.13F * h7) * (1.0F - 0.5F * age01);
            float len = size * (1.6F + h8 * 0.9F);
            float spin = age * (0.16F + h2 * 0.14F) * side + h3 * TAU;
            float cos = Mth.cos(spin);
            float sin = Mth.sin(spin);
            float ux = cos * size;
            float uz = sin * size;
            float vx = -sin * size * 0.7F;
            float vz = cos * size * 0.7F;
            // 沿外上方拉长的菱形碎片：顶点在上下、短轴在旋转后的水平两向
            float topY = len;
            float bottomY = -len * 0.75F;

            if (glowPass) {
                int glowColor = argb(alpha, 255, 214, 118);
                octahedron(consumer, pose, px, py, pz, ux * 0.8F, 0.0F, uz * 0.8F, vx * 0.8F, 0.0F, vz * 0.8F,
                        0.0F, topY * 0.9F, 0.0F, 0.0F, bottomY * 0.9F, 0.0F, glowColor, 1.0F);
            } else {
                int outerColor = shardColor(i, alpha);
                octahedron(consumer, pose, px, py, pz, ux, 0.0F, uz, vx, 0.0F, vz,
                        0.0F, topY, 0.0F, 0.0F, bottomY, 0.0F, outerColor, 0.75F);
            }
        }
    }

    private static void renderCoreFlash(float ticks, PoseStack poseStack, MultiBufferSource bufferSource) {
        float start = SeraphimStats.PHASE3_DEATH_CORE_FLASH_START;
        float end = SeraphimStats.PHASE3_DEATH_CORE_FLASH_END;
        if (ticks <= start || ticks >= end + 4.0F) {
            return;
        }
        float raw = Mth.clamp((ticks - start) / (end - start), 0.0F, 1.0F);
        float fadeIn = smoothstep(0.0F, 0.26F, raw);
        float fadeOut = 1.0F - smoothstep(0.70F, 1.0F, raw);
        float env = fadeIn * fadeOut;
        if (env <= 0.002F) {
            return;
        }
        float age = ticks - start;
        float pulse = 0.80F + 0.20F * Mth.sin(age * 1.85F);
        float expand = 0.50F + 2.35F * smoothstep(0.0F, 0.88F, raw);
        float rot = age * 0.055F;

        poseStack.pushPose();
        // 核心位于胸腔中心（模型局部 0, 52 像素, 0），同步跟随死亡动画中身体的下沉位移
        poseStack.translate(0.0F, 3.25F - bodySinkPixels(ticks) / 16.0F, 0.0F);
        PoseStack.Pose pose = poseStack.last();
        renderCoreFlashPass(pose, env, expand, pulse, age, rot, true,
                bufferSource.getBuffer(RenderType.dragonRays()));
        renderCoreFlashPass(pose, env, expand, pulse, age, rot, false,
                bufferSource.getBuffer(RenderType.dragonRaysDepth()));
        poseStack.popPose();
    }

    private static void renderCoreFlashPass(PoseStack.Pose pose, float env, float expand, float pulse,
                                            float age, float rot, boolean glowPass, VertexConsumer consumer) {
        float shell = expand * 0.42F * pulse;
        if (glowPass) {
            // 外层黑金外壳（暗铜）脉冲八面体
            int shellColor = argb((int) (env * 210.0F), 116, 72, 18);
            octahedron(consumer, pose, 0.0F, 0.0F, 0.0F,
                    shell, 0.0F, 0.0F, 0.0F, shell * 1.15F, 0.0F, 0.0F, 0.0F, shell,
                    0.0F, 0.0F, -shell, shellColor, 1.0F);
        } else {
            // 中层金 + 内层炽白核心
            float mid = shell * 0.68F;
            int midColor = argb((int) (env * 245.0F), 255, 196, 76);
            octahedron(consumer, pose, 0.0F, 0.0F, 0.0F,
                    mid, 0.0F, 0.0F, 0.0F, mid * 1.15F, 0.0F, 0.0F, 0.0F, mid,
                    0.0F, 0.0F, -mid, midColor, 1.0F);
            float inner = mid * 0.56F;
            int innerColor = argb((int) (env * 255.0F), 255, 247, 214);
            octahedron(consumer, pose, 0.0F, 0.0F, 0.0F,
                    inner, 0.0F, 0.0F, 0.0F, inner * 1.15F, 0.0F, 0.0F, 0.0F, inner,
                    0.0F, 0.0F, -inner, innerColor, 1.0F);
        }

        // 黑金放射尖刺：暗铜与金色交替，随时间旋转与闪烁
        for (int i = 0; i < SPIKE_COUNT; ++i) {
            float h1 = hash(i, 21);
            float h2 = hash(i, 22);
            float h3 = hash(i, 23);
            float h4 = hash(i, 24);
            float theta = (i + h1 * 0.85F) / SPIKE_COUNT * TAU + rot + h4 * 0.6F;
            float phi = (h2 - 0.5F) * 1.55F;
            float dirX = Mth.cos(theta) * Mth.cos(phi);
            float dirY = Mth.sin(phi);
            float dirZ = Mth.sin(theta) * Mth.cos(phi);
            float flicker = 0.62F + 0.38F * Mth.sin(age * 1.35F + i * 1.73F);
            float length = (0.95F + 2.55F * h3) * expand * flicker;
            float width = (0.075F + 0.105F * h1) * (0.55F + 0.55F * env) * pulse;
            float baseDist = 0.14F + 0.10F * pulse;

            // 构造与方向正交的两个轴
            float ux;
            float uy;
            float uz;
            if (Math.abs(dirY) > 0.92F) {
                ux = 1.0F;
                uy = 0.0F;
                uz = 0.0F;
            } else {
                float inv = 1.0F / (float) Math.sqrt(dirX * dirX + dirY * dirY);
                // cross(dir, (0,1,0)) 的归一化
                ux = dirZ * inv;
                uy = 0.0F;
                uz = -dirX * inv;
            }
            // v = cross(dir, u)
            float vx = dirY * uz - dirZ * uy;
            float vy = dirZ * ux - dirX * uz;
            float vz = dirX * uy - dirY * ux;

            float bx = dirX * baseDist;
            float by = dirY * baseDist;
            float bz = dirZ * baseDist;
            float tipX = dirX * (baseDist + length);
            float tipY = dirY * (baseDist + length);
            float tipZ = dirZ * (baseDist + length);

            if (glowPass) {
                int color = switch (i % 5) {
                    case 0, 1 -> argb((int) (env * 235.0F), 255, 210, 92);
                    case 2 -> argb((int) (env * 250.0F), 255, 246, 206);
                    case 3 -> argb((int) (env * 210.0F), 124, 78, 18);
                    default -> argb((int) (env * 190.0F), 60, 36, 10);
                };
                spike(consumer, pose, bx, by, bz, tipX, tipY, tipZ,
                        ux * width, uy * width, uz * width, vx * width, vy * width, vz * width, color);
            } else if ((i & 1) == 0) {
                // 细长炽金实心刺增强冲刺感
                int crisp = argb((int) (env * 235.0F), 255, 224, 138);
                spike(consumer, pose, bx, by, bz, tipX, tipY, tipZ,
                        ux * width * 0.45F, uy * width * 0.45F, uz * width * 0.45F,
                        vx * width * 0.45F, vy * width * 0.45F, vz * width * 0.45F, crisp);
            }
        }
    }

    // 八面体：±w 为上下尖顶，±u/±v 为四个环顶点；根据 colorScale 调整最终顶点色亮度
    private static void octahedron(VertexConsumer consumer, PoseStack.Pose pose,
                                   float cx, float cy, float cz,
                                   float ux, float uy, float uz,
                                   float vx, float vy, float vz,
                                   float twx, float twy, float twz,
                                   float bwx, float bwy, float bwz,
                                   int color, float colorScale) {
        float nx = -ux, ny = -uy, nz = -uz;
        float mvx = -vx, mvy = -vy, mvz = -vz;
        // 环：+u, +v, -u, -v
        ringFan(consumer, pose, cx, cy, cz, twx, twy, twz,
                ux, uy, uz, vx, vy, vz, nx, ny, nz, mvx, mvy, mvz, color, colorScale);
        ringFan(consumer, pose, cx, cy, cz, bwx, bwy, bwz,
                vx, vy, vz, ux, uy, uz, mvx, mvy, mvz, nx, ny, nz, color, colorScale);
    }

    private static void ringFan(VertexConsumer consumer, PoseStack.Pose pose,
                                float cx, float cy, float cz,
                                float apexX, float apexY, float apexZ,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                int color, float colorScale) {
        int c = modulate(color, colorScale);
        tri(consumer, pose, cx + apexX, cy + apexY, cz + apexZ, cx + x0, cy + y0, cz + z0, cx + x1, cy + y1, cz + z1, c);
        tri(consumer, pose, cx + apexX, cy + apexY, cz + apexZ, cx + x1, cy + y1, cz + z1, cx + x2, cy + y2, cz + z2, c);
        tri(consumer, pose, cx + apexX, cy + apexY, cz + apexZ, cx + x2, cy + y2, cz + z2, cx + x3, cy + y3, cz + z3, c);
        tri(consumer, pose, cx + apexX, cy + apexY, cz + apexZ, cx + x3, cy + y3, cz + z3, cx + x0, cy + y0, cz + z0, c);
    }

    // 四棱锥尖刺：底环中心 base、四向偏移 u/v，尖端 tip
    private static void spike(VertexConsumer consumer, PoseStack.Pose pose,
                              float bx, float by, float bz,
                              float tx, float ty, float tz,
                              float ux, float uy, float uz,
                              float vx, float vy, float vz,
                              int color) {
        float p0x = bx + ux, p0y = by + uy, p0z = bz + uz;
        float p1x = bx + vx, p1y = by + vy, p1z = bz + vz;
        float p2x = bx - ux, p2y = by - uy, p2z = bz - uz;
        float p3x = bx - vx, p3y = by - vy, p3z = bz - vz;
        tri(consumer, pose, p0x, p0y, p0z, p1x, p1y, p1z, tx, ty, tz, color);
        tri(consumer, pose, p1x, p1y, p1z, p2x, p2y, p2z, tx, ty, tz, color);
        tri(consumer, pose, p2x, p2y, p2z, p3x, p3y, p3z, tx, ty, tz, color);
        tri(consumer, pose, p3x, p3y, p3z, p0x, p0y, p0z, tx, ty, tz, color);
    }

    private static void tri(VertexConsumer consumer, PoseStack.Pose pose,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2,
                            float x3, float y3, float z3, int color) {
        consumer.addVertex(pose, x1, y1, z1).setColor(color);
        consumer.addVertex(pose, x2, y2, z2).setColor(color);
        consumer.addVertex(pose, x3, y3, z3).setColor(color);
    }

    private static float shardSinkPixels(float ticks) {
        return bodySinkPixels(ticks);
    }

    // 与 phase3_death 中 bb_main / Seraphim_Phase1_V6 的 position 关键帧保持一致（像素）
    private static float bodySinkPixels(float ticks) {
        float t = ticks / 20.0F;
        float[][] keys = {
                {0.0F, 0.0F}, {2.2F, 0.0F}, {2.75F, 1.2F}, {3.35F, -2.6F},
                {4.0F, -1.8F}, {6.2F, -10.0F}, {8.0F, -26.0F}
        };
        if (t <= keys[0][0]) {
            return keys[0][1];
        }
        for (int i = 1; i < keys.length; ++i) {
            if (t <= keys[i][0]) {
                float span = keys[i][0] - keys[i - 1][0];
                float local = span <= 0.0F ? 0.0F : (t - keys[i - 1][0]) / span;
                return Mth.lerp(local, keys[i - 1][1], keys[i][1]);
            }
        }
        return keys[keys.length - 1][1];
    }

    private static int shardColor(int index, int alpha) {
        return switch (index % 4) {
            case 0, 1 -> argb(alpha, 255, 206, 92);
            case 2 -> argb(alpha, 255, 242, 198);
            default -> index % 8 == 3 ? argb(alpha, 122, 76, 18) : argb(alpha, 64, 38, 10);
        };
    }

    private static int modulate(int argb, float scale) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * scale));
        int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * scale));
        int b = Math.min(255, Math.round((argb & 0xFF) * scale));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int argb(int alpha, int red, int green, int blue) {
        int a = Mth.clamp(alpha, 0, 255);
        return (a << 24) | (Mth.clamp(red, 0, 255) << 16) | (Mth.clamp(green, 0, 255) << 8)
                | Mth.clamp(blue, 0, 255);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float hash(int index, int salt) {
        float value = Mth.sin(index * 12.9898F + salt * 78.233F) * 43758.5453F;
        return value - Mth.floor(value);
    }
}
