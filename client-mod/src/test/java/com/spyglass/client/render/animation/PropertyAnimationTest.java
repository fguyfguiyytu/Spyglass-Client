package com.spyglass.client.render.animation;

import com.spyglass.client.render.Easing;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class PropertyAnimationTest {
    private static final float TOLERANCE = 0.00001F;

    @Test
    public void numericPropertyInterpolatesWithEasing() {
        PropertyAnimation animation = new PropertyAnimation(1.0F, Easing.EASE_OUT_QUAD, 10.0F, 110.0F);
        assertEquals(10.0F, animation.getValue(), TOLERANCE);
        animation.start();
        assertEquals(10.0F, animation.getValue(), TOLERANCE);
        animation.update(0.5F);
        assertEquals(0.75F, animation.getProgress(), TOLERANCE);
        assertEquals(85.0F, animation.getValue(), TOLERANCE);
        animation.update(0.5F);
        assertEquals(110.0F, animation.getValue(), TOLERANCE);
        assertTrue(animation.isFinished());
        assertEquals(10.0F, animation.getFromValue(), TOLERANCE);
        assertEquals(110.0F, animation.getToValue(), TOLERANCE);
    }

    @Test
    public void numericPropertySupportsReversePlaybackAndReconfiguration() {
        PropertyAnimation animation = new PropertyAnimation(0.5F, Easing.LINEAR, 20.0F, 80.0F);
        animation.start();
        animation.update(1.0F);
        assertEquals(80.0F, animation.getValue(), TOLERANCE);
        animation.playBackward();
        animation.update(0.25F);
        assertEquals(50.0F, animation.getValue(), TOLERANCE);
        animation.configure(100.0F, 0.0F, 1.0F, Easing.LINEAR);
        animation.start();
        animation.update(0.5F);
        assertEquals(50.0F, animation.getValue(), TOLERANCE);
        assertThrows(IllegalArgumentException.class, () -> animation.setRange(Float.NaN, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> animation.setRange(0.0F, Float.NEGATIVE_INFINITY));
    }

    @Test
    public void opacityAnimationIsConstrainedToUnitRangeAndCanApplyAlpha() {
        OpacityAnimation opacity = new OpacityAnimation(1.0F, Easing.LINEAR, 0.0F, 1.0F);
        opacity.start();
        opacity.update(0.25F);
        assertEquals(0.25F, opacity.getValue(), TOLERANCE);
        RenderColor cyan = RenderColor.rgb(0, 229, 255);
        RenderColor faded = opacity.applyAlpha(cyan);
        assertEquals(cyan.getRed(), faded.getRed());
        assertEquals(cyan.getGreen(), faded.getGreen());
        assertEquals(cyan.getBlue(), faded.getBlue());
        assertEquals(Math.round(255.0F * 0.25F), faded.getAlpha());
        assertThrows(IllegalArgumentException.class, () -> new OpacityAnimation(1.0F, -0.1F, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> new OpacityAnimation(1.0F, 0.0F, 1.1F));
        assertThrows(IllegalArgumentException.class, () -> opacity.setRange(0.0F, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> opacity.configure(-1.0F, 1.0F, 1.0F, Easing.LINEAR));
        assertThrows(NullPointerException.class, () -> opacity.applyAlpha(null));
    }

    @Test
    public void colorAnimationInterpolatesRgbaChannelsAndSupportsBackward() {
        RenderColor cyan = RenderColor.rgba(0, 229, 255, 255);
        RenderColor magenta = RenderColor.rgba(255, 43, 214, 128);
        ColorAnimation animation = new ColorAnimation(1.0F, Easing.LINEAR, cyan, magenta);
        assertEquals(cyan, animation.getValue());
        assertEquals(cyan, animation.getFromColor());
        assertEquals(magenta, animation.getToColor());
        animation.start();
        animation.update(0.5F);
        RenderColor midway = animation.getValue();
        assertEquals(Math.round((0 + 255) * 0.5F), midway.getRed());
        assertEquals(Math.round((229 + 43) * 0.5F), midway.getGreen());
        assertEquals(Math.round((255 + 214) * 0.5F), midway.getBlue());
        assertEquals(Math.round((255 + 128) * 0.5F), midway.getAlpha());
        animation.update(0.5F);
        assertEquals(magenta, animation.getValue());
        animation.playBackward();
        animation.update(0.5F);
        assertEquals(midway, animation.getValue());
        assertEquals(midway, animation.getCurrentColor());
        assertThrows(NullPointerException.class, () -> animation.setColors(null, magenta));
        assertThrows(NullPointerException.class, () -> new ColorAnimation(1.0F, cyan, null));
    }

    @Test
    public void positionAnimationInterpolatesTwoAxesAndSupportsReverse() {
        PositionAnimation position = new PositionAnimation(1.0F, Easing.EASE_IN_OUT_QUAD, 10.0F, 20.0F, 110.0F, 220.0F);
        position.start();
        position.update(0.5F);
        assertEquals(60.0F, position.getX(), TOLERANCE);
        assertEquals(120.0F, position.getY(), TOLERANCE);
        assertEquals(60.0F, position.getPosX(), TOLERANCE);
        assertEquals(120.0F, position.getPosY(), TOLERANCE);
        position.update(0.5F);
        assertEquals(110.0F, position.getX(), TOLERANCE);
        assertEquals(220.0F, position.getY(), TOLERANCE);
        position.playBackward();
        position.update(0.5F);
        assertEquals(60.0F, position.getX(), TOLERANCE);
        assertEquals(120.0F, position.getY(), TOLERANCE);
        assertThrows(IllegalArgumentException.class, () -> position.configure(0.0F, Float.NaN, 1.0F, 1.0F, 1.0F, Easing.LINEAR));
    }

    @Test
    public void sizeAnimationInterpolatesDimensionsAndRejectsNegativeSizes() {
        SizeAnimation size = new SizeAnimation(1.0F, Easing.LINEAR, 100.0F, 40.0F, 200.0F, 80.0F);
        size.start();
        assertEquals(100.0F, size.getWidth(), TOLERANCE);
        assertEquals(40.0F, size.getHeight(), TOLERANCE);
        size.update(0.25F);
        assertEquals(125.0F, size.getWidth(), TOLERANCE);
        assertEquals(50.0F, size.getHeight(), TOLERANCE);
        size.update(0.75F);
        assertEquals(200.0F, size.getWidth(), TOLERANCE);
        assertEquals(80.0F, size.getHeight(), TOLERANCE);
        assertEquals(200.0F, size.getToWidth(), TOLERANCE);
        assertEquals(80.0F, size.getToHeight(), TOLERANCE);
        size.setRange(0.0F, 0.0F, 10.0F, 10.0F);
        assertEquals(0.0F, size.getFromWidth(), TOLERANCE);
        assertEquals(0.0F, size.getFromHeight(), TOLERANCE);
        assertEquals(10.0F, size.getToWidth(), TOLERANCE);
        assertEquals(10.0F, size.getToHeight(), TOLERANCE);
        assertThrows(IllegalArgumentException.class, () -> new SizeAnimation(1.0F, -1.0F, 0.0F, 1.0F, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> new SizeAnimation(1.0F, 0.0F, Float.NaN, 1.0F, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> size.setRange(0.0F, 0.0F, -1.0F, 1.0F));
        assertThrows(IllegalArgumentException.class, () -> size.configure(0.0F, 0.0F, Float.POSITIVE_INFINITY, 1.0F, 1.0F, Easing.LINEAR));
    }

    @Test
    public void completionCallbackRunsAtEndpointWithConfiguredDuration() {
        final int[] completed = {0};
        PropertyAnimation animation = new PropertyAnimation(0.2F, Easing.LINEAR, 0.0F, 10.0F);
        animation.onComplete(new Runnable() {
            @Override
            public void run() {
                completed[0]++;
            }
        });
        animation.start();
        animation.update(0.1F);
        assertEquals(5.0F, animation.getValue(), TOLERANCE);
        assertEquals(0, completed[0]);
        animation.update(0.1F);
        assertEquals(10.0F, animation.getValue(), TOLERANCE);
        assertEquals(1, completed[0]);
        assertTrue(animation.isFinished());
        assertFalse(animation.isRunning());
    }
}
