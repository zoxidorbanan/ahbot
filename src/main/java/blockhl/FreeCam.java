package blockhl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Свободная камера: персонаж стоит на месте, летает только вид. */
public final class FreeCam {
    public static boolean active;
    public static float yaw, pitch;
    private static Vec3 pos = Vec3.ZERO, prev = Vec3.ZERO;
    private static double speed = 0.5; // блоков за тик
    private static Object owner;       // персонаж, для которого включена камера

    private FreeCam() {}

    static void toggle(Minecraft mc) {
        if (mc.player == null) return;
        if (!active && !mc.hasSingleplayerServer()) return;
        active = !active;
        if (active) {
            owner = mc.player;
            pos = prev = mc.player.getEyePosition();
            yaw = mc.player.getYRot();
            pitch = mc.player.getXRot();
        }
        message("Freecam: " + (active ? "вкл, колёсико меняет скорость" : "выкл"));
    }

    static void tick(Minecraft mc) {
        if (!active) return;
        if (mc.player == null || mc.player != owner) { // выход из мира, смерть, другое измерение
            active = false;
            return;
        }
        Options o = mc.options;
        double forward = axis(o.keyUp.isDown(), o.keyDown.isDown());
        double left = axis(o.keyLeft.isDown(), o.keyRight.isDown());
        double up = axis(o.keyJump.isDown(), o.keyShift.isDown());
        double rad = yaw * Mth.DEG_TO_RAD;
        double sin = Math.sin(rad), cos = Math.cos(rad);
        Vec3 move = new Vec3(left * cos - forward * sin, up, forward * cos + left * sin);
        prev = pos;
        if (move.lengthSqr() > 0) pos = pos.add(move.normalize().scale(o.keySprint.isDown() ? speed * 2 : speed));
    }

    private static double axis(boolean plus, boolean minus) {
        return (plus ? 1 : 0) - (minus ? 1 : 0);
    }

    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = Mth.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
    }

    public static void scroll(double amount) {
        if (amount == 0) return;
        speed = Mth.clamp(speed * (amount > 0 ? 1.25 : 0.8), 0.05, 10);
        message(String.format("Скорость камеры: %.1f бл/с", speed * 20));
    }

    public static Vec3 position(float partial) {
        return prev.lerp(pos, partial);
    }

    public static Vec3 current() {
        return pos;
    }

    private static void message(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(s));
    }
}
