import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.Node;
import org.gephi.plugins.colormanager.GephiRankingSource;
import org.gephi.plugins.colormanager.Gradient;
import org.gephi.plugins.colormanager.GradientCatalog;
import org.gephi.plugins.colormanager.GradientColorDialog;
import org.gephi.project.api.Project;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.ProjectImpl;
import org.openide.util.Lookup;

/**
 * Exercises the real Ranking dialog on a COPY of a real Gephi project.
 * No operating-system input is sent and the copy is never saved.
 */
public final class GradientDialogSmoke {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void onEdt(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        if (failure.get() != null) {
            throw new RuntimeException(failure.get());
        }
    }

    private static void saveWindow(Window window, File file) throws Exception {
        BufferedImage image = new BufferedImage(window.getWidth(), window.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            window.printAll(graphics);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", file);
        System.out.println("saved " + file + " " + image.getWidth() + "x" + image.getHeight());
    }

    private static Map<Integer, Integer> nodeHistogram(Graph graph) {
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

    private static boolean sameGradient(Gradient a, Gradient b) {
        if (a == null || b == null || a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.getColor(i).getRGB() != b.getColor(i).getRGB()
                    || Math.abs(a.getPosition(i) - b.getPosition(i)) > 0.0001f) {
                return false;
            }
        }
        return true;
    }

    private static String describe(Gradient g) {
        if (g == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder(g.size() + " stops");
        for (int i = 0; i < g.size(); i++) {
            out.append(' ').append(String.format("%06x@%.3f",
                    g.getColor(i).getRGB() & 0xffffff, g.getPosition(i)));
        }
        return out.toString();
    }

    private static GephiRankingSource.Choice find(JComboBox<GephiRankingSource.Choice> box, String keyPart) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).getKey().contains(keyPart)) {
                return box.getItemAt(i);
            }
        }
        return null;
    }

    public static void main(String[] args) {
        try {
            run(args);
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void run(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: GradientDialogSmoke <copy.gephi> <output-dir>");
        }
        File outDir = new File(args[1]);
        outDir.mkdirs();
        try {
            UIManager.setLookAndFeel((javax.swing.LookAndFeel) Class.forName("com.formdev.flatlaf.FlatLightLaf")
                    .getDeclaredConstructor().newInstance());
        } catch (Exception ignored) {
            // Default Swing L&F is acceptable for the screenshot.
        }
        AtomicReference<Throwable> unexpected = new AtomicReference<Throwable>();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            unexpected.compareAndSet(null, error);
            error.printStackTrace();
        });

        ProjectController pc = Lookup.getDefault().lookup(ProjectController.class);
        Project project = pc.openProject(new File(args[0]));
        Workspace chosenWorkspace = null;
        boolean hasNode = false;
        boolean hasEdge = false;
        for (Workspace ws : project.getWorkspaces()) {
            ((ProjectImpl) project).setCurrentWorkspace(ws);
            for (GephiRankingSource.Choice c : GephiRankingSource.candidates()) {
                hasNode |= !c.isEdge() && c.getKey().contains("RankingElementColorTransformer_degree");
                hasEdge |= c.isEdge() && c.getKey().contains("RankingElementColorTransformer_column_e_corr");
            }
            if (hasNode && hasEdge) {
                chosenWorkspace = ws;
                break;
            }
        }
        check(chosenWorkspace != null, "no workspace with node degree + edge correlation rankings");
        ((ProjectImpl) project).setCurrentWorkspace(chosenWorkspace);
        Graph graph = Lookup.getDefault().lookup(GraphController.class).getGraphModel(chosenWorkspace).getGraph();
        System.out.println("workspace=" + chosenWorkspace.getName() + " nodes=" + graph.getNodeCount()
                + " edges=" + graph.getEdgeCount());

        Constructor<GradientColorDialog> constructor = GradientColorDialog.class.getDeclaredConstructor(Window.class);
        constructor.setAccessible(true);
        GradientColorDialog[] holder = new GradientColorDialog[1];
        onEdt(() -> {
            try {
                GradientColorDialog dialog = constructor.newInstance((Window) null);
                dialog.setLocation(-20000, -20000);
                dialog.setVisible(true);
                holder[0] = dialog;
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        final GradientColorDialog dialog = holder[0];
        onEdt(dialog::validate);
        Thread.sleep(500);

        final JComboBox<GephiRankingSource.Choice> rankingBox =
                (JComboBox<GephiRankingSource.Choice>) field(dialog, "rankingBox");
        final JLabel summaryLabel = (JLabel) field(dialog, "summaryLabel");
        final JLabel statusLabel = (JLabel) field(dialog, "statusLabel");
        final JList<?> stopList = (JList<?>) field(dialog, "stopList");
        final JList<?> presetList = (JList<?>) field(dialog, "presetList");
        final JTextField hexField = (JTextField) field(dialog, "hexField");
        final JButton applyStopButton = (JButton) field(dialog, "applyStopButton");
        final JButton addStopButton = (JButton) field(dialog, "addStopButton");
        final JButton undoButton = (JButton) field(dialog, "undoButton");
        final JButton resetButton = (JButton) field(dialog, "resetButton");
        final JButton applyPresetButton = (JButton) field(dialog, "applyPresetButton");
        final JButton applyButton = (JButton) field(dialog, "applyButton");

        GephiRankingSource.Choice nodeChoice = find(rankingBox,
                "RankingElementColorTransformer_degree");
        check(nodeChoice != null, "node degree candidate missing from dialog");
        onEdt(() -> rankingBox.setSelectedItem(nodeChoice));
        Thread.sleep(300);
        GephiRankingSource.Snapshot nodeSnapshot =
                (GephiRankingSource.Snapshot) field(dialog, "snapshot");
        check(nodeSnapshot != null && !nodeSnapshot.isEdge(), "node ranking did not load");
        System.out.println("node ranking loaded: " + summaryLabel.getText());
        check(summaryLabel.getText().contains("个节点"), "node summary missing 节点");
        check(stopList.getModel().getSize() == nodeSnapshot.getGradient().size(), "stop list size");
        check(statusLabel.getText().contains("已读取"), "read status");
        final Gradient original = nodeSnapshot.getGradient();
        final Map<Integer, Integer> nodeBefore = nodeHistogram(graph);
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "gradient-initial.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        // A preset edit and Undo must stay in the preview, not change Gephi.
        onEdt(() -> {
            presetList.setSelectedIndex(0);
            applyPresetButton.doClick();
            check(undoButton.isEnabled(), "undo should be enabled after preset preview");
        });
        final Gradient preview = (Gradient) field(dialog, "workingGradient");
        System.out.println("preview: " + describe(preview));
        check(preview.size() == 10, "Viridis preset should have 10 stops");
        check(sameGradient(GephiRankingSource.snapshot(nodeChoice).getGradient(), original),
                "preset preview wrote to the ranking too early");
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "gradient-preset-preview.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        onEdt(undoButton::doClick);
        Gradient afterUndo = (Gradient) field(dialog, "workingGradient");
        check(sameGradient(afterUndo, original), "undo did not return to the preview before the preset");
        check(statusLabel.getText().contains("仅预览"), "undo status should say preview-only");
        check(sameGradient(GephiRankingSource.snapshot(nodeChoice).getGradient(), original),
                "undo wrote to Gephi unexpectedly");
        System.out.println("undo preview-only passed: " + statusLabel.getText());

        // Now deliberately apply the preset to the live ranking.
        onEdt(() -> {
            presetList.setSelectedIndex(0);
            applyPresetButton.doClick();
            applyButton.doClick();
        });
        Thread.sleep(700);
        GephiRankingSource.Snapshot nodeApplied = GephiRankingSource.snapshot(nodeChoice);
        check(sameGradient(nodeApplied.getGradient(), preview), "applied node gradient mismatch");
        check(!nodeHistogram(graph).equals(nodeBefore), "node graph colours did not change after apply");
        check(statusLabel.getText().contains("写回 Gephi"), "apply status");
        System.out.println("node apply passed: " + statusLabel.getText());
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "gradient-applied.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        // Add a stop (preview only), then apply, then undo preview.
        int beforeAdd = ((Gradient) field(dialog, "workingGradient")).size();
        onEdt(addStopButton::doClick);
        Gradient withExtraStop = (Gradient) field(dialog, "workingGradient");
        check(withExtraStop.size() == beforeAdd + 1, "add stop did not extend preview");
        check(sameGradient(GephiRankingSource.snapshot(nodeChoice).getGradient(), preview),
                "add stop wrote to Gephi too early");
        onEdt(applyButton::doClick);
        Thread.sleep(500);
        check(GephiRankingSource.snapshot(nodeChoice).getGradient().size() == beforeAdd + 1,
                "added stop not applied");
        onEdt(undoButton::doClick);
        check(sameGradient(GephiRankingSource.snapshot(nodeChoice).getGradient(), withExtraStop),
                "undo after apply should keep the applied gradient live");
        check(((Gradient) field(dialog, "workingGradient")).size() == beforeAdd,
                "undo should restore previous preview");
        onEdt(resetButton::doClick);
        check(sameGradient((Gradient) field(dialog, "workingGradient"), withExtraStop),
                "reset-to-applied did not restore the live gradient");
        System.out.println("add stop / apply / undo / reset passed");

        // Custom HEX + position edit must also remain preview-only until apply.
        onEdt(() -> {
            stopList.setSelectedIndex(0);
            hexField.setText("#123456");
            applyStopButton.doClick();
        });
        Gradient hexEdited = (Gradient) field(dialog, "workingGradient");
        check((hexEdited.getColor(0).getRGB() & 0xffffff) == 0x123456, "HEX stop edit failed");
        check(sameGradient(GephiRankingSource.snapshot(nodeChoice).getGradient(), withExtraStop),
                "HEX stop edit wrote too early");
        onEdt(undoButton::doClick);
        check((((Gradient) field(dialog, "workingGradient")).getColor(0).getRGB() & 0xffffff)
                == (withExtraStop.getColor(0).getRGB() & 0xffffff), "undo HEX edit");
        System.out.println("custom HEX edit preview passed");

        // Switch to the edge ranking: the same dialog exposes edge gradients.
        GephiRankingSource.Choice edgeChoice = find(rankingBox,
                "RankingElementColorTransformer_column_e_corr");
        check(edgeChoice != null, "edge correlation candidate missing from dialog");
        onEdt(() -> rankingBox.setSelectedItem(edgeChoice));
        Thread.sleep(300);
        GephiRankingSource.Snapshot edgeSnapshot =
                (GephiRankingSource.Snapshot) field(dialog, "snapshot");
        check(edgeSnapshot != null && edgeSnapshot.isEdge(), "edge ranking did not load");
        check(summaryLabel.getText().contains("个边"), "edge summary missing 个边");
        System.out.println("edge ranking loaded: " + summaryLabel.getText());
        Map<Integer, Integer> edgeBefore = edgeHistogram(graph);
        onEdt(() -> {
            presetList.setSelectedIndex(9); // RdBu · 红蓝发散
            applyPresetButton.doClick();
        });
        Gradient edgePreview = (Gradient) field(dialog, "workingGradient");
        onEdt(applyButton::doClick);
        Thread.sleep(700);
        GephiRankingSource.Snapshot edgeApplied = GephiRankingSource.snapshot(edgeChoice);
        check(sameGradient(edgeApplied.getGradient(), edgePreview), "applied edge gradient mismatch");
        check(!edgeHistogram(graph).equals(edgeBefore), "edge graph colours did not change after apply");
        check(statusLabel.getText().contains("写回 Gephi"), "edge apply status");
        System.out.println("edge apply passed: " + edgePreview.size() + " stops; " + statusLabel.getText());
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "gradient-edge-applied.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        onEdt(dialog::dispose);
        pc.closeCurrentProject();
        if (unexpected.get() != null) {
            throw new AssertionError("Uncaught EDT exception", unexpected.get());
        }
        System.out.println("GRADIENT DIALOG SMOKE PASSED");
    }
}
