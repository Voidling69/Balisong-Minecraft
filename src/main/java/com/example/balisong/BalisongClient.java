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
import org.lwjgl.glfw.GLFW;

public class BalisongClient implements ClientModInitializer {
    private static final float DURATION_MS = 1400f;
    private static final float HOLD_MS = 500f;

    // {time 0..1, wrist, blade, handle A, handle B} in degrees. 0 = pointing up.
    private static final float[][] FRAMES = {
        {0.00f,   0, 180, 180, 180},  // closed
        {0.18f, -20, 180, 180,   0},  // one handle swings up
        {0.38f,  20, 360, 180,   0},  // blade flips out
        {0.58f, -30, 360, 180, 540},  // handle wraps around
        {0.82f,  15, 720, 180, 540},  // blade spin
        {1.00f,   0, 720, 180, 540},  // open
    };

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
        p = p * p * (3 - 2 * p); // smooth easing
        float[] v = new float[5];
        for (int n = 1; n < 5; n++) v[n] = a[n] + (b[n] - a[n]) * p;

        var m = ctx.pose();
        m.pushMatrix();
        m.translate(ctx.guiWidth() * 0.72f, ctx.guiHeight() * 0.68f);
        m.scale(1.5f, 1.5f);
        rotate(ctx, v[1]);

        // blade (drawn first so the closed handles cover it)
        m.pushMatrix();
        rotate(ctx, v[2]);
        ctx.fill(-3, -36, 3, 2, 0xFFC9D1D9);
        ctx.fill(-3, -41, 1, -36, 0xFFC9D1D9);
        ctx.fill(-3, -45, -1, -41, 0xFFC9D1D9);
        ctx.fill(-1, -36, 0, 0, 0xFF7D8791);
        m.popMatrix();

        handle(ctx, v[3], -5);
        handle(ctx, v[4], 1);
        ctx.fill(-2, -2, 2, 2, 0xFFFFD45A); // pivot
        m.popMatrix();
    }

    private void handle(GuiGraphicsExtractor ctx, float angle, int x) {
        ctx.pose().pushMatrix();
        rotate(ctx, angle);
        ctx.fill(x, -46, x + 4, 3, 0xFF2B2F36);
        for (int y = -39; y < -6; y += 9) ctx.fill(x + 1, y, x + 3, y + 5, 0xFF8A2BE2);
        ctx.pose().popMatrix();
    }

    private void rotate(GuiGraphicsExtractor ctx, float degrees) {
        ctx.pose().rotate((float) Math.toRadians(degrees));
    }
}
