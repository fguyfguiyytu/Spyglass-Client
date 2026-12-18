package com.spyglass.client.theme;

import com.spyglass.client.render.RenderColor;

import java.util.Objects;

/** Immutable resolved colours for one theme, including derived shades. */
public final class ThemePalette {
    public static final ThemePalette MINIMAL = new ThemePalette(
            RenderColor.rgb(140, 168, 200), RenderColor.rgb(161, 166, 174),
            RenderColor.rgb(16, 17, 20), RenderColor.rgb(241, 242, 244));
    public static final ThemePalette VIOLET = new ThemePalette(
            RenderColor.rgb(148, 132, 196), RenderColor.rgb(153, 150, 184),
            RenderColor.rgb(13, 14, 22), RenderColor.rgb(243, 241, 250));
    public static final ThemePalette ROSE = new ThemePalette(
            RenderColor.rgb(204, 128, 142), RenderColor.rgb(185, 160, 166),
            RenderColor.rgb(20, 13, 17), RenderColor.rgb(250, 243, 245));

    private final RenderColor primary;
    private final RenderColor secondary;
    private final RenderColor background;
    private final RenderColor text;

    public ThemePalette(RenderColor primary, RenderColor secondary, RenderColor background, RenderColor text) {
        this.primary = opaque(primary, "primary");
        this.secondary = opaque(secondary, "secondary");
        this.background = opaque(background, "background");
        this.text = opaque(text, "text");
    }

    private static RenderColor opaque(RenderColor color, String name) {
        Objects.requireNonNull(color, "Theme " + name + " colour must not be null");
        return RenderColor.rgb(color.getRed(), color.getGreen(), color.getBlue());
    }

    public RenderColor getPrimary() { return primary; }
    public RenderColor getSecondary() { return secondary; }
    public RenderColor getBackground() { return background; }
    public RenderColor getText() { return text; }

    public RenderColor mutedText() {
        return RenderColor.lerp(secondary, background, 0.28F);
    }

    public RenderColor info() {
        return RenderColor.lerp(primary, RenderColor.rgb(104, 164, 224), 0.55F);
    }

    public RenderColor surface(int alpha) {
        return RenderColor.rgba(background.getRed(), background.getGreen(), background.getBlue(), alpha);
    }

    public RenderColor elevatedBackground() {
        return RenderColor.lerp(background, text, 0.08F);
    }
}
