package com.spyglass.client.render;

import com.spyglass.client.render.animation.ColorAnimation;
import com.spyglass.client.render.animation.OpacityAnimation;
import com.spyglass.client.render.animation.PositionAnimation;
import com.spyglass.client.render.animation.PropertyAnimation;
import com.spyglass.client.render.animation.SizeAnimation;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AnimationManagerTest {
    private static final float TOLERANCE = 0.00001F;

    @Test
    public void exposesSharedGlobalManager() {
        assertNotNull(AnimationManager.getInstance());
        assertSame(AnimationManager.getInstance(), AnimationManager.getInstance());
        assertEquals(AnimationManager.DEFAULT_MAX_ENTRIES, new AnimationManager().getMaxEntries());
    }

    @Test
    public void factoriesReuseExistingKeyedAnimationWithoutAllocation() {
        AnimationManager manager = new AnimationManager();
        PropertyAnimation first = manager.animateFloat("fade", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        manager.tick(0.5F);
        assertEquals(0.5F, first.getValue(), TOLERANCE);
        PropertyAnimation reused = manager.animateFloat("fade", 0.2F, 0.8F, 2.0F, Easing.EASE_OUT_QUAD);
        assertSame(first, reused);
        assertEquals(1, manager.size());
        assertEquals(1, manager.getAllocationCount());
        assertEquals(1, manager.getReuseCount());
        assertEquals(0.2F, first.getValue(), TOLERANCE);
        manager.tick(1.0F);
        assertEquals(0.65F, first.getValue(), TOLERANCE);
    }

    @Test
    public void providesTypedAnimationsForOpacityColorPositionAndSize() {
        AnimationManager manager = new AnimationManager();
        OpacityAnimation opacity = manager.animateOpacity("opacity", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        ColorAnimation color = manager.animateColor("color", RenderColor.rgb(0, 0, 0),
                RenderColor.rgb(255, 255, 255), 1.0F, Easing.LINEAR);
        PositionAnimation position = manager.animatePosition("position", 0.0F, 10.0F, 10.0F, 40.0F,
                1.0F, Easing.LINEAR);
        SizeAnimation size = manager.animateSize("size", 10.0F, 20.0F, 30.0F, 60.0F, 1.0F, Easing.LINEAR);
        assertEquals(4, manager.size());
        assertEquals(4, manager.getActiveCount());
        manager.tick(0.25F);
        assertEquals(0.25F, opacity.getValue(), TOLERANCE);
        assertEquals(0.25F, manager.getOpacity("opacity", -1.0F), TOLERANCE);
        assertEquals(64, color.getValue().getRed());
        assertEquals(RenderColor.rgb(64, 64, 64), manager.getColor("color", RenderColor.BLACK));
        assertEquals(2.5F, position.getX(), TOLERANCE);
        assertEquals(17.5F, position.getY(), TOLERANCE);
        assertEquals(2.5F, manager.getPositionX("position", -1.0F), TOLERANCE);
        assertEquals(17.5F, manager.getPositionY("position", -1.0F), TOLERANCE);
        assertEquals(15.0F, size.getWidth(), TOLERANCE);
        assertEquals(30.0F, size.getHeight(), TOLERANCE);
        assertEquals(0.25F, manager.getFloat("opacity", 0.0F), TOLERANCE);
        assertNull(manager.getFloatAnimation("missing"));
        assertEquals(42.0F, manager.getFloat("missing", 42.0F), 0.0F);
        assertEquals(RenderColor.WHITE, manager.getColor("missing", RenderColor.WHITE));
        assertTrue(manager.isActive("opacity"));
        assertTrue(manager.isRunning("opacity"));
        manager.tick(1.0F);
        assertTrue(opacity.isFinished());
        assertFalse(manager.isRunning("opacity"));
        assertFalse(manager.isActive("opacity"));
        assertEquals(0, manager.getActiveCount());
    }

    @Test
    public void transitionFloatRetargetsFromCurrentValueAndDoesNotRestartOnSameTarget() {
        AnimationManager manager = new AnimationManager();
        PropertyAnimation animation = manager.transitionFloat("hover", 1.0F, 1.0F, Easing.LINEAR, 0.0F);
        assertSame(animation, manager.transitionFloat("hover", 1.0F, 1.0F, Easing.LINEAR, 0.0F));
        assertEquals(1, manager.getAllocationCount());
        manager.tick(0.25F);
        assertEquals(0.25F, animation.getValue(), TOLERANCE);
        // Same target keeps the timeline progressing.
        manager.transitionFloat("hover", 1.0F, 1.0F, Easing.LINEAR, 0.0F);
        manager.tick(0.25F);
        assertEquals(0.5F, animation.getValue(), TOLERANCE);
        // Retargeting starts a new leg from the current interpolated value.
        PropertyAnimation reversed = manager.transitionFloat("hover", 0.0F, 1.0F, Easing.LINEAR, 0.0F);
        assertSame(animation, reversed);
        assertEquals(0.5F, animation.getValue(), TOLERANCE);
        assertEquals(1, manager.getReuseCount());
        manager.tick(0.25F);
        assertEquals(0.375F, animation.getValue(), TOLERANCE);
        manager.tick(0.75F);
        assertEquals(0.0F, animation.getValue(), TOLERANCE);
    }

    @Test
    public void transitionsForOpacityColorPositionAndSizeRetargetSmoothly() {
        AnimationManager manager = new AnimationManager();
        OpacityAnimation opacity = manager.transitionOpacity("op", 1.0F, 1.0F, Easing.LINEAR, 0.0F);
        manager.tick(0.5F);
        assertEquals(0.5F, opacity.getValue(), TOLERANCE);
        assertSame(opacity, manager.transitionOpacity("op", 0.0F, 1.0F, Easing.LINEAR, 0.0F));
        manager.tick(0.25F);
        assertEquals(0.375F, opacity.getValue(), TOLERANCE);
        assertThrows(IllegalArgumentException.class, () -> manager.transitionOpacity("op", 1.5F, 1.0F, Easing.LINEAR, 0.0F));

        RenderColor target = RenderColor.rgb(200, 100, 50);
        ColorAnimation color = manager.transitionColor("col", target, 1.0F, Easing.LINEAR, RenderColor.BLACK);
        manager.tick(0.5F);
        ColorAnimation sameColor = manager.transitionColor("col", target, 1.0F, Easing.LINEAR, RenderColor.BLACK);
        assertSame(color, sameColor);
        assertEquals(1, manager.getReuseCount());
        assertEquals(RenderColor.rgb(100, 50, 25), color.getValue());
        RenderColor second = RenderColor.rgb(0, 200, 100);
        manager.transitionColor("col", second, 1.0F, Easing.LINEAR, RenderColor.BLACK);
        manager.tick(0.5F);
        assertEquals(RenderColor.rgb(50, 125, 63), color.getValue());

        PositionAnimation position = manager.transitionPosition("pos", 10.0F, 20.0F, 1.0F, Easing.LINEAR, 0.0F, 0.0F);
        manager.tick(0.5F);
        assertSame(position, manager.transitionPosition("pos", 10.0F, 20.0F, 1.0F, Easing.LINEAR, 0.0F, 0.0F));
        assertEquals(5.0F, position.getX(), TOLERANCE);
        manager.transitionPosition("pos", 0.0F, 0.0F, 1.0F, Easing.LINEAR, 0.0F, 0.0F);
        manager.tick(0.25F);
        assertEquals(3.75F, position.getX(), TOLERANCE);
        assertEquals(7.5F, position.getY(), TOLERANCE);

        SizeAnimation size = manager.transitionSize("siz", 20.0F, 10.0F, 1.0F, Easing.LINEAR, 0.0F, 0.0F);
        manager.tick(0.5F);
        assertSame(size, manager.transitionSize("siz", 20.0F, 10.0F, 1.0F, Easing.LINEAR, 0.0F, 0.0F));
        assertEquals(10.0F, size.getWidth(), TOLERANCE);
        assertEquals(5.0F, size.getHeight(), TOLERANCE);
    }

    @Test
    public void deltaTimeDrivesPlaybackIndependentOfFrameRate() {
        AnimationManager thirtyFps = new AnimationManager();
        AnimationManager hundredTwentyFps = new AnimationManager();
        PropertyAnimation a = thirtyFps.animateFloat("value", 0.0F, 100.0F, 1.0F, Easing.EASE_IN_OUT_CUBIC);
        PropertyAnimation b = hundredTwentyFps.animateFloat("value", 0.0F, 100.0F, 1.0F, Easing.EASE_IN_OUT_CUBIC);
        for (int frame = 0; frame < 15; frame++) {
            thirtyFps.tick(1.0F / 30.0F);
        }
        for (int frame = 0; frame < 60; frame++) {
            hundredTwentyFps.tick(1.0F / 120.0F);
        }
        assertEquals(a.getValue(), b.getValue(), 0.001F);
        assertEquals(50.0F, a.getValue(), 0.01F);
        assertFalse(a.isFinished());
        assertFalse(b.isFinished());
        for (int frame = 0; frame < 15; frame++) {
            thirtyFps.tick(1.0F / 30.0F);
        }
        for (int frame = 0; frame < 60; frame++) {
            hundredTwentyFps.tick(1.0F / 120.0F);
        }
        assertEquals(100.0F, a.getValue(), TOLERANCE);
        assertEquals(a.getValue(), b.getValue(), TOLERANCE);
        assertTrue(a.isFinished());
        assertTrue(b.isFinished());
        assertEquals(30L, thirtyFps.getTickCount());
        assertEquals(120L, hundredTwentyFps.getTickCount());
        assertThrows(IllegalArgumentException.class, () -> thirtyFps.tick(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> thirtyFps.tick(Float.NaN));
    }

    @Test
    public void completionCallbackFiresAndManagerSkipsFinishedAnimations() {
        AnimationManager manager = new AnimationManager();
        final int[] completed = {0};
        Animation animation = manager.playOnce("close", 0.2F, Easing.LINEAR, new Runnable() {
            @Override
            public void run() {
                completed[0]++;
            }
        });
        manager.tick(0.1F);
        assertEquals(0, completed[0]);
        assertEquals(0.5F, animation.getProgress(), TOLERANCE);
        manager.tick(0.1F);
        assertEquals(1, completed[0]);
        assertTrue(animation.isFinished());
        assertFalse(animation.isRunning());
        for (int index = 0; index < 20; index++) {
            manager.tick(0.1F);
        }
        assertEquals("callback must not repeat after completion", 1, completed[0]);
        Animation again = manager.playOnce("close", 0.2F, Easing.LINEAR);
        assertSame(animation, again);
        assertNull(again.getOnCompleteListener());
        assertEquals(1, manager.getAllocationCount());
        assertEquals(1, manager.getReuseCount());
    }

    @Test
    public void boundedPoolPreventsUnboundedAnimationGrowth() {
        AnimationManager manager = new AnimationManager(3);
        manager.animateFloat("one", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        manager.animateFloat("two", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        manager.animateFloat("three", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        manager.tick(1.0F); // all finish, eligible for LRU eviction
        manager.animateFloat("four", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        assertEquals(3, manager.size());
        assertEquals(1, manager.getEvictionCount());
        assertNull(manager.getAnimation("one"));
        assertNotNull(manager.getAnimation("two"));
        assertNotNull(manager.getAnimation("three"));
        assertNotNull(manager.getAnimation("four"));
        manager.setMaxEntries(2);
        assertEquals(2, manager.size());
        assertThrows(IllegalArgumentException.class, () -> manager.setMaxEntries(0));
        assertThrows(IllegalArgumentException.class, () -> new AnimationManager(0));

        // Even when all active entries are running, adding beyond capacity stays bounded.
        manager.setMaxEntries(2);
        manager.clear();
        manager.animatePosition("a", 0, 0, 1, 1, 5.0F, Easing.LINEAR);
        manager.animateFloat("b", 0, 1, 5.0F, Easing.LINEAR);
        manager.animateFloat("c", 0, 1, 5.0F, Easing.LINEAR);
        assertEquals(2, manager.size());
        assertNotNull(manager.getAnimation("b"));
        assertNotNull(manager.getAnimation("c"));
    }

    @Test
    public void releasePrefixCancelsAnimationsAndClearsCallbacks() {
        AnimationManager manager = new AnimationManager();
        final int[] completed = {0};
        manager.animateOpacity("clickgui:close", 1.0F, 0.0F, 0.2F, Easing.LINEAR, new Runnable() {
            @Override
            public void run() {
                completed[0]++;
            }
        });
        PropertyAnimation editorFloat = manager.animateFloat("editor:drag:hud", 0.0F, 1.0F, 0.2F, Easing.LINEAR);
        manager.animateColor("other:color", RenderColor.WHITE, RenderColor.BLACK, 0.2F, Easing.LINEAR);
        assertEquals(3, manager.size());
        assertEquals(3, manager.getActiveCount());
        assertEquals(1, manager.releasePrefix("clickgui:"));
        assertEquals(2, manager.size());
        assertNull(manager.getAnimation("clickgui:close"));
        manager.tick(1.0F);
        assertEquals("released callback must never run", 0, completed[0]);
        assertEquals("other prefixes keep running", 1.0F, editorFloat.getValue(), TOLERANCE);
        assertEquals(1, manager.releasePrefix("editor:"));
        assertEquals(1, manager.size());
        assertEquals(0, manager.releasePrefix(null));
        manager.clear();
        assertEquals(0, manager.size());
        assertEquals(0, manager.getActiveCount());
    }

    @Test
    public void cancelStopsAnimationAndReplacingWrongTypeIsSafe() {
        AnimationManager manager = new AnimationManager();
        PropertyAnimation floatAnim = manager.animateFloat("same", 0.0F, 1.0F, 1.0F, Easing.LINEAR);
        manager.tick(0.5F);
        ColorAnimation colorAnim = manager.animateColor("same", RenderColor.BLACK, RenderColor.WHITE, 1.0F, Easing.LINEAR);
        assertNotNull(colorAnim);
        assertFalse(floatAnim.isRunning());
        assertFalse(floatAnim.isPaused());
        assertEquals(RenderColor.BLACK, manager.getColor("same", RenderColor.WHITE));
        assertEquals(1, manager.size());
        assertTrue(manager.cancel("same"));
        assertEquals(0, manager.size());
        assertFalse(manager.cancel("same"));
        assertFalse(manager.cancel(null));
        assertThrows(IllegalArgumentException.class, () -> manager.animateFloat("  ", 0.0F, 1.0F, 1.0F, Easing.LINEAR));
        assertThrows(IllegalArgumentException.class, () -> manager.animateFloat("x", 0.0F, 1.0F, 0.0F, Easing.LINEAR));
        assertThrows(NullPointerException.class, () -> manager.animateFloat("x", 0.0F, 1.0F, 1.0F, null));
    }
}
