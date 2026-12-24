package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Named, publication-oriented palettes bundled with the plugin.
 *
 * <p>The lists are fixed colour sequences, not generated colours. Journal
 * names are conventional labels for the familiar ggsci-style sequences; the
 * plugin is not affiliated with those journals.</p>
 */
public final class PaletteCatalog {

    private static final List<Palette> BUILT_INS = buildBuiltIns();

    private PaletteCatalog() {
    }

    public static List<Palette> builtIn() {
        return BUILT_INS;
    }

    private static List<Palette> buildBuiltIns() {
        List<Palette> palettes = new ArrayList<Palette>();
        palettes.add(palette("Okabe–Ito · 色盲友好",
                "#E69F00", "#56B4E9", "#009E73", "#F0E442",
                "#0072B2", "#D55E00", "#CC79A7", "#000000"));
        palettes.add(palette("Tol Bright · 色盲友好",
                "#4477AA", "#EE6677", "#228833", "#CCBB44",
                "#66CCEE", "#AA3377", "#BBBBBB"));
        palettes.add(palette("NPG · Nature 风格",
                "#E64B35", "#4DBBD5", "#00A087", "#3C5488",
                "#F39B7F", "#8491B4", "#91D1C2", "#DC0000", "#7E6148", "#B09C85"));
        palettes.add(palette("AAAS · Science 风格",
                "#3B4992", "#EE0000", "#008B45", "#631879", "#008280",
                "#BB0021", "#5F559B", "#A20056", "#808180", "#1B1919"));
        palettes.add(palette("Lancet · 柳叶刀风格",
                "#00468B", "#ED0000", "#42B6ED", "#0099B4",
                "#925E9F", "#FDAF91", "#AD002A", "#ADB6B6", "#1B1919"));
        palettes.add(palette("NEJM · 新英格兰医学风格",
                "#BC3C29", "#0072B5", "#E18727", "#20854E",
                "#7876B1", "#6F99AD", "#FFDC91", "#EE4C97"));
        palettes.add(palette("JAMA · 美国医学会风格",
                "#374E55", "#DF8F44", "#00A1D5", "#B24745",
                "#79AF97", "#6A6599", "#80796B"));
        palettes.add(palette("ColorBrewer Set1",
                "#E41A1C", "#377EB8", "#4DAF4A", "#984EA3", "#FF7F00",
                "#FFFF33", "#A65628", "#F781BF", "#999999"));
        palettes.add(palette("ColorBrewer Set2",
                "#66C2A5", "#FC8D62", "#8DA0CB", "#E78AC3",
                "#A6D854", "#FFD92F", "#E5C494", "#B3B3B3"));
        palettes.add(palette("ColorBrewer Set3",
                "#8DD3C7", "#FFFFB3", "#BEBADA", "#FB8072", "#80B1D3", "#FDB462",
                "#B3DE69", "#FCCDE5", "#D9D9D9", "#BC80BD", "#CCEBC5", "#FFED6F"));
        palettes.add(palette("ColorBrewer Dark2",
                "#1B9E77", "#D95F02", "#7570B3", "#E7298A",
                "#66A61E", "#E6AB02", "#A6761D", "#666666"));
        palettes.add(palette("ColorBrewer Paired",
                "#A6CEE3", "#1F78B4", "#B2DF8A", "#33A02C", "#FB9A99", "#E31A1C",
                "#FDBF6F", "#FF7F00", "#CAB2D6", "#6A3D9A", "#FFFF99", "#B15928"));
        palettes.add(palette("ColorBrewer Pastel1",
                "#FBB4AE", "#B3CDE3", "#CCEBC5", "#DECBE4",
                "#FED9A6", "#FFFFCC", "#E5D8BD", "#FDDAEC", "#F2F2F2"));
        palettes.add(palette("Tableau 10",
                "#4E79A7", "#F28E2B", "#E15759", "#76B7B2", "#59A14F",
                "#EDC948", "#B07AA1", "#FF9DA7", "#9C755F", "#BAB0AC"));
        palettes.add(palette("Viridis",
                "#440154", "#482878", "#3E4A89", "#31688E", "#26828E",
                "#1F9E89", "#35B779", "#6DCE59", "#B5DE2B", "#FDE725"));
        return Collections.unmodifiableList(palettes);
    }

    private static Palette palette(String name, String... hex) {
        List<Color> colors = new ArrayList<Color>();
        for (String value : hex) {
            colors.add(HexColor.parse(value));
        }
        return new Palette(name, colors, true);
    }
}
