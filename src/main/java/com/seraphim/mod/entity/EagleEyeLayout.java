package com.seraphim.mod.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

// 「鹰首·万目天视」共享布局与同步编码：36 只眼睛的三环位置/朝向、模型局部↔世界坐标、注视与射线数据
// 布局坐标与 seraphim_phase3.geo.json 模型局部坐标一致（单位：格，原点在实体脚底）
public final class EagleEyeLayout {
    public static final int RING_COUNT = 3;
    public static final int[] RING_EYE_COUNTS = {8, 12, 16};
    public static final int TOTAL_EYES = 36;

    // 鹰头骨骼 head_right 的渲染模型空间中心：GeckoLib 将 geo 原始 x 镜像（渲染 x = -geoX/16），
    // geo 原始头主盒 x[-34.68,-19.32] → 渲染 x[1.2075,2.1675]（中心 +27/16），y 中心约 71.96/16，z≈0
    public static final float HEAD_CENTER_X = 27.0F / 16.0F;
    public static final float HEAD_CENTER_Y = 71.96F / 16.0F;
    public static final float HEAD_CENTER_Z = 0.0F;
    public static final float HEAD_PIVOT_Y = 63.0F / 16.0F;

    // 眼轮中心位于鹰头后方（模型 +Z 为头后方，不遮挡三个头部正面轮廓）
    public static final float WHEEL_CENTER_X = HEAD_CENTER_X;
    public static final float WHEEL_CENTER_Y = 4.62F;
    public static final float WHEEL_CENTER_Z = 0.78F;

    // 三环半径（格）与向后层次（+Z 为头后方）、每眼径向朝外倾斜量
    public static final float[] RING_RADIUS = {0.86F, 1.56F, 2.36F};
    public static final float[] RING_Z_OFFSET = {0.0F, 0.26F, 0.54F};
    public static final float[] RING_RADIAL_TILT = {0.10F, 0.22F, 0.34F};

    // 单只眼睛几何尺寸（局部：-Z 朝前，XY 为眼球平面）
    public static final float EYE_RADIUS_X = 0.235F;
    public static final float EYE_RADIUS_Y = 0.170F;
    public static final float EYE_DEPTH = 0.095F;
    public static final float PUPIL_MAX_SHIFT = 0.038F;

    // 鹰头原眼发光几何锚点（位于鹰头正面两侧）
    public static final float ORIGINAL_EYE_OFFSET_X = 0.36F;
    public static final float ORIGINAL_EYE_Y = 4.52F;
    public static final float ORIGINAL_EYE_Z = -0.44F;

    // 每只眼睛的模型局部中心、环信息与正交基（X=右、Y=上、Z=后；-Z 为眼睛正面朝向）
    public static final float[] EYE_X = new float[TOTAL_EYES];
    public static final float[] EYE_Y = new float[TOTAL_EYES];
    public static final float[] EYE_Z = new float[TOTAL_EYES];
    public static final float[] RIGHT_X = new float[TOTAL_EYES];
    public static final float[] RIGHT_Y = new float[TOTAL_EYES];
    public static final float[] RIGHT_Z = new float[TOTAL_EYES];
    public static final float[] UP_X = new float[TOTAL_EYES];
    public static final float[] UP_Y = new float[TOTAL_EYES];
    public static final float[] UP_Z = new float[TOTAL_EYES];
    public static final float[] BACK_X = new float[TOTAL_EYES];
    public static final float[] BACK_Y = new float[TOTAL_EYES];
    public static final float[] BACK_Z = new float[TOTAL_EYES];
    public static final int[] EYE_RING = new int[TOTAL_EYES];
    public static final int[] EYE_LOCAL_INDEX = new int[TOTAL_EYES];
    public static final float[] EYE_ANGLE = new float[TOTAL_EYES];

    static {
        int eye = 0;
        for (int ring = 0; ring < RING_COUNT; ++ring) {
            int count = RING_EYE_COUNTS[ring];
            for (int j = 0; j < count; ++j) {
                double angle = Math.PI * 2.0D * j / count + ring * 0.31D;
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                float radius = RING_RADIUS[ring];
                EYE_X[eye] = WHEEL_CENTER_X + (float) (cos * radius);
                EYE_Y[eye] = WHEEL_CENTER_Y + (float) (sin * radius);
                EYE_Z[eye] = WHEEL_CENTER_Z + RING_Z_OFFSET[ring] + (float) (Math.sin(angle * 3.0D + ring) * 0.035D);
                EYE_RING[eye] = ring;
                EYE_LOCAL_INDEX[eye] = j;
                EYE_ANGLE[eye] = (float) angle;

                // 眼睛正面法线 = 朝前(0,0,-1) 与径向朝外倾斜的合成；后轴 back = -normal
                float nx = (float) (cos * RING_RADIAL_TILT[ring]);
                float ny = (float) (sin * RING_RADIAL_TILT[ring]);
                float nz = -1.0F;
                float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                float bx = -nx / nLen;
                float by = -ny / nLen;
                float bz = -nz / nLen;
                // right = normalize(up × back)，up' = back × right
                float rx = bz;
                float ry = 0.0F;
                float rz = -bx;
                float rLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
                if (rLen < 1.0E-4F) {
                    rx = 1.0F;
                    ry = 0.0F;
                    rz = 0.0F;
                    rLen = 1.0F;
                }
                rx /= rLen;
                ry /= rLen;
                rz /= rLen;
                float ux = by * rz - bz * ry;
                float uy = bz * rx - bx * rz;
                float uz = bx * ry - by * rx;
                BACK_X[eye] = bx;
                BACK_Y[eye] = by;
                BACK_Z[eye] = bz;
                RIGHT_X[eye] = rx;
                RIGHT_Y[eye] = ry;
                RIGHT_Z[eye] = rz;
                UP_X[eye] = ux;
                UP_Y[eye] = uy;
                UP_Z[eye] = uz;
                ++eye;
            }
        }
    }

    private EagleEyeLayout() {}

    public static Vec3 eyeCenterModel(int eye) {
        return new Vec3(EYE_X[eye], EYE_Y[eye], EYE_Z[eye]);
    }

    public static Vec3 wheelCenterWorld(SeraphimPhase3Entity entity) {
        return modelToWorld(entity, WHEEL_CENTER_X, WHEEL_CENTER_Y, WHEEL_CENTER_Z);
    }

    public static Vec3 eyeCenterWorld(SeraphimPhase3Entity entity, int eye) {
        return modelToWorld(entity, EYE_X[eye], EYE_Y[eye], EYE_Z[eye]);
    }

    // 玩家鹰面头颅施法：以玩家眼睛位置作为眼轮中心（局部 WHEEL_CENTER 对应点），眼轮朝向跟随玩家水平视角；
    // 与 PlayerEagleEyeCastRenderer 的渲染矩阵严格互逆，保证眼睛位置/射线起点与客户端视觉一致
    public static Vec3 playerEyeCenterWorld(Entity caster, int eye) {
        Vec3 eyePos = caster.getEyePosition();
        double dx = EYE_X[eye] - WHEEL_CENTER_X;
        double dy = EYE_Y[eye] - WHEEL_CENTER_Y;
        double dz = EYE_Z[eye] - WHEEL_CENTER_Z;
        double radians = Math.toRadians(caster.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double worldX = -dx * cos + dz * sin;
        double worldZ = -dx * sin - dz * cos;
        return new Vec3(eyePos.x + worldX, eyePos.y + dy, eyePos.z + worldZ);
    }

    // 模型局部坐标 → 世界坐标（与第三阶段模型渲染朝向一致：模型 +X 对应世界 -X，前方为局部 -Z）
    public static Vec3 modelToWorld(SeraphimPhase3Entity entity, double localX, double localY, double localZ) {
        double radians = Math.toRadians(entity.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double worldX = -localX * cos + localZ * sin;
        double worldZ = -localX * sin - localZ * cos;
        return new Vec3(entity.getX() + worldX, entity.getY() + localY, entity.getZ() + worldZ);
    }

    // 世界方向向量 → 模型局部方向向量
    public static Vec3 worldToModelDirection(float yawDegrees, Vec3 worldDirection) {
        double radians = Math.toRadians(yawDegrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double lx = -cos * worldDirection.x - sin * worldDirection.z;
        double lz = sin * worldDirection.x - cos * worldDirection.z;
        return new Vec3(lx, worldDirection.y, lz);
    }

    public static float gazeYawDegrees(Vec3 localDirection) {
        return (float) Math.toDegrees(Math.atan2(localDirection.x, -localDirection.z));
    }

    public static float gazePitchDegrees(Vec3 localDirection) {
        double horizontal = Math.sqrt(localDirection.x * localDirection.x + localDirection.z * localDirection.z);
        return (float) Math.toDegrees(Math.atan2(localDirection.y, Math.max(horizontal, 1.0E-5D)));
    }

    // 以“向上为正 pitch”的局部方向（与 gazePitchDegrees 互逆）
    public static Vec3 directionFromGaze(float yawDegrees, float pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        double cp = Math.cos(pitch);
        return new Vec3(Math.sin(yaw) * cp, Math.sin(pitch), -Math.cos(yaw) * cp);
    }

    // ===== 同步数据：每眼注视模式与角度（mode 0=自主扫描 1=跟踪 2=已锁定） =====
    public static final class EyeGaze {
        public int mode;
        public float yaw;
        public float pitch;

        public void set(int mode, float yaw, float pitch) {
            this.mode = mode;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    public static String encodeGaze(EyeGaze[] eyes) {
        if (eyes == null || eyes.length != TOTAL_EYES) {
            return "";
        }
        StringBuilder builder = new StringBuilder(TOTAL_EYES * 12);
        for (int i = 0; i < TOTAL_EYES; ++i) {
            if (i > 0) {
                builder.append('|');
            }
            EyeGaze gaze = eyes[i];
            builder.append(gaze.mode).append(':')
                    .append(Math.round(gaze.yaw * 10.0F)).append(':')
                    .append(Math.round(gaze.pitch * 10.0F));
        }
        return builder.toString();
    }

    public static void decodeGaze(String encoded, EyeGaze[] out) {
        if (out == null || out.length != TOTAL_EYES) {
            return;
        }
        for (EyeGaze gaze : out) {
            gaze.set(0, 0.0F, 0.0F);
        }
        if (encoded == null || encoded.isEmpty()) {
            return;
        }
        String[] parts = encoded.split("\\|");
        int limit = Math.min(parts.length, TOTAL_EYES);
        for (int i = 0; i < limit; ++i) {
            String[] fields = parts[i].split(":");
            if (fields.length < 3) {
                continue;
            }
            try {
                out[i].mode = Integer.parseInt(fields[0]);
                out[i].yaw = Integer.parseInt(fields[1]) / 10.0F;
                out[i].pitch = Integer.parseInt(fields[2]) / 10.0F;
            } catch (NumberFormatException ignored) {
                out[i].set(0, 0.0F, 0.0F);
            }
        }
    }

    // ===== 同步数据：单次齐射的射线视觉事件（起点为对应眼睛当前瞳孔，终点为世界坐标） =====
    public record RayVisual(int startTick, int eyeIndex, double endX, double endY, double endZ) {}

    public static String encodeRays(int startTick, List<RayVisual> rays) {
        StringBuilder builder = new StringBuilder(32 + rays.size() * 28);
        builder.append(startTick);
        for (RayVisual ray : rays) {
            builder.append('|').append(ray.eyeIndex()).append(':')
                    .append(Math.round(ray.endX() * 100.0D)).append(':')
                    .append(Math.round(ray.endY() * 100.0D)).append(':')
                    .append(Math.round(ray.endZ() * 100.0D));
        }
        return builder.toString();
    }

    public static List<RayVisual> decodeRays(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return List.of();
        }
        String[] parts = encoded.split("\\|");
        if (parts.length < 2) {
            return List.of();
        }
        int startTick;
        try {
            startTick = Integer.parseInt(parts[0]);
        } catch (NumberFormatException ex) {
            return List.of();
        }
        List<RayVisual> rays = new ArrayList<>(parts.length - 1);
        for (int i = 1; i < parts.length; ++i) {
            String[] fields = parts[i].split(":");
            if (fields.length < 4) {
                continue;
            }
            try {
                rays.add(new RayVisual(startTick, Integer.parseInt(fields[0]),
                        Integer.parseInt(fields[1]) / 100.0D,
                        Integer.parseInt(fields[2]) / 100.0D,
                        Integer.parseInt(fields[3]) / 100.0D));
            } catch (NumberFormatException ignored) {
                // 跳过损坏字段
            }
        }
        return rays;
    }
}
