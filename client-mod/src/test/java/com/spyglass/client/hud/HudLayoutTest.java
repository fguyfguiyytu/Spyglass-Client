package com.spyglass.client.hud;

import com.spyglass.client.hud.components.ArmorHud;
import com.spyglass.client.hud.components.CoordinatesHud;
import com.spyglass.client.hud.components.CpsHud;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.hud.components.FpsHud;
import com.spyglass.client.hud.components.KeystrokesHud;
import com.spyglass.client.hud.components.PingHud;
import com.spyglass.client.hud.components.PotionHud;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Pure layout checks across scaled-GUI viewports produced by different
 * framebuffer resolutions, GUI scale factors and aspect ratios. No GL context
 * is required. Base sizes are representative worst cases for the eight
 * redesigned built-ins, including a full seven-effect Potion HUD and four
 * armor pieces of the modern 16px icon strip.
 */
public class HudLayoutTest {
    private static final float TOLERANCE = 0.001F;

    @Test
    public void builtinSlotsStayInsideCommonGuiViewportsWithoutOverlapping() {
        Map<String, HUDComponent> components = new LinkedHashMap<String, HUDComponent>();
        components.put("fps", new FpsHud());
        components.put("cps", new CpsHud());
        components.put("ping", new PingHud());
        components.put("coordinates", new CoordinatesHud());
        components.put("keystrokes", new KeystrokesHud());
        components.put("armor", new ArmorHud());
        components.put("potion", new PotionHud());
        components.put("crosshair", new CrosshairHud());

        Map<String, float[]> representativeSizes = new LinkedHashMap<String, float[]>();
        representativeSizes.put("fps", new float[]{56, 18});
        representativeSizes.put("cps", new float[]{74, 18});
        representativeSizes.put("ping", new float[]{64, 18});
        representativeSizes.put("coordinates", new float[]{149, 18});
        representativeSizes.put("keystrokes", new float[]{92, 103});
        representativeSizes.put("armor", new float[]{105, 38});
        representativeSizes.put("potion", new float[]{144, 107});
        representativeSizes.put("crosshair", new float[]{16, 16});

        int[][] viewports = {
                // Logical scaled GUI viewport (width, height) at common GUI scales.
                {320, 240},   // 640x480 @ scale 2
                {400, 300},   // 800x600 @ scale 2
                {427, 240},   // 854x480 @ scale 2
                {640, 360},   // 1280x720 @ scale 2 or 1920x1080 @ scale 3
                {683, 384},   // 1366x768 @ scale 2
                {800, 450},   // 1600x900 @ scale 2
                {853, 480},   // 2560x1440 @ scale 3
                {960, 540},   // 1920x1080 @ scale 2 or 3840x2160 @ scale 4
                {1280, 720}   // 1280x720 @ scale 1 or 2560x1440 @ scale 2
        };

        for (int[] viewport : viewports) {
            int screenWidth = viewport[0];
            int screenHeight = viewport[1];
            Map<String, float[]> rectangles = new LinkedHashMap<String, float[]>();
            for (Map.Entry<String, HUDComponent> entry : components.entrySet()) {
                HUDComponent component = entry.getValue();
                float[] size = representativeSizes.get(entry.getKey());
                int baseWidth = (int) size[0];
                int baseHeight = (int) size[1];
                float scale = component.getEffectiveScale(screenWidth, screenHeight, baseWidth, baseHeight);
                assertTrue(entry.getKey() + " should fit at " + screenWidth + "x" + screenHeight,
                        Math.abs(scale - 1.0F) < TOLERANCE);
                float width = baseWidth * scale;
                float height = baseHeight * scale;
                float x = component.resolvePixelX(screenWidth, width);
                float y = component.resolvePixelY(screenHeight, height);

                assertTrue(entry.getKey() + " x underflow", x >= -TOLERANCE);
                assertTrue(entry.getKey() + " y underflow", y >= -TOLERANCE);
                assertTrue(entry.getKey() + " right clipping", x + width <= screenWidth + TOLERANCE);
                assertTrue(entry.getKey() + " bottom clipping", y + height <= screenHeight + TOLERANCE);
                rectangles.put(entry.getKey(), new float[]{x, y, x + width, y + height});
            }

            String[] ids = rectangles.keySet().toArray(new String[0]);
            for (int first = 0; first < ids.length; first++) {
                for (int second = first + 1; second < ids.length; second++) {
                    assertFalse(ids[first] + " overlaps " + ids[second] + " at "
                                    + screenWidth + "x" + screenHeight,
                            overlaps(rectangles.get(ids[first]), rectangles.get(ids[second])));
                }
            }
        }
    }

    @Test
    public void redesignedBuiltinsMeasureWithoutOpenGlUsingBundledSansSerifMetrics() {
        HUDContext editContext = new HUDContext(427, 240, 2, null, new ClickTracker(), true, 1.0F / 60.0F);
        assertEquals(56, new FpsHud().getWidth(editContext));
        assertEquals(18, new FpsHud().getHeight(editContext));
        assertEquals(74, new CpsHud().getWidth(editContext));
        assertEquals(18, new CpsHud().getHeight(editContext));
        assertEquals(64, new PingHud().getWidth(editContext));
        assertEquals(18, new PingHud().getHeight(editContext));
        assertEquals(149, new CoordinatesHud().getWidth(editContext));
        assertEquals(18, new CoordinatesHud().getHeight(editContext));
        assertEquals(92, new KeystrokesHud().getWidth(editContext));
        assertEquals(103, new KeystrokesHud().getHeight(editContext));
        // Four placeholder armor slots show in edit mode even when unequipped.
        assertEquals(105, new ArmorHud().getWidth(editContext));
        assertEquals(38, new ArmorHud().getHeight(editContext));
        // Empty potion effects show a compact placeholder in edit mode only.
        assertEquals(126, new PotionHud().getWidth(editContext));
        assertEquals(24, new PotionHud().getHeight(editContext));
        assertEquals(16, new CrosshairHud().getWidth(editContext));
        HUDContext playContext = new HUDContext(427, 240, 2, null, new ClickTracker(), false, 1.0F / 60.0F);
        assertEquals("Armor hides when no pieces are equipped", 0, new ArmorHud().getWidth(playContext));
        assertEquals("Potion HUD hides when no effects are active", 0, new PotionHud().getWidth(playContext));
    }

    @Test
    public void oversizedComponentShrinksInsideViewportInsteadOfClipping() {
        StubHud hud = new StubHud("oversized", "Oversized", "test", 0.015F, 0.982F, 0, 0);
        hud.baseWidth = 200;
        hud.baseHeight = 100;
        hud.setScale(2.0F);

        int screenWidth = 320;
        int screenHeight = 240;
        float scale = hud.getEffectiveScale(screenWidth, screenHeight, hud.baseWidth, hud.baseHeight);
        assertEqualsFloat(1.6F, scale);
        float renderedWidth = hud.baseWidth * scale;
        float renderedHeight = hud.baseHeight * scale;
        float x = hud.resolvePixelX(screenWidth, renderedWidth);
        float y = hud.resolvePixelY(screenHeight, renderedHeight);
        assertEqualsFloat(screenWidth, renderedWidth);
        assertEqualsFloat(160.0F, renderedHeight);
        assertTrue(x >= 0.0F && x + renderedWidth <= screenWidth + TOLERANCE);
        assertTrue(y >= 0.0F && y + renderedHeight <= screenHeight + TOLERANCE);
        assertEqualsFloat(2.0F, hud.getScale());
    }

    private static boolean overlaps(float[] first, float[] second) {
        return first[0] < second[2] - TOLERANCE && second[0] < first[2] - TOLERANCE
                && first[1] < second[3] - TOLERANCE && second[1] < first[3] - TOLERANCE;
    }

    private static void assertEqualsFloat(float expected, float actual) {
        assertTrue("expected " + expected + " but got " + actual, Math.abs(expected - actual) < TOLERANCE);
    }
}
