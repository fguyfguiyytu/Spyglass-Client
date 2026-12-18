package com.spyglass.client.render;

import com.spyglass.client.render.animation.ColorAnimation;
import com.spyglass.client.render.animation.OpacityAnimation;
import com.spyglass.client.render.animation.PositionAnimation;
import com.spyglass.client.render.animation.PropertyAnimation;
import com.spyglass.client.render.animation.SizeAnimation;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Unified, bounded animation registry and frame-delta scheduler for Spyglass Client.
 *
 * <p>Animations are addressed by stable keys. Requesting an animation for an
 * existing key reuses and retargets the existing object instead of allocating a
 * new animation every frame. Finished animations stay in a small LRU pool for
 * cheap reuse; the pool has a hard entry limit and {@link #releasePrefix(String)}
 * drops a screen's animations when it closes.</p>
 *
 * <p>All timing is based on elapsed seconds passed to {@link #tick(float)}, so
 * playback speed is independent of rendering frame rate. This class performs
 * no OpenGL work; drawing screens still render through {@link RenderUtils} /
 * {@link RenderManager} inside their existing GL state guards.</p>
 */
public final class AnimationManager {
    private static final Logger LOGGER = Logger.getLogger(AnimationManager.class.getName());
    private static final AnimationManager GLOBAL = new AnimationManager();
    public static final int DEFAULT_MAX_ENTRIES = 256;

    private final LinkedHashMap<String, Animation> animations =
            new LinkedHashMap<String, Animation>(32, 0.75F, true);
    private final java.util.ArrayList<Animation> tickBuffer = new java.util.ArrayList<Animation>();
    private int maxEntries;
    private float lastDeltaSeconds;
    private long tickCount;
    private int reuseCount;
    private int allocationCount;
    private int evictionCount;

    public AnimationManager() {
        this(DEFAULT_MAX_ENTRIES);
    }

    public AnimationManager(int maxEntries) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.maxEntries = maxEntries;
    }

    /**
     * Shared manager used by the running client UI. Screens must clean up their
     * own key prefixes when closed.
     */
    public static AnimationManager getInstance() {
        return GLOBAL;
    }

    /**
     * Advances every running animation by {@code deltaSeconds}. Paused and
     * finished animations are skipped without allocation.
     */
    public void tick(float deltaSeconds) {
        if (Float.isNaN(deltaSeconds) || Float.isInfinite(deltaSeconds) || deltaSeconds < 0.0F) {
            throw new IllegalArgumentException("Delta must be a finite non-negative number of seconds");
        }
        lastDeltaSeconds = deltaSeconds;
        tickCount++;
        if (animations.isEmpty() || deltaSeconds == 0.0F) {
            boolean anyRunning = false;
            for (Animation animation : animations.values()) {
                if (animation.isRunning()) {
                    anyRunning = true;
                    break;
                }
            }
            if (!anyRunning) {
                return;
            }
        }
        tickBuffer.clear();
        tickBuffer.addAll(animations.values());
        for (int index = 0; index < tickBuffer.size(); index++) {
            Animation animation = tickBuffer.get(index);
            if (!animation.isRunning()) {
                continue;
            }
            try {
                animation.update(deltaSeconds);
            } catch (RuntimeException error) {
                animation.pause();
                LOGGER.log(Level.WARNING, "Animation tick failed; animation paused", error);
            }
        }
    }

    /**
     * Starts or retargets a plain timeline progress clock (0..1) for a key.
     */
    public Animation playOnce(String key, float durationSeconds, Easing easing) {
        return playOnce(key, durationSeconds, easing, null);
    }

    public Animation playOnce(String key, float durationSeconds, Easing easing, Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        Animation animation = animations.get(key);
        if (animation == null || animation.getClass() != Animation.class) {
            if (animation != null) {
                discard(key, animation);
            }
            animation = new Animation(durationSeconds, easing);
            putAnimation(key, animation);
        } else {
            animation.setDurationSeconds(durationSeconds);
            animation.setEasing(easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    public PropertyAnimation animateFloat(String key, float from, float to,
                                          float durationSeconds, Easing easing) {
        return animateFloat(key, from, to, durationSeconds, easing, null);
    }

    public PropertyAnimation animateFloat(String key, float from, float to,
                                          float durationSeconds, Easing easing, Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        PropertyAnimation animation = reusable(key, PropertyAnimation.class);
        if (animation == null) {
            animation = new PropertyAnimation(durationSeconds, easing, from, to);
            putAnimation(key, animation);
        } else {
            animation.configure(from, to, durationSeconds, easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    public OpacityAnimation animateOpacity(String key, float from, float to,
                                           float durationSeconds, Easing easing) {
        return animateOpacity(key, from, to, durationSeconds, easing, null);
    }

    public OpacityAnimation animateOpacity(String key, float from, float to,
                                           float durationSeconds, Easing easing, Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        OpacityAnimation animation = reusable(key, OpacityAnimation.class);
        if (animation == null) {
            animation = new OpacityAnimation(durationSeconds, easing, from, to);
            putAnimation(key, animation);
        } else {
            animation.configure(from, to, durationSeconds, easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    public ColorAnimation animateColor(String key, RenderColor from, RenderColor to,
                                       float durationSeconds, Easing easing) {
        return animateColor(key, from, to, durationSeconds, easing, null);
    }

    public ColorAnimation animateColor(String key, RenderColor from, RenderColor to,
                                       float durationSeconds, Easing easing, Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        ColorAnimation animation = reusable(key, ColorAnimation.class);
        if (animation == null) {
            animation = new ColorAnimation(durationSeconds, easing, from, to);
            putAnimation(key, animation);
        } else {
            animation.configure(from, to, durationSeconds, easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    public PositionAnimation animatePosition(String key, float fromX, float fromY,
                                             float toX, float toY, float durationSeconds, Easing easing) {
        return animatePosition(key, fromX, fromY, toX, toY, durationSeconds, easing, null);
    }

    public PositionAnimation animatePosition(String key, float fromX, float fromY,
                                             float toX, float toY, float durationSeconds, Easing easing,
                                             Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        PositionAnimation animation = reusable(key, PositionAnimation.class);
        if (animation == null) {
            animation = new PositionAnimation(durationSeconds, easing, fromX, fromY, toX, toY);
            putAnimation(key, animation);
        } else {
            animation.configure(fromX, fromY, toX, toY, durationSeconds, easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    public SizeAnimation animateSize(String key, float fromWidth, float fromHeight,
                                     float toWidth, float toHeight, float durationSeconds, Easing easing) {
        return animateSize(key, fromWidth, fromHeight, toWidth, toHeight, durationSeconds, easing, null);
    }

    public SizeAnimation animateSize(String key, float fromWidth, float fromHeight,
                                     float toWidth, float toHeight, float durationSeconds, Easing easing,
                                     Runnable onComplete) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        SizeAnimation animation = reusable(key, SizeAnimation.class);
        if (animation == null) {
            animation = new SizeAnimation(durationSeconds, easing, fromWidth, fromHeight, toWidth, toHeight);
            putAnimation(key, animation);
        } else {
            animation.configure(fromWidth, fromHeight, toWidth, toHeight, durationSeconds, easing);
            reuseCount++;
        }
        animation.setOnCompleteListener(onComplete);
        animation.start();
        return animation;
    }

    /**
     * Declaratively retargets a timeline float transition. Calling this every
     * frame with the same target keeps the existing timeline running; changing
     * the target starts a new eased leg from the current interpolated value.
     */
    public PropertyAnimation transitionFloat(String key, float target, float durationSeconds,
                                             Easing easing, float initialValue) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        PropertyAnimation animation = reusable(key, PropertyAnimation.class);
        if (animation == null) {
            animation = new PropertyAnimation(durationSeconds, easing, initialValue, target);
            putAnimation(key, animation);
            animation.setOnCompleteListener(null);
            animation.start();
            return animation;
        }
        if (Float.compare(animation.getToValue(), target) != 0) {
            float current = animation.getValue();
            animation.configure(current, target, durationSeconds, easing);
            animation.setOnCompleteListener(null);
            animation.start();
            reuseCount++;
        }
        return animation;
    }

    public OpacityAnimation transitionOpacity(String key, float target, float durationSeconds,
                                              Easing easing, float initialValue) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        if (Float.isNaN(target) || Float.isInfinite(target) || target < 0.0F || target > 1.0F) {
            throw new IllegalArgumentException("Opacity target must be in [0, 1]");
        }
        OpacityAnimation animation = reusable(key, OpacityAnimation.class);
        if (animation == null) {
            animation = new OpacityAnimation(durationSeconds, easing, initialValue, target);
            putAnimation(key, animation);
            animation.setOnCompleteListener(null);
            animation.start();
            return animation;
        }
        if (Float.compare(animation.getToValue(), target) != 0) {
            float current = animation.getValue();
            animation.configure(current, target, durationSeconds, easing);
            animation.setOnCompleteListener(null);
            animation.start();
            reuseCount++;
        }
        return animation;
    }

    public ColorAnimation transitionColor(String key, RenderColor target, float durationSeconds,
                                          Easing easing, RenderColor initialValue) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        Objects.requireNonNull(target, "Target colour must not be null");
        ColorAnimation animation = reusable(key, ColorAnimation.class);
        if (animation == null) {
            animation = new ColorAnimation(durationSeconds, easing, initialValue, target);
            putAnimation(key, animation);
            animation.setOnCompleteListener(null);
            animation.start();
            return animation;
        }
        if (!animation.getToColor().equals(target)) {
            RenderColor current = animation.getValue();
            animation.configure(current, target, durationSeconds, easing);
            animation.setOnCompleteListener(null);
            animation.start();
            reuseCount++;
        }
        return animation;
    }

    public PositionAnimation transitionPosition(String key, float targetX, float targetY,
                                                float durationSeconds, Easing easing,
                                                float initialX, float initialY) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        PositionAnimation animation = reusable(key, PositionAnimation.class);
        if (animation == null) {
            animation = new PositionAnimation(durationSeconds, easing, initialX, initialY, targetX, targetY);
            putAnimation(key, animation);
            animation.setOnCompleteListener(null);
            animation.start();
            return animation;
        }
        if (Float.compare(animation.getToX(), targetX) != 0 || Float.compare(animation.getToY(), targetY) != 0) {
            float currentX = animation.getX();
            float currentY = animation.getY();
            animation.configure(currentX, currentY, targetX, targetY, durationSeconds, easing);
            animation.setOnCompleteListener(null);
            animation.start();
            reuseCount++;
        }
        return animation;
    }

    public SizeAnimation transitionSize(String key, float targetWidth, float targetHeight,
                                        float durationSeconds, Easing easing,
                                        float initialWidth, float initialHeight) {
        requireKey(key);
        validateDuration(durationSeconds);
        Objects.requireNonNull(easing, "Easing must not be null");
        SizeAnimation animation = reusable(key, SizeAnimation.class);
        if (animation == null) {
            animation = new SizeAnimation(durationSeconds, easing, initialWidth, initialHeight,
                    targetWidth, targetHeight);
            putAnimation(key, animation);
            animation.setOnCompleteListener(null);
            animation.start();
            return animation;
        }
        if (Float.compare(animation.getToWidth(), targetWidth) != 0
                || Float.compare(animation.getToHeight(), targetHeight) != 0) {
            float currentWidth = animation.getWidth();
            float currentHeight = animation.getHeight();
            animation.configure(currentWidth, currentHeight, targetWidth, targetHeight, durationSeconds, easing);
            animation.setOnCompleteListener(null);
            animation.start();
            reuseCount++;
        }
        return animation;
    }

    /**
     * Looks up a keyed animation without allocating. Updates LRU recency.
     */
    public Animation getAnimation(String key) {
        return key == null ? null : animations.get(key);
    }

    public PropertyAnimation getFloatAnimation(String key) {
        Animation animation = getAnimation(key);
        return animation instanceof PropertyAnimation ? (PropertyAnimation) animation : null;
    }

    public float getFloat(String key, float fallback) {
        PropertyAnimation animation = getFloatAnimation(key);
        return animation == null ? fallback : animation.getValue();
    }

    public OpacityAnimation getOpacityAnimation(String key) {
        Animation animation = getAnimation(key);
        return animation instanceof OpacityAnimation ? (OpacityAnimation) animation : null;
    }

    public float getOpacity(String key, float fallback) {
        OpacityAnimation animation = getOpacityAnimation(key);
        return animation == null ? fallback : animation.getValue();
    }

    public ColorAnimation getColorAnimation(String key) {
        Animation animation = getAnimation(key);
        return animation instanceof ColorAnimation ? (ColorAnimation) animation : null;
    }

    public RenderColor getColor(String key, RenderColor fallback) {
        ColorAnimation animation = getColorAnimation(key);
        return animation == null ? fallback : animation.getValue();
    }

    public PositionAnimation getPositionAnimation(String key) {
        Animation animation = getAnimation(key);
        return animation instanceof PositionAnimation ? (PositionAnimation) animation : null;
    }

    public float getPositionX(String key, float fallback) {
        PositionAnimation animation = getPositionAnimation(key);
        return animation == null ? fallback : animation.getX();
    }

    public float getPositionY(String key, float fallback) {
        PositionAnimation animation = getPositionAnimation(key);
        return animation == null ? fallback : animation.getY();
    }

    public SizeAnimation getSizeAnimation(String key) {
        Animation animation = getAnimation(key);
        return animation instanceof SizeAnimation ? (SizeAnimation) animation : null;
    }

    public boolean isActive(String key) {
        Animation animation = getAnimation(key);
        return animation != null && (animation.isRunning() || animation.isPaused());
    }

    public boolean isRunning(String key) {
        Animation animation = getAnimation(key);
        return animation != null && animation.isRunning();
    }

    /**
     * Cancels and releases one keyed animation, clearing its callback.
     */
    public boolean cancel(String key) {
        if (key == null) {
            return false;
        }
        Animation animation = animations.remove(key);
        if (animation == null) {
            return false;
        }
        animation.reset();
        animation.clearOnCompleteListener();
        return true;
    }

    /**
     * Removes every animation whose key starts with {@code prefix}. Used when
     * a screen closes so it cannot retain animations or callbacks.
     */
    public int releasePrefix(String prefix) {
        if (prefix == null) {
            return 0;
        }
        int removed = 0;
        Iterator<Map.Entry<String, Animation>> iterator = animations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Animation> entry = iterator.next();
            if (entry.getKey().startsWith(prefix)) {
                Animation animation = entry.getValue();
                animation.reset();
                animation.clearOnCompleteListener();
                iterator.remove();
                removed++;
            }
        }
        if (removed > 0) {
            tickBuffer.clear();
        }
        return removed;
    }

    /**
     * Releases all managed animations and clears callbacks. Safe to call when
     * the owning UI screen closes.
     */
    public void clear() {
        for (Animation animation : animations.values()) {
            animation.reset();
            animation.clearOnCompleteListener();
        }
        animations.clear();
        tickBuffer.clear();
    }

    public int size() {
        return animations.size();
    }

    public int getMaxEntries() {
        return maxEntries;
    }

    public void setMaxEntries(int maxEntries) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.maxEntries = maxEntries;
        trimToCapacity();
    }

    public int getActiveCount() {
        int count = 0;
        for (Animation animation : animations.values()) {
            if (animation.isRunning() || animation.isPaused()) {
                count++;
            }
        }
        return count;
    }

    public long getTickCount() {
        return tickCount;
    }

    public float getLastDeltaSeconds() {
        return lastDeltaSeconds;
    }

    public int getReuseCount() {
        return reuseCount;
    }

    public int getAllocationCount() {
        return allocationCount;
    }

    public int getEvictionCount() {
        return evictionCount;
    }

    private <T extends Animation> T reusable(String key, Class<T> type) {
        Animation existing = animations.get(key);
        if (existing == null) {
            return null;
        }
        if (type.isInstance(existing)) {
            return type.cast(existing);
        }
        discard(key, existing);
        return null;
    }

    private void putAnimation(String key, Animation animation) {
        if (animations.containsKey(key)) {
            Animation previous = animations.remove(key);
            if (previous != null) {
                previous.reset();
                previous.clearOnCompleteListener();
            }
        }
        while (animations.size() >= maxEntries) {
            if (!evictOne()) {
                break;
            }
        }
        animations.put(key, animation);
        allocationCount++;
    }

    private void discard(String key, Animation animation) {
        animations.remove(key);
        animation.reset();
        animation.clearOnCompleteListener();
    }

    private void trimToCapacity() {
        while (animations.size() > maxEntries) {
            if (!evictOne()) {
                break;
            }
        }
    }

    private boolean evictOne() {
        if (animations.isEmpty()) {
            return false;
        }
        String evictKey = null;
        for (Map.Entry<String, Animation> entry : animations.entrySet()) {
            Animation animation = entry.getValue();
            if (!animation.isRunning() && !animation.isPaused()) {
                evictKey = entry.getKey();
                break;
            }
        }
        if (evictKey == null) {
            evictKey = animations.keySet().iterator().next();
        }
        Animation removed = animations.remove(evictKey);
        if (removed != null) {
            removed.reset();
            removed.clearOnCompleteListener();
            evictionCount++;
            return true;
        }
        return false;
    }

    private static void requireKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("Animation key must not be blank");
        }
    }

    private static void validateDuration(float durationSeconds) {
        if (Float.isNaN(durationSeconds) || Float.isInfinite(durationSeconds) || durationSeconds <= 0.0F) {
            throw new IllegalArgumentException("Duration must be a finite positive number of seconds");
        }
    }
}
