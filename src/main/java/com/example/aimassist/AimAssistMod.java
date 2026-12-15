package com.example.aimassist;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Keyboard Aim Assist (client-side).
 *
 * While you hold attack, the camera is gently pulled toward the nearest
 * hostile mob that is already close to your crosshair. Nothing is sent to the
 * server except your normal look direction, but most multiplayer servers
 * prohibit aim assist, so use it in singleplayer or on servers that allow it.
 */
public class AimAssistMod implements ClientModInitializer {

    // ---- Tweak these ----
    private static final double RANGE = 4.0;          // blocks
    private static final double MAX_ANGLE_DEG = 35.0; // only assist targets this close to your crosshair
    private static final float STRENGTH = 0.12f;      // 0 = off, 1 = instant snap. 0.05-0.2 feels natural
    private static final float MAX_STEP_DEG = 4.0f;   // max degrees corrected per tick
    private static final boolean ONLY_WHILE_ATTACKING = true;
    // ---------------------

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        // Mouse is only grabbed when no menu/screen is open.
        if (mc.player == null || mc.level == null || !mc.mouseHandler.isMouseGrabbed()) return;
        if (ONLY_WHILE_ATTACKING && !mc.options.keyAttack.isDown()) return;

        var player = mc.player;
        Vec3 eye = player.getEyePosition();

        AABB box = player.getBoundingBox().inflate(RANGE);
        List<Mob> mobs = mc.level.getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && m.isAttackable() && m instanceof Enemy);

        Mob best = null;
        double bestAngle = MAX_ANGLE_DEG;
        float bestYaw = 0, bestPitch = 0;

        for (Mob m : mobs) {
            Vec3 target = m.getBoundingBox().getCenter();
            Vec3 d = target.subtract(eye);
            if (d.length() > RANGE) continue;

            float wantYaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
            float wantPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));

            float dyaw = wrap(wantYaw - player.getYRot());
            float dpitch = wantPitch - player.getXRot();
            double angle = Math.hypot(dyaw, dpitch);

            if (angle < bestAngle) {
                bestAngle = angle;
                best = m;
                bestYaw = dyaw;
                bestPitch = dpitch;
            }
        }

        if (best == null) return;

        float stepYaw = clamp(bestYaw * STRENGTH, MAX_STEP_DEG);
        float stepPitch = clamp(bestPitch * STRENGTH, MAX_STEP_DEG);

        player.setYRot(player.getYRot() + stepYaw);
        player.setXRot(Math.max(-90f, Math.min(90f, player.getXRot() + stepPitch)));
    }

    private static float wrap(float deg) {
        deg %= 360f;
        if (deg >= 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    private static float clamp(float v, float max) {
        return Math.max(-max, Math.min(max, v));
    }
}
