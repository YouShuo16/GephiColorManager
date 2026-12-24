package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Built-in continuous and diverging gradients for rankings. */
public final class GradientCatalog {

    /** A named, evenly spaced list of gradient colours. */
    public static final class Preset {

        private final String name;
        private final List<Color> colors;

        Preset(String name, String... hex) {
            this.name = name;
            List<Color> list = new ArrayList<Color>();
            for (String value : hex) {
                list.add(HexColor.parse(value));
            }
            this.colors = Collections.unmodifiableList(list);
        }

        public String getName() {
            return name;
        }

        public List<Color> getColors() {
            return colors;
        }

        public Gradient toGradient() {
            return Gradient.even(colors);
        }

        @Override
        public String toString() {
            return name + " · " + colors.size() + " 色";
        }
    }

    private static final List<Preset> BUILT_INS = build();

    private GradientCatalog() {
    }

    public static List<Preset> builtIn() {
        return BUILT_INS;
    }

    public static Preset byName(String name) {
        for (Preset preset : BUILT_INS) {
            if (preset.getName().equals(name)) {
                return preset;
            }
        }
        return null;
    }

    private static List<Preset> build() {
        List<Preset> list = new ArrayList<Preset>();
        list.add(new Preset("Viridis · 蓝绿黄",
                "#440154", "#482878", "#3E4A89", "#31688E", "#26828E",
                "#1F9E89", "#35B779", "#6DCE59", "#B5DE2B", "#FDE725"));
        list.add(new Preset("Magma · 紫橙黄",
                "#000004", "#1B0C41", "#4A0C6B", "#781C6D", "#A52C60",
                "#CF4446", "#ED6925", "#FB9A06", "#F7D340", "#F0F921"));
        list.add(new Preset("Blues · 蓝",
                "#F7FBFF", "#DEEBF7", "#C6DBEF", "#9ECAE1", "#6BAED6",
                "#4292C6", "#2171B5", "#08519C", "#08306B"));
        list.add(new Preset("Greens · 绿",
                "#F7FCF5", "#E5F5E0", "#C7E9C0", "#A1D99B", "#74C476",
                "#41AB5D", "#238B45", "#006D2C", "#00441B"));
        list.add(new Preset("Oranges · 橙",
                "#FFF5EB", "#FEE6CE", "#FDD0A2", "#FDAE6B", "#FD8D3C",
                "#F16913", "#D94801", "#A63603", "#7F2704"));
        list.add(new Preset("Reds · 红",
                "#FFF5F0", "#FEE0D2", "#FCBBA1", "#FC9272", "#FB6A4A",
                "#EF3B2C", "#CB181D", "#A50F15", "#67000D"));
        list.add(new Preset("Purples · 紫",
                "#FCFBFD", "#EFEDF5", "#DADAEB", "#BCBDDC", "#9E9AC8",
                "#807DBA", "#6A51A3", "#54278F", "#3F007D"));
        list.add(new Preset("YlOrRd · 黄橙红",
                "#FFFFCC", "#FFEDA0", "#FED976", "#FEB24C", "#FD8D3C",
                "#FC4E2A", "#E31A1C", "#BD0026", "#800026"));
        list.add(new Preset("YlGnBu · 黄绿蓝",
                "#FFFFD9", "#EDF8B1", "#C7E9B4", "#7FCDBB", "#41B6C4",
                "#1D91C0", "#225EA8", "#253494", "#081D58"));
        list.add(new Preset("RdBu · 红蓝发散",
                "#67001F", "#B2182B", "#D6604D", "#F4A582", "#FDDBC7",
                "#F7F7F7", "#D1E5F0", "#92C5DE", "#4393C3", "#2166AC", "#053061"));
        list.add(new Preset("BrBG · 棕青发散",
                "#543005", "#8C510A", "#BF812D", "#DFC27D", "#F6E8C3",
                "#F5F5F5", "#C7EAE5", "#80CDC1", "#35978F", "#01665E", "#003C30"));
        list.add(new Preset("RdYlBu · 红黄蓝发散",
                "#A50026", "#D73027", "#F46D43", "#FDAE61", "#FEE090",
                "#FFFFBF", "#E0F3F8", "#ABD9E9", "#74ADD1", "#4575B4", "#313695"));
        list.add(new Preset("Spectral · 彩虹发散",
                "#9E0142", "#D53E4F", "#F46D43", "#FDAE61", "#FEE08B",
                "#FFFFBF", "#E6F598", "#ABDDA4", "#66C2A5", "#3288BD", "#5E4FA2"));
        list.add(new Preset("Cividis · 色盲友好",
                "#00204D", "#00336F", "#39486B", "#575D6D", "#707173",
                "#8A8779", "#A69D75", "#C4B56C", "#E4CE51", "#FFEA46"));
        return Collections.unmodifiableList(list);
    }
}
