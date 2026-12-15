package com.example.aimassist;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Keyboard Aim Assist (client-side).
 *
 * While you hold attack, the camera is gently pulled toward the nearest
 * hostile mob or other player that is already close to your crosshair.
 * Press K (rebindable in Controls) to turn it on or off.
 *
 * Most multiplayer servers prohibit aim assist, so use it in singleplayer
 * or on servers that allow it.
 */
public class AimAssistMod implements ClientModInitializer {

    // ---- Tweak these ----
    private static final double RANGE = 4.0;          // blocks
    private static final double MAX_ANGLE_DEG = 35.0; // only assist targets this close to your crosshair
    private static final float STRENGTH = 0.12f;      // 0 = off, 1 = instant snap. 0.05-0.2 feels natural
    private static final float MAX_STEP_DEG = 4.0f;   // max degrees corrected per tick
    private static final boolean ONLY_WHILE_ATTACKING = true;
    private static final boolean TARGET_MOBS = true;
    private static final boolean TARGET_PLAYERS = true;
    // ---------------------

    private static boolean enabled = true;
    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aimassist.toggle",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_K,
                KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.literal("Aim Assist: " + (enabled ? "ON" : "OFF")), true);
            }
        }

        if (!enabled) return;
        // Mouse is only grabbed when no menu/screen is open.
        if (mc.player == null || mc.level == null || !mc.mouseHandler.isMouseGrabbed()) return;
        if (ONLY_WHILE_ATTACKING && !mc.options.keyAttack.isDown()) return;

        var self = mc.player;
        Vec3 eye = self.getEyePosition();

        AABB box = self.getBoundingBox().inflate(RANGE);
        List<LivingEntity> targets = mc.level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (e == self || !e.isAlive() || !e.isAttackable()) return false;
            if (e instanceof Player p) return TARGET_PLAYERS && !p.isSpectator();
            return TARGET_MOBS && e instanceof Enemy;
        });

        LivingEntity best = null;
        double bestAngle = MAX_ANGLE_DEG;
        float bestYaw = 0, bestPitch = 0;

        for (LivingEntity t : targets) {
            Vec3 d = t.getBoundingBox().getCenter().subtract(eye);
            if (d.length() > RANGE) continue;

            float wantYaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
            float wantPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));

            float dyaw = wrap(wantYaw - self.getYRot());
            float dpitch = wantPitch - self.getXRot();
            double angle = Math.hypot(dyaw, dpitch);

            if (angle < bestAngle) {
                bestAngle = angle;
                best = t;
                bestYaw = dyaw;
                bestPitch = dpitch;
            }
        }

        if (best == null) return;

        self.setYRot(self.getYRot() + clamp(bestYaw * STRENGTH, MAX_STEP_DEG));
        self.setXRot(Math.max(-90f, Math.min(90f, self.getXRot() + clamp(bestPitch * STRENGTH, MAX_STEP_DEG))));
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
