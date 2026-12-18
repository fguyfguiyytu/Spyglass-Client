package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertThrows;

/**
 * Argument validation and early exits that occur before any OpenGL call. The
 * actual legacy-GL drawing paths are exercised by the client regression run.
 */
public class RenderUtilsContractTest {
    @Test
    public void rectanglesValidateBeforeTouchingOpenGl() {
        RenderColor color = CyberPalette.CYAN;
        assertThrows(NullPointerException.class, () -> RenderUtils.fillRect(0.0F, 0.0F, 10.0F, 10.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRect(Float.NaN, 0.0F, 10.0F, 10.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRect(0.0F, Float.POSITIVE_INFINITY, 10.0F, 10.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRect(0.0F, 0.0F, -1.0F, 10.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRect(0.0F, 0.0F, 10.0F, Float.NaN, color));

        RenderUtils.fillRect(0.0F, 0.0F, 0.0F, 10.0F, color);
        RenderUtils.fillRect(0.0F, 0.0F, 10.0F, 0.0F, color);
        RenderUtils.fillRect(0.0F, 0.0F, 10.0F, 10.0F, CyberPalette.PANEL.withAlpha(0.0F));
    }

    @Test
    public void gradientsValidateColoursAndDimensionsBeforeTouchingOpenGl() {
        RenderColor color = CyberPalette.CYAN;
        RenderColor transparent = color.withAlpha(0.0F);
        assertThrows(NullPointerException.class, () -> RenderUtils.drawVerticalGradient(0.0F, 0.0F, 10.0F, 10.0F, null, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawVerticalGradient(0.0F, 0.0F, 10.0F, 10.0F, color, null));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawHorizontalGradient(0.0F, 0.0F, 10.0F, 10.0F, null, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawHorizontalGradient(0.0F, 0.0F, 10.0F, 10.0F, color, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawVerticalGradient(0.0F, 0.0F, -2.0F, 10.0F, color, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawHorizontalGradient(0.0F, 0.0F, 10.0F, Float.NaN, color, color));

        RenderUtils.drawVerticalGradient(0.0F, 0.0F, 10.0F, 10.0F, transparent, transparent);
        RenderUtils.drawHorizontalGradient(0.0F, 0.0F, 0.0F, 10.0F, color, color);
    }

    @Test
    public void roundedPrimitivesValidateRadiusThicknessAndSegmentsBeforeTouchingOpenGl() {
        RenderColor color = CyberPalette.CYAN;
        RenderColor transparent = color.withAlpha(0.0F);
        assertThrows(NullPointerException.class, () -> RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, -1.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, Float.NaN, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, color, 0));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, color, 65));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawRoundedOutline(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, 1.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawRoundedOutline(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, -1.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawRoundedOutline(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, Float.POSITIVE_INFINITY, color));

        RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, transparent);
        RenderUtils.fillRoundedRect(0.0F, 0.0F, 10.0F, 0.0F, 3.0F, color);
        RenderUtils.drawRoundedOutline(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, 0.0F, color);
        RenderUtils.drawRoundedOutline(0.0F, 0.0F, 10.0F, 10.0F, 3.0F, 1.0F, transparent);
    }

    @Test
    public void hybridLinearLinePrimitivesValidateBeforeTouchingOpenGl() {
        RenderColor color = HybridPalette.ACCENT;
        RenderColor transparent = color.withAlpha(0);
        assertThrows(NullPointerException.class, () -> RenderUtils.drawLine(0.0F, 0.0F, 1.0F, 1.0F, null, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawLine(Float.NaN, 0.0F, 1.0F, 1.0F, color, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawLine(0.0F, 0.0F, 1.0F, 1.0F, color, -1.0F));
        RenderUtils.drawLine(0.0F, 0.0F, 1.0F, 1.0F, transparent, 1.0F);
        RenderUtils.drawLine(1.0F, 1.0F, 1.0F, 1.0F, color, 1.0F);
        RenderUtils.drawLine(0.0F, 0.0F, 1.0F, 1.0F, color, 0.0F);

        assertThrows(NullPointerException.class, () -> RenderUtils.drawOutline(0.0F, 0.0F, 10.0F, 10.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawOutline(0.0F, 0.0F, 10.0F, 10.0F, color, -0.5F));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawOutline(0.0F, 0.0F, -1.0F, 10.0F, color));
        RenderUtils.drawOutline(0.0F, 0.0F, 10.0F, 10.0F, transparent);
        RenderUtils.drawOutline(0.0F, 0.0F, 0.0F, 10.0F, color);

        assertThrows(NullPointerException.class, () -> RenderUtils.drawCornerFrame(0.0F, 0.0F, 10.0F, 10.0F, 4.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawCornerFrame(0.0F, 0.0F, 10.0F, 10.0F, -1.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawCornerFrame(0.0F, 0.0F, 10.0F, 10.0F, 4.0F, color, -1.0F));
        RenderUtils.drawCornerFrame(0.0F, 0.0F, 10.0F, 10.0F, 4.0F, transparent);
        RenderUtils.drawCornerFrame(0.0F, 0.0F, 0.0F, 10.0F, 4.0F, color);

        assertThrows(NullPointerException.class, () -> RenderUtils.drawDivider(0.0F, 0.0F, 10.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawDivider(0.0F, 0.0F, -1.0F, color));
        RenderUtils.drawDivider(0.0F, 0.0F, 0.0F, color);
        RenderUtils.drawDivider(0.0F, 0.0F, 10.0F, transparent);
        RenderUtils.drawVerticalDivider(0.0F, 0.0F, 0.0F, color);
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawVerticalDivider(0.0F, 0.0F, -1.0F, color));
    }

    @Test
    public void textEntryPointsValidateBeforeTouchingOpenGl() {
        RenderColor color = CyberPalette.TEXT_PRIMARY;
        assertThrows(NullPointerException.class, () -> RenderUtils.drawString(null, 0.0F, 0.0F, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawString("text", 0.0F, 0.0F, null));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawStringWithShadow("text", 0.0F, 0.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawString("text", Float.NaN, 0.0F, color));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawString("text", 0.0F, Float.POSITIVE_INFINITY, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawCenteredString(null, 0.0F, 0.0F, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.drawCenteredString("text", 0.0F, 0.0F, null));
        assertThrows(IllegalArgumentException.class, () -> RenderUtils.drawCenteredString("text", Float.NaN, 0.0F, color));
        assertThrows(NullPointerException.class, () -> RenderUtils.getStringWidth(null));

        // Fully transparent or empty text is skipped without requiring a GL context.
        RenderUtils.drawString("", 0.0F, 0.0F, color);
        RenderUtils.drawStringWithShadow("hidden", 0.0F, 0.0F, color.withAlpha(0.0F));
        RenderUtils.drawCenteredString("hidden", 5.0F, 0.0F, color.withAlpha(0.0F));
    }
}
