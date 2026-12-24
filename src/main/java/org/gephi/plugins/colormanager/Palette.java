package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** An immutable, named sequence of colours. Palette application cycles when needed. */
public final class Palette {

    private final String name;
    private final List<Color> colors;
    private final boolean builtIn;

    public Palette(String name, List<Color> colors, boolean builtIn) {
        this.name = Objects.requireNonNull(name, "name");
        this.colors = Collections.unmodifiableList(new ArrayList<Color>(colors));
        this.builtIn = builtIn;
    }

    public String getName() {
        return name;
    }

    public List<Color> getColors() {
        return colors;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public int size() {
        return colors.size();
    }

    public String getHexList() {
        StringBuilder out = new StringBuilder();
        for (Color color : colors) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(HexColor.format(color));
        }
        return out.toString();
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Palette)) {
            return false;
        }
        Palette that = (Palette) other;
        return builtIn == that.builtIn && name.equals(that.name) && colors.equals(that.colors);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, colors, builtIn);
    }
}
