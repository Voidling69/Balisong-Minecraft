package com.example.balisong;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.lwjgl.glfw.GLFW;

public class BalisongClient implements ClientModInitializer {
    private static final float DURATION_MS = 5000f;
    private static final float HOLD_MS = 300f;

    // time, wrist, blade, handle A, handle B, finger grip (thumb, index, middle, ring, pinky), blade tilt
    private static final float[][] FRAMES = {
        {0.00f,   0, 180, 180, 180,  1f,  1f,  1f,  1f,  1f,   0},
        {0.06f, -25, 180, 180, -20, .8f,  1f, .1f,  0f,  0f,   0},  // bite handle flies up
        {0.12f,  25, 360, 180,   0, .1f,  1f,  0f,  0f,  0f,   0},  // blade swings out
        {0.18f, -35, 360, 180, 540,  0f,  1f, .5f, .2f,  0f,   0},  // handle rollover
        {0.24f,  20, 360, 180, 540,  1f,  1f,  1f,  1f,  1f,   0},  // catch
        {0.34f, -30, 360, 180, 540,  1f,  1f,  1f,  1f, .8f,  65},  // look at one side
        {0.44f, -38, 360, 180, 540,  1f,  1f,  1f,  1f, .8f,  50},
        {0.50f,  10, 360, 180, 180,  0f,  1f, .2f,  0f,  0f,  10},  // loose handle swings back
        {0.56f,  35, 720, 180, 180,  0f,  1f,  0f,  0f,  0f,   0},  // blade rollover
        {0.63f, -20, 720, 540, 180, .9f, .2f,  1f,  1f,  1f,   0},  // swap grip, other handle wraps
        {0.70f,  30, 720, 540, 540, .2f,  1f, .3f,  0f,  0f,   0},  // second handle follows
        {0.77f, -15, 1080, 540, 540, 0f,  1f,  0f,  0f,  0f, -30},  // aerial blade spin
        {0.85f,  22, 1080, 540, 540, 1f,  1f,  1f,  1f,  1f, -60},  // look at the other side
        {0.93f,  15, 1080, 540, 540, 1f,  1f,  1f,  1f,  1f, -45},
        {1.00f,   0, 1080, 540, 540, 1f,  1f,  1f,  1f,  1f,   0},
    };

    private static final int STEEL = 0xD8E0E8, EDGE = 0xF8FCFF, DARK = 0x30343C, ACCENT = 0x8A3FE8,
            GOLD = 0xE8B94A, SKIN = 0xC68E6A, NAIL = 0xE3B49A, SLEEVE = 0x0FA3A3;

    private record Face(Vector3f o, Vector3f u, Vector3f v, float depth, int color) {}

    private final List<Face> faces = new ArrayList<>();
    private static long start = -1;

    // Used by the mixin to hide the normal Minecraft hand.
    public static boolean isPlaying() {
        return start >= 0 && Util.getMillis() - start <= DURATION_MS + HOLD_MS;
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("balisong", "main"));
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.balisong.flip", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) start = Util.getMillis();
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("balisong", "knife"),
                (graphics, delta) -> render(graphics));
    }

    private void render(GuiGraphicsExtractor ctx) {
        if (start < 0) return;
        float elapsed = Util.getMillis() - start;
        if (elapsed > DURATION_MS + HOLD_MS) { start = -1; return; }

        float t = Math.min(elapsed / DURATION_MS, 1f);
        int i = 0;
        while (i < FRAMES.length - 2 && t > FRAMES[i + 1][0]) i++;
        float[] a = FRAMES[i], b = FRAMES[i + 1];
        float p = (t - a[0]) / (b[0] - a[0]);
        p = p * p * (3 - 2 * p);
        float[] f = new float[11];
        for (int n = 1; n < 11; n++) f[n] = a[n] + (b[n] - a[n]) * p;

        faces.clear();
        buildKnife(f);
        buildHand(f);
        faces.sort(Comparator.comparingDouble(Face::depth)); // far faces first

        float scale = ctx.guiHeight() / 180f;
        float slide = Math.max(0, 1 - elapsed / 150f) * 60; // rises into view
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(ctx.guiWidth() * 0.68f, ctx.guiHeight() * 0.64f + slide);
        m.scale(scale, scale);
        for (Face face : faces) {
            m.pushMatrix();
            m.mul(new Matrix3x2f(face.u.x / 64, -face.u.y / 64, face.v.x / 64, -face.v.y / 64,
                    face.o.x, -face.o.y));
            ctx.fill(0, 0, 64, 64, face.color);
            m.popMatrix();
        }
        m.popMatrix();
    }

    private void buildKnife(float[] f) {
        // curved blade, painted in small patches
        for (int n = 0; n < 14; n++) {
            float y = n * 3.2f;
            float width = n < 9 ? 7 : 7 - (n - 8) * 1.1f; // taper to the point
            for (int c = 0; c < 3; c++) {
                float off = -3 + width * c / 3f, next = y + 3.2f;
                Vector3f from = onKnife(f, f[2], curve(y) + off + width / 6, y);
                Vector3f to = onKnife(f, f[2], curve(next) + off + width / 6, next);
                limb(from, to, width / 3 + 0.15f, galaxy(c, n), 1);
            }
        }
        handle(f, f[3], -3f);
        handle(f, f[4], 3f);
        limb(onKnife(f, 0, -2, 0), onKnife(f, 0, 2, 0), 5, GOLD, 1); // pivot pin
    }

    private void handle(float[] f, float angle, float x) {
        for (int n = 0; n < 9; n++) {
            float y = -3 + n * 5.4f;
            int color = n == 0 || n == 8 ? STEEL : n % 2 == 0 ? 0x4A4458 : DARK;
            limb(onKnife(f, angle, x + curve(y), y), onKnife(f, angle, x + curve(y + 5.4f), y + 5.4f), 4, color, 1);
        }
    }

    private static float curve(float y) {
        return y * y / 230f;
    }

    // A point on the knife: hinge angle, then wrist, then the roll that shows each side.
    private Vector3f onKnife(float[] f, float angle, float x, float y) {
        return new Vector3f(x, y, 0)
                .rotateZ((float) -Math.toRadians(angle + f[1]))
                .rotateY((float) Math.toRadians(f[10]));
    }

    // Pink galaxy colouring: dark space, purple and pink clouds, a few stars.
    private static int galaxy(int c, int n) {
        if ((c * 37 + n * 17) % 13 == 0) return 0xFFE8FF;
        double cloud = Math.sin(n * 0.75 + c * 1.9) + Math.sin(n * 0.31 - c * 1.1 + 2);
        if (cloud > 1.0) return 0xFF77D4;
        if (cloud > 0.2) return 0xE0289E;
        if (cloud > -0.7) return 0x6B1C8F;
        return 0x1C0B2E;
    }

    private void buildHand(float[] f) {
        // forearm, sleeve and palm, set back to leave room for long fingers
        limb(v(42, -36, -8), v(52, -56, -8), 14, SKIN, 3);
        limb(v(52, -56, -8), v(80, -106, -8), 17, SLEEVE, 6);
        limb(v(36, -2, -9), v(42, -37, -9), 12, SKIN, 5);

        Vector3f tip = v(22, 22, 18).lerp(v(0, -9, 6), f[5]);
        finger(v(36, -10, -3), v(20, 4, 14), tip, 6.5f);

        for (int n = 0; n < 4; n++) {
            float grip = f[6 + n], y = -9 - n * 8;
            Vector3f end = v(-36, y + 18 - n * 6, -10).lerp(v(-8, y, 5), grip);
            Vector3f knuckle = v(0, y + 7, -14).lerp(v(2, y + 1, -17), grip);
            finger(v(34, y, -8), knuckle, end, n == 3 ? 4.5f : 5.5f);
        }
    }

    private void finger(Vector3f base, Vector3f joint, Vector3f tip, float width) {
        limb(base, joint, width, SKIN, 5);
        limb(joint, tip, width * 0.9f, SKIN, 5);
        Vector3f nail = new Vector3f(tip).lerp(joint, 0.15f);
        limb(nail, tip, width * 0.95f, NAIL, 1);
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    // A square-ish bar between two points.
    private void limb(Vector3f from, Vector3f to, float width, int color, int pieces) {
        Vector3f along = new Vector3f(to).sub(from);
        Vector3f side = new Vector3f(along).cross(0, 0, 1);
        if (side.lengthSquared() < 0.001f) side.set(1, 0, 0);
        side.normalize(width);
        Vector3f depth = new Vector3f(side).cross(along).normalize(width);
        Vector3f o = new Vector3f(from).sub(new Vector3f(side).add(depth).mul(0.5f));
        box(o, along, side, depth, color, pieces);
    }

    // Splits long boxes into pieces so overlapping parts sort correctly.
    private void box(Vector3f o, Vector3f along, Vector3f b, Vector3f c, int color, int pieces) {
        Vector3f step = new Vector3f(along).div(pieces);
        for (int n = 0; n < pieces; n++) {
            Vector3f p = new Vector3f(step).mul(n).add(o);
            Vector3f center = view(new Vector3f(step).add(b).add(c).mul(0.5f).add(p));
            Vector3f[] e = {step, b, c};
            for (int k = 0; k < 3; k++) {
                Vector3f u = e[(k + 1) % 3], w = e[(k + 2) % 3];
                face(p, u, w, center, color);
                face(new Vector3f(p).add(e[k]), u, w, center, color);
            }
        }
    }

    private void face(Vector3f origin, Vector3f edgeU, Vector3f edgeV, Vector3f center, int rgb) {
        Vector3f o = view(new Vector3f(origin)), u = view(new Vector3f(edgeU)), w = view(new Vector3f(edgeV));
        Vector3f mid = new Vector3f(u).add(w).mul(0.5f).add(o);
        Vector3f normal = new Vector3f(u).cross(w).normalize();
        if (normal.dot(new Vector3f(mid).sub(center)) < 0) normal.negate();
        if (normal.z <= 0.01f) return; // facing away

        // keep the winding the GUI renderer expects (screen y points down)
        if (-u.x * w.y + u.y * w.x < 0) { Vector3f swap = u; u = w; w = swap; }

        float light = 0.5f + 0.6f * Math.max(0, normal.dot(new Vector3f(-0.4f, 0.6f, 0.7f).normalize()));
        int r = Math.min(255, (int) ((rgb >> 16 & 255) * light));
        int g = Math.min(255, (int) ((rgb >> 8 & 255) * light));
        int bl = Math.min(255, (int) ((rgb & 255) * light));
        faces.add(new Face(o, u, w, mid.z, 0xFF000000 | r << 16 | g << 8 | bl));
    }

    // Fixed camera angle so you see the sides as well as the front.
    private static Vector3f view(Vector3f p) {
        return p.rotateY(-0.45f).rotateX(0.25f);
    }
}
