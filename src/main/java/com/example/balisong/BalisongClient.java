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
    private static final float DURATION_MS = 1600f;
    private static final float HOLD_MS = 600f;

    // time, wrist, blade, handle A, handle B, then finger grip (1 = closed): thumb, index, middle, ring, pinky
    private static final float[][] FRAMES = {
        {0.00f,   0, 180, 180, 180,  1f,  1f,  1f,  1f,  1f},
        {0.10f,   8, 180, 180, 165,  1f,  1f, .5f, .2f,  0f},  // pinky frees the latch
        {0.24f, -20, 180, 180,   0, .8f,  1f, .1f,  0f,  0f},  // bite handle swings up
        {0.42f,  20, 360, 180,   0, .2f,  1f,  0f,  0f,  0f},  // thumb lifts, blade flips
        {0.62f, -30, 360, 180, 540,  0f,  1f, .3f, .1f,  0f},  // handle wraps around
        {0.82f,  15, 720, 180, 540, .1f,  1f, .7f, .3f, .1f},  // blade spin
        {0.92f,  -6, 720, 180, 540,  1f,  1f,  1f, .8f, .5f},  // catch
        {1.00f,   0, 720, 180, 540,  1f,  1f,  1f,  1f,  1f},
    };

    private static final int STEEL = 0xD8E0E8, EDGE = 0xF8FCFF, DARK = 0x30343C, ACCENT = 0x8A3FE8,
            GOLD = 0xE8B94A, SKIN = 0xC68E6A, NAIL = 0xE3B49A, SLEEVE = 0x0FA3A3;

    private record Face(Vector3f o, Vector3f u, Vector3f v, float depth, int color) {}

    private final List<Face> faces = new ArrayList<>();
    private long start = -1;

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
        float[] f = new float[10];
        for (int n = 1; n < 10; n++) f[n] = a[n] + (b[n] - a[n]) * p;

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
        // blade: spine, bright edge, stepped point
        part(f, f[2], -3, 0, 4, 34, 1.2f, STEEL, 5);
        part(f, f[2], 1, 0, 2, 34, 1.0f, EDGE, 5);
        part(f, f[2], -3, 34, 4, 5, 1.2f, STEEL, 1);
        part(f, f[2], -3, 39, 2.5f, 4, 1.2f, STEEL, 1);
        handle(f, f[3], -5f);
        handle(f, f[4], 1f);
        part(f, 0, -2, -2, 4, 4, 5, GOLD, 1); // pivot pin
    }

    private void handle(float[] f, float angle, float x) {
        for (int n = 0; n < 8; n++) {
            int color = n == 0 || n == 7 ? GOLD : n % 2 == 0 ? ACCENT : DARK;
            part(f, angle, x, -3 + n * 6, 4, 6, 3.5f, color, 1);
        }
    }

    // A piece of the knife: a box hinged at the pivot, turned by its own angle and the wrist.
    private void part(float[] f, float angle, float x, float y, float w, float h, float d, int color, int pieces) {
        float turn = (float) -Math.toRadians(angle + f[1]);
        Vector3f o = new Vector3f(x, y, -d / 2).rotateZ(turn);
        Vector3f along = new Vector3f(0, h, 0).rotateZ(turn);
        Vector3f side = new Vector3f(w, 0, 0).rotateZ(turn);
        box(o, along, side, new Vector3f(0, 0, d), color, pieces);
    }

    private void buildHand(float[] f) {
        // forearm, sleeve and palm
        limb(v(22, -34, -8), v(32, -54, -8), 14, SKIN, 3);
        limb(v(32, -54, -8), v(58, -104, -8), 17, SLEEVE, 6);
        limb(v(17, -2, -9), v(22, -35, -9), 12, SKIN, 5);

        // thumb presses the front of the handle, lifts out of the way during the flip
        Vector3f tip = v(12, 12, 14).lerp(v(0, -9, 6), f[5]);
        finger(v(17, -8, -3), v(12, -2, 9), tip, 7);

        // index to pinky wrap from behind
        for (int n = 0; n < 4; n++) {
            float grip = f[6 + n], y = -9 - n * 8;
            Vector3f end = v(-20, y + 8 - n * 3, -10).lerp(v(-6, y, 4), grip);
            Vector3f knuckle = v(-4, y + 3, -10).lerp(v(-5, y, -8), grip);
            finger(v(15, y, -8), knuckle, end, n == 3 ? 5.5f : 6.5f);
        }
    }

    private void finger(Vector3f base, Vector3f joint, Vector3f tip, float width) {
        limb(base, joint, width, SKIN, 3);
        limb(joint, tip, width * 0.9f, SKIN, 2);
        Vector3f nail = new Vector3f(tip).lerp(joint, 0.2f);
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
