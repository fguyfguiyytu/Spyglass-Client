package com.spyglass.client.render.font;

import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Fonts must be measurable before any OpenGL context exists so HUD editors and
 * pure layout code can use bundled Inter/Rajdhani metrics headlessly.
 */
public class UiFontMetricsTest {
    @Test
    public void modernFontsExposeProportionalMetricsWithoutOpenGl() {
        float narrow = UiFont.BODY.width("iii", 10.0F);
        float wide = UiFont.BODY.width("WWW", 10.0F);
        assertTrue(narrow > 0.0F);
        assertTrue("Inter is proportional: WWW should be wider than iii", wide > narrow * 2.0F);
        assertTrue(UiFont.BODY_STRONG.width("Reset", 8.7F) > 0.0F);
        assertTrue(UiFont.DISPLAY_BOLD.width("SPYGLASS", 24.0F) > 0.0F);
        assertTrue(UiFont.BODY.getLineHeight(9.0F) > 8.0F && UiFont.BODY.getLineHeight(9.0F) < 14.0F);
        assertTrue(UiFont.BODY.getAscent(10.0F) > 0.0F);
        assertEquals(0.0F, UiFont.BODY.width("", 10.0F), 0.0F);
        assertTrue(UiFont.BODY.width("abc", 12.0F) > UiFont.BODY.width("abc", 9.0F));
    }

    @Test
    public void fitWidthTrimsLongLabelsWithCompactSuffix() {
        String label = "A very long localized potion effect name";
        String fitted = UiFont.BODY.fitWidth(label, 68.0F, 9.0F);
        assertTrue(fitted.endsWith(".."));
        assertTrue(fitted.length() < label.length());
        assertTrue(UiFont.BODY.width(fitted, 9.0F) <= 68.0F + 0.001F);
        assertEquals("Short", UiFont.BODY.fitWidth("Short", 68.0F, 9.0F));
        assertEquals("", UiFont.BODY.fitWidth("Short", 0.0F, 9.0F));
    }

    @Test
    public void fullyTransparentTextSkipsTextureUpload() {
        RenderColor transparent = RenderColor.rgba(255, 255, 255, 0);
        float advance = UiFont.BODY.draw("headless", 10.0F, 10.0F, 9.0F, transparent);
        assertEquals(UiFont.BODY.width("headless", 9.0F), advance, 0.0001F);
    }
}
