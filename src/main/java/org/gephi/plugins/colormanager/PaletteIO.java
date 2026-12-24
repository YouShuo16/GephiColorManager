package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads and writes simple palette files. Both GIMP Palette ({@code .gpl}) and
 * plain hex lists ({@code #RRGGBB} per line) are accepted for import. Exports
 * use GIMP Palette for {@code .gpl} and a hex list for other extensions.
 */
public final class PaletteIO {

    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;

    private PaletteIO() {
    }

    public static Palette read(Path file) throws IOException {
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new IOException("配色文件过大（最大 2 MB）。");
        }
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        String fileName = file.getFileName() == null ? "导入的配色" : file.getFileName().toString();
        String fallbackName = fileName.replaceFirst("\\.[^.]+$", "");
        return parse(text, fallbackName);
    }

    /**
     * Parses the two supported text formats.
     *
     * @throws IllegalArgumentException when no valid colour is found
     */
    public static Palette parse(String text, String fallbackName) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("配色文件是空的。");
        }
        String name = fallbackName == null || fallbackName.trim().isEmpty()
                ? "导入的配色" : fallbackName.trim();
        List<Color> colors = new ArrayList<Color>();
        boolean gimp = false;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.equalsIgnoreCase("GIMP Palette")) {
                gimp = true;
                continue;
            }
            if (gimp) {
                if (line.startsWith("#") || line.regionMatches(true, 0, "Columns:", 0, 8)
                        || line.regionMatches(true, 0, "Channels:", 0, 9)) {
                    continue;
                }
                if (line.regionMatches(true, 0, "Name:", 0, 5)) {
                    String parsedName = line.substring(5).trim();
                    if (!parsedName.isEmpty()) {
                        name = parsedName;
                    }
                    continue;
                }
                String[] parts = line.split("\\s+");
                if (parts.length >= 3) {
                    try {
                        int r = Integer.parseInt(parts[0]);
                        int g = Integer.parseInt(parts[1]);
                        int b = Integer.parseInt(parts[2]);
                        if (inRange(r) && inRange(g) && inRange(b)) {
                            colors.add(new Color(r, g, b));
                        }
                    } catch (NumberFormatException ignored) {
                        // A header or descriptive line: harmless, skip it.
                    }
                }
                continue;
            }
            for (String token : line.split("[\\s,]+")) {
                String candidate = token.startsWith("#") ? token.substring(1) : token;
                if (candidate.matches("[0-9a-fA-F]{6}") || candidate.matches("[0-9a-fA-F]{3}")) {
                    colors.add(HexColor.parse(candidate));
                }
            }
        }
        if (colors.isEmpty()) {
            throw new IllegalArgumentException("没有在文件中找到颜色。支持 GIMP Palette (.gpl) 或每行一个 #RRGGBB。");
        }
        return new Palette(name, colors, false);
    }

    private static boolean inRange(int channel) {
        return channel >= 0 && channel <= 255;
    }

    /** Writes GPL for {@code .gpl}; any other extension receives plain hex lines. */
    public static void write(Palette palette, Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".gpl")) {
            StringBuilder out = new StringBuilder();
            out.append("GIMP Palette\n");
            out.append("Name: ").append(palette.getName()).append('\n');
            out.append("Columns: 0\n");
            out.append("# Exported by Gephi Color Manager\n");
            int index = 1;
            for (Color color : palette.getColors()) {
                out.append(String.format(Locale.ROOT, "%3d %3d %3d\tColor %d%n",
                        color.getRed(), color.getGreen(), color.getBlue(), index++));
            }
            Files.write(file, out.toString().getBytes(StandardCharsets.UTF_8));
        } else {
            List<String> lines = new ArrayList<String>();
            for (Color color : palette.getColors()) {
                lines.add(HexColor.format(color));
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
        }
    }
}
