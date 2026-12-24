package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Stores the user's saved palettes in Java Preferences. */
public final class PaletteStore {

    private static final int MAX_COLORS = 500;

    private final Preferences prefs;

    public PaletteStore() {
        this(Preferences.userNodeForPackage(PaletteStore.class).node("palettes"));
    }

    /** For tests or a per-profile preference root. */
    public PaletteStore(Preferences prefs) {
        this.prefs = prefs;
    }

    public synchronized List<Palette> loadUserPalettes() throws IOException {
        List<Palette> result = new ArrayList<Palette>();
        for (String id : ids()) {
            Preferences node = prefs.node("p" + id);
            String name = node.get("name", "").trim();
            String csv = node.get("colors", "");
            if (name.isEmpty() || csv.isEmpty()) {
                continue;
            }
            List<Color> colors = new ArrayList<Color>();
            for (String part : csv.split(",")) {
                try {
                    colors.add(HexColor.parse(part));
                } catch (IllegalArgumentException ignored) {
                    // Skip a corrupt swatch rather than losing the whole palette.
                }
            }
            if (!colors.isEmpty()) {
                result.add(new Palette(name, colors, false));
            }
        }
        return result;
    }

    public boolean userPaletteExists(String name) throws IOException {
        String wanted = normalizeName(name);
        for (Palette palette : loadUserPalettes()) {
            if (palette.getName().equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Saves a named palette. A palette with the same name is replaced.
     *
     * @return the saved palette object
     */
    public synchronized Palette saveUserPalette(String name, List<Color> colors) throws IOException {
        String cleanName = normalizeName(name);
        if (colors == null || colors.isEmpty()) {
            throw new IllegalArgumentException("当前没有可保存的颜色。");
        }
        if (colors.size() > MAX_COLORS) {
            throw new IllegalArgumentException("一套配色最多保存 " + MAX_COLORS + " 种颜色。");
        }
        List<String> ids = ids();
        String targetId = null;
        for (String id : ids) {
            if (prefs.node("p" + id).get("name", "").trim().equals(cleanName)) {
                targetId = id;
                break;
            }
        }
        if (targetId == null) {
            targetId = nextId(ids);
            ids.add(targetId);
        }
        StringBuilder csv = new StringBuilder();
        for (Color color : colors) {
            if (csv.length() > 0) {
                csv.append(',');
            }
            csv.append(HexColor.format(color));
        }
        Preferences node = prefs.node("p" + targetId);
        node.put("name", cleanName);
        node.put("colors", csv.toString());
        prefs.put("ids", joinIds(ids));
        flush();
        return new Palette(cleanName, colors, false);
    }

    public synchronized boolean deleteUserPalette(String name) throws IOException {
        String cleanName = normalizeName(name);
        List<String> ids = ids();
        boolean removed = false;
        List<String> remaining = new ArrayList<String>();
        for (String id : ids) {
            Preferences node = prefs.node("p" + id);
            if (node.get("name", "").trim().equals(cleanName)) {
                try {
                    node.removeNode();
                } catch (BackingStoreException ex) {
                    throw new IOException("无法删除保存的配色：" + ex.getMessage(), ex);
                }
                removed = true;
            } else {
                remaining.add(id);
            }
        }
        if (removed) {
            prefs.put("ids", joinIds(remaining));
            flush();
        }
        return removed;
    }

    private static String normalizeName(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("请输入配色名称。");
        }
        if (clean.length() > 80) {
            throw new IllegalArgumentException("配色名称不能超过 80 个字符。");
        }
        if (clean.indexOf('\n') >= 0 || clean.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("配色名称不能包含换行。");
        }
        return clean;
    }

    private List<String> ids() {
        String stored = prefs.get("ids", "").trim();
        List<String> result = new ArrayList<String>();
        if (stored.isEmpty()) {
            return result;
        }
        for (String part : stored.split(" ")) {
            if (part.matches("[0-9]+") && !result.contains(part)) {
                result.add(part);
            }
        }
        return result;
    }

    private static String joinIds(List<String> ids) {
        StringBuilder out = new StringBuilder();
        for (String id : ids) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(id);
        }
        return out.toString();
    }

    private static String nextId(List<String> ids) {
        int max = 0;
        for (String id : ids) {
            try {
                max = Math.max(max, Integer.parseInt(id));
            } catch (NumberFormatException ignored) {
                // Ignore a malformed legacy id and pick a fresh one.
            }
        }
        return String.valueOf(max + 1);
    }

    private void flush() throws IOException {
        try {
            prefs.flush();
        } catch (BackingStoreException ex) {
            throw new IOException("无法保存配色：" + ex.getMessage(), ex);
        }
    }
}
