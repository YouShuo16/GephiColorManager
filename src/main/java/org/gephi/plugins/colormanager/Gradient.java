package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.io.Serializable;
import java.util.List;

/**
 * Immutable colour gradient: ordered stops with values in [0, 1].
 * Stops are strictly ascending; the first and last usually sit at 0 and 1.
 */
public final class Gradient implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final float EPSILON = 0.00001f;
    private static final int MAX_STOPS = 32;

    private final Color[] colors;
    private final float[] positions;

    public Gradient(Color[] colors, float[] positions) {
        if (colors == null || positions == null || colors.length != positions.length) {
            throw new IllegalArgumentException("渐变的颜色与位置数量必须一致。");
        }
        if (colors.length < 2) {
            throw new IllegalArgumentException("至少需要两个色标。");
        }
        if (colors.length > MAX_STOPS) {
            throw new IllegalArgumentException("色标最多 " + MAX_STOPS + " 个。");
        }
        Color[] copyColors = new Color[colors.length];
        float[] copyPositions = new float[positions.length];
        for (int i = 0; i < colors.length; i++) {
            if (colors[i] == null) {
                throw new IllegalArgumentException("色标颜色不能为空。");
            }
            if (!Float.isFinite(positions[i]) || positions[i] < 0f || positions[i] > 1f) {
                throw new IllegalArgumentException("色标位置必须在 0% 到 100% 之间。");
            }
            if (i > 0 && positions[i] <= positions[i - 1] + EPSILON) {
                throw new IllegalArgumentException("色标位置必须严格递增且不能重复。");
            }
            copyColors[i] = opaque(colors[i]);
            copyPositions[i] = positions[i];
        }
        this.colors = copyColors;
        this.positions = copyPositions;
    }

    /** Builds a gradient with the colours evenly spaced from 0% to 100%. */
    public static Gradient even(List<Color> source) {
        if (source == null) {
            throw new IllegalArgumentException("请选择用于渐变的配色。");
        }
        Color[] colors = source.toArray(new Color[0]);
        if (colors.length < 2) {
            throw new IllegalArgumentException("渐变配色至少需要两种颜色。");
        }
        float[] positions = new float[colors.length];
        for (int i = 0; i < colors.length; i++) {
            positions[i] = (float) i / (colors.length - 1);
        }
        return new Gradient(colors, positions);
    }

    public int size() {
        return colors.length;
    }

    public Color getColor(int index) {
        return colors[index];
    }

    public float getPosition(int index) {
        return positions[index];
    }

    public Color[] copyColors() {
        return colors.clone();
    }

    public float[] copyPositions() {
        return positions.clone();
    }

    /** Linearly interpolates the gradient, clamping outside the end stops. */
    public Color colorAt(float position) {
        if (position <= positions[0]) {
            return colors[0];
        }
        int last = positions.length - 1;
        if (position >= positions[last]) {
            return colors[last];
        }
        for (int i = 0; i < last; i++) {
            if (position <= positions[i + 1]) {
                float span = positions[i + 1] - positions[i];
                float t = span <= 0f ? 0f : (position - positions[i]) / span;
                return mix(colors[i], colors[i + 1], t);
            }
        }
        return colors[last];
    }

    public Gradient reversed() {
        Color[] reversedColors = new Color[colors.length];
        float[] reversedPositions = new float[positions.length];
        for (int i = 0; i < colors.length; i++) {
            int reverse = colors.length - 1 - i;
            reversedColors[i] = colors[reverse];
            reversedPositions[i] = 1f - positions[reverse];
        }
        return new Gradient(reversedColors, reversedPositions);
    }

    public Gradient withColor(int index, Color color) {
        Color[] copyColors = copyColors();
        copyColors[index] = color;
        return new Gradient(copyColors, positions);
    }

    /**
     * Moves one existing stop. Crossing a neighbour is rejected so that the
     * stop's index in the editor remains stable.
     */
    public Gradient withStop(int index, Color color, float position) {
        if (position < 0f || position > 1f) {
            throw new IllegalArgumentException("色标位置必须在 0% 到 100% 之间。");
        }
        if (index > 0 && position <= positions[index - 1] + EPSILON) {
            throw new IllegalArgumentException("这个位置已到达或越过前一个色标，请增大位置。");
        }
        if (index < positions.length - 1 && position >= positions[index + 1] - EPSILON) {
            throw new IllegalArgumentException("这个位置已到达或越过后一个色标，请减小位置。");
        }
        Color[] copyColors = copyColors();
        float[] copyPositions = copyPositions();
        copyColors[index] = color;
        copyPositions[index] = position;
        return new Gradient(copyColors, copyPositions);
    }

    /** Adds a stop in the largest gap, using the interpolated colour there. */
    public Gradient withStopInLargestGap() {
        if (colors.length >= MAX_STOPS) {
            throw new IllegalArgumentException("色标最多 " + MAX_STOPS + " 个。");
        }
        int gapIndex = 0;
        float largest = -1f;
        for (int i = 0; i < positions.length - 1; i++) {
            float gap = positions[i + 1] - positions[i];
            if (gap > largest) {
                largest = gap;
                gapIndex = i;
            }
        }
        if (largest <= EPSILON * 4f) {
            throw new IllegalArgumentException("色标已经足够密集，无法在相邻色标之间再添加。");
        }
        float position = (positions[gapIndex] + positions[gapIndex + 1]) / 2f;
        Color[] copyColors = new Color[colors.length + 1];
        float[] copyPositions = new float[positions.length + 1];
        for (int i = 0; i < copyColors.length; i++) {
            if (i <= gapIndex) {
                copyColors[i] = colors[i];
                copyPositions[i] = positions[i];
            } else if (i == gapIndex + 1) {
                copyColors[i] = colorAt(position);
                copyPositions[i] = position;
            } else {
                copyColors[i] = colors[i - 1];
                copyPositions[i] = positions[i - 1];
            }
        }
        return new Gradient(copyColors, copyPositions);
    }

    public Gradient withoutStop(int index) {
        if (colors.length <= 2) {
            throw new IllegalArgumentException("至少需要保留两个色标。");
        }
        Color[] copyColors = new Color[colors.length - 1];
        float[] copyPositions = new float[positions.length - 1];
        for (int i = 0; i < copyColors.length; i++) {
            copyColors[i] = colors[i < index ? i : i + 1];
            copyPositions[i] = positions[i < index ? i : i + 1];
        }
        return new Gradient(copyColors, copyPositions);
    }

    private static Color opaque(Color color) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue());
    }

    private static Color mix(Color a, Color b, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * clamped),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * clamped),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * clamped));
    }
}
