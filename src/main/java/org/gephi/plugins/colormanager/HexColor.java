package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.Locale;
import java.util.regex.Pattern;

/** Parses and formats the hex colours used by the editor and exported palettes. */
public final class HexColor {

    private static final Pattern SIX_DIGITS = Pattern.compile("[0-9a-fA-F]{6}");
    private static final Pattern THREE_DIGITS = Pattern.compile("[0-9a-fA-F]{3}");

    private HexColor() {
    }

    /**
     * Accepts {@code #RRGGBB}, {@code RRGGBB}, {@code #RGB} and {@code RGB}.
     *
     * @throws IllegalArgumentException with a message suitable for the UI
     */
    public static Color parse(String input) {
        if (input == null) {
            throw new IllegalArgumentException("请输入十六进制颜色，例如 #4E79A7。");
        }
        String hex = input.trim();
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        if (THREE_DIGITS.matcher(hex).matches()) {
            hex = "" + hex.charAt(0) + hex.charAt(0)
                    + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2);
        }
        if (!SIX_DIGITS.matcher(hex).matches()) {
            throw new IllegalArgumentException("请输入 6 位十六进制颜色（例如 #4E79A7）或 3 位简写。");
        }
        return new Color(Integer.parseInt(hex, 16));
    }

    /** Formats the RGB channels as an upper-case {@code #RRGGBB} string. */
    public static String format(Color color) {
        if (color == null) {
            return "";
        }
        return String.format(Locale.ROOT, "#%02X%02X%02X",
                color.getRed(), color.getGreen(), color.getBlue());
    }
}
