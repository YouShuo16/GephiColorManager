import java.awt.Color;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.prefs.Preferences;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.Node;
import org.gephi.plugins.colormanager.ColorManagerException;
import org.gephi.plugins.colormanager.GephiColorSource;
import org.gephi.plugins.colormanager.HexColor;
import org.gephi.plugins.colormanager.Palette;
import org.gephi.plugins.colormanager.PaletteCatalog;
import org.gephi.plugins.colormanager.PaletteIO;
import org.gephi.plugins.colormanager.PaletteStore;
import org.gephi.project.api.Project;
import org.gephi.project.api.ProjectController;
import org.openide.util.Lookup;

/** Headless checks for palette parsing/storage and live Gephi colour writes. */
public final class ColorManagerCoreSmoke {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Map<Integer, Integer> histogram(Graph graph) {
        Map<Integer, Integer> result = new HashMap<Integer, Integer>();
        for (Node node : graph.getNodes()) {
            int rgb = node.getColor().getRGB() & 0xffffff;
            Integer count = result.get(rgb);
            result.put(rgb, count == null ? 1 : count + 1);
        }
        return result;
    }

    private static Map<Integer, Integer> edgeHistogram(Graph graph) {
        Map<Integer, Integer> result = new HashMap<Integer, Integer>();
        for (Edge edge : graph.getEdges()) {
            int rgb = edge.getColor().getRGB() & 0xffffff;
            Integer count = result.get(rgb);
            result.put(rgb, count == null ? 1 : count + 1);
        }
        return result;
    }

    public static void main(String[] args) {
        try {
            run(args);
            System.exit(0);
        } catch (Throwable ex) {
            ex.printStackTrace();
            System.exit(1);
        }
    }

    private static void run(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: ColorManagerCoreSmoke <copy.gephi> <output-dir>");
        }
        File outDir = new File(args[1]);
        outDir.mkdirs();

        List<Palette> builtIns = PaletteCatalog.builtIn();
        check(builtIns.size() == 15, "expected 15 built-in palettes, got " + builtIns.size());
        Set<String> names = new HashSet<String>();
        for (Palette palette : builtIns) {
            check(palette.isBuiltIn(), "built-in flag missing: " + palette.getName());
            check(palette.size() >= 6, "palette has too few colours: " + palette.getName());
            check(names.add(palette.getName()), "duplicate palette: " + palette.getName());
        }
        check(HexColor.parse("#abc").equals(new Color(0xaa, 0xbb, 0xcc)), "short hex parse");
        check("#A1B2C3".equals(HexColor.format(HexColor.parse("a1b2c3"))), "hex formatting");

        Palette gpl = PaletteIO.parse("GIMP Palette\nName: Smoke Palette\nColumns: 2\n"
                + "255 0 0 Red\n0 255 0 Green\n1 2 3 Blue\n", "fallback");
        check("Smoke Palette".equals(gpl.getName()), "GPL name");
        check(gpl.size() == 3, "GPL colour count");
        Path gplFile = outDir.toPath().resolve("smoke.gpl");
        PaletteIO.write(gpl, gplFile);
        Palette reread = PaletteIO.read(gplFile);
        check(reread.getName().equals("Smoke Palette"), "GPL round-trip name");
        check(reread.getColors().equals(gpl.getColors()), "GPL round-trip colours");
        Palette hex = PaletteIO.parse("#010203\n#aabbcc\n", "hex smoke");
        Path hexFile = outDir.toPath().resolve("smoke.hex");
        PaletteIO.write(hex, hexFile);
        check(PaletteIO.read(hexFile).getColors().equals(hex.getColors()), "hex round-trip");
        System.out.println("palette IO passed: " + builtIns.size() + " built-ins, GPL + hex round-trip");

        Preferences root = Preferences.userRoot().node(
                "org/gephi/plugins/colormanager/smoke-" + System.nanoTime());
        try {
            PaletteStore store = new PaletteStore(root);
            check(store.loadUserPalettes().isEmpty(), "fresh store should be empty");
            List<Color> first = Arrays.asList(Color.RED, Color.GREEN, Color.BLUE);
            store.saveUserPalette("Smoke Mine", first);
            check(store.userPaletteExists("Smoke Mine"), "saved palette should exist");
            check(store.loadUserPalettes().get(0).getColors().equals(first), "saved colours");
            store.saveUserPalette("Smoke Mine", Arrays.asList(Color.MAGENTA));
            check(store.loadUserPalettes().size() == 1, "same-name save should replace");
            check(store.loadUserPalettes().get(0).size() == 1, "replacement colours");
            store.deleteUserPalette("Smoke Mine");
            check(!store.userPaletteExists("Smoke Mine"), "deleted palette should be absent");
            System.out.println("palette persistence passed in an isolated preference node");
        } finally {
            try {
                root.removeNode();
            } catch (Exception ignored) {
                // Best-effort cleanup of the smoke preference node.
            }
        }

        ProjectController projectController = Lookup.getDefault().lookup(ProjectController.class);
        check(projectController != null, "ProjectController lookup");
        check(!GephiColorSource.hasProject(), "no project should be open at the start");
        Project project = projectController.openProject(new File(args[0]));
        check(GephiColorSource.hasProject(), "hasProject after open");
        List<GephiColorSource.Choice> choices = GephiColorSource.candidates();
        System.out.println("choices=" + choices.size() + " first=" + choices.get(0).getColumnId());
        // This fixture has one edge and one node partition candidate.  The
        // selected one depends on Gephi's Appearance tab state, so select the
        // node column explicitly here instead of relying on its sort order.
        GephiColorSource.Choice choice = null;
        GephiColorSource.Choice edgeChoice = null;
        for (GephiColorSource.Choice candidate : choices) {
            if (!candidate.isEdge() && "v_order".equals(candidate.getColumnId())) {
                choice = candidate;
            }
            if (candidate.isEdge() && edgeChoice == null) {
                edgeChoice = candidate;
            }
        }
        check(choice != null, "missing v_order node partition candidate");
        check(edgeChoice != null, "missing edge partition candidate");
        GephiColorSource.Snapshot snapshot = GephiColorSource.snapshot(choice);
        int counted = 0;
        for (GephiColorSource.Entry entry : snapshot.getEntries()) {
            counted += entry.getCount();
        }
        check(counted == snapshot.getTotalNodes(),
                "entry counts " + counted + " vs total " + snapshot.getTotalNodes());
        System.out.println("partition=" + snapshot.getColumnTitle() + " entries="
                + snapshot.getEntries().size() + " nodes=" + snapshot.getTotalNodes());
        Color[] original = snapshot.getColors();
        Graph graph = Lookup.getDefault().lookup(GraphController.class)
                .getGraphModel(projectController.getCurrentWorkspace()).getGraph();
        // In this headless harness the appearance UI is not instantiated, so
        // the "currently selected" hint is unavailable. Activate the chosen
        // partition first; from this point its colours are the baseline.
        GephiColorSource.apply(choice);
        Map<Integer, Integer> beforeHistogram = histogram(graph);

        Palette chosen = builtIns.get(0);
        Color[] replacement = new Color[snapshot.getEntries().size()];
        Set<Integer> allowed = new HashSet<Integer>();
        for (Color color : chosen.getColors()) {
            allowed.add(color.getRGB() & 0xffffff);
        }
        for (int i = 0; i < replacement.length; i++) {
            replacement[i] = chosen.getColors().get(i % chosen.size());
        }
        snapshot.setColors(replacement);
        GephiColorSource.apply(choice);
        Map<Integer, Integer> afterHistogram = histogram(graph);
        check(!beforeHistogram.equals(afterHistogram), "node colour histogram did not change");
        for (Node node : graph.getNodes()) {
            check(allowed.contains(node.getColor().getRGB() & 0xffffff),
                    "node colour is outside the applied palette at node " + node.getId());
        }
        Color[] rereadColours = GephiColorSource.snapshot(choice).getColors();
        check(Arrays.equals(replacement, rereadColours), "re-read partition colours");
        System.out.println("applied palette " + chosen.getName() + " to " + snapshot.getEntries().size()
                + " categories; graph node colours changed=" + !beforeHistogram.equals(afterHistogram));

        snapshot.setColors(original);
        GephiColorSource.apply(choice);
        Map<Integer, Integer> restoredHistogram = histogram(graph);
        check(beforeHistogram.equals(restoredHistogram), "original node colours not restored");

        GephiColorSource.Snapshot edgeSnapshot = GephiColorSource.snapshot(edgeChoice);
        check(edgeSnapshot.isEdge(), "edge snapshot flag");
        check(edgeSnapshot.getTotalElements() == graph.getEdgeCount(), "edge total");
        Color[] originalEdges = edgeSnapshot.getColors();
        Map<Integer, Integer> beforeEdges = edgeHistogram(graph);
        Color[] edgeReplacement = new Color[edgeSnapshot.getEntries().size()];
        for (int i = 0; i < edgeReplacement.length; i++) {
            edgeReplacement[i] = chosen.getColors().get((i + 2) % chosen.size());
        }
        edgeSnapshot.setColors(edgeReplacement);
        GephiColorSource.apply(edgeChoice);
        Map<Integer, Integer> afterEdges = edgeHistogram(graph);
        check(!beforeEdges.equals(afterEdges), "edge colour histogram did not change");
        check(Arrays.equals(edgeReplacement, GephiColorSource.snapshot(edgeChoice).getColors()),
                "re-read edge partition colours");
        edgeSnapshot.setColors(originalEdges);
        GephiColorSource.apply(edgeChoice);
        check(beforeEdges.equals(edgeHistogram(graph)), "original edge colours not restored");
        System.out.println("edge partition passed: " + edgeSnapshot.getEntries().size()
                + " categories, " + graph.getEdgeCount() + " edges");
        System.out.println("CORE SMOKE PASSED");
    }
}
