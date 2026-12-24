import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.Node;
import org.gephi.plugins.colormanager.ColorManagerDialog;
import org.gephi.plugins.colormanager.GephiColorSource;
import org.gephi.plugins.colormanager.Palette;
import org.gephi.project.api.Project;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.ProjectImpl;
import org.openide.util.Lookup;

/**
 * Exercises the real Swing dialog on a COPY of a real Gephi project.
 * No operating-system mouse/keyboard input is sent and the copy is not saved.
 */
public final class ColorManagerDialogSmoke {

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

    private static Map<Integer, Integer> histogram(Graph graph) {
        Map<Integer, Integer> result = new HashMap<Integer, Integer>();
        for (Node node : graph.getNodes()) {
            int rgb = node.getColor().getRGB() & 0xffffff;
            Integer count = result.get(rgb);
            result.put(rgb, count == null ? 1 : count + 1);
        }
        return result;
    }

    private static boolean matches(GephiColorSource.Snapshot snapshot, Graph graph) {
        Map<Integer, Integer> expected = new HashMap<Integer, Integer>();
        for (GephiColorSource.Entry entry : snapshot.getEntries()) {
            int rgb = entry.getColor().getRGB() & 0xffffff;
            Integer count = expected.get(rgb);
            expected.put(rgb, (count == null ? 0 : count) + entry.getCount());
        }
        return expected.equals(histogram(graph));
    }

    private static int paletteIndex(JList<Palette> list, String text) {
        DefaultListModel<Palette> model = (DefaultListModel<Palette>) list.getModel();
        for (int i = 0; i < model.getSize(); i++) {
            if (model.getElementAt(i).getName().contains(text)) {
                return i;
            }
        }
        return -1;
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
            throw new IllegalArgumentException("usage: ColorManagerDialogSmoke <copy.gephi> <output-dir>");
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
        GephiColorSource.Choice activeChoice = null;
        GephiColorSource.Snapshot activeSnapshot = null;
        List<GephiColorSource.Choice> activeChoices = null;
        Workspace activeWorkspace = null;
        for (Workspace workspace : project.getWorkspaces()) {
            ((ProjectImpl) project).setCurrentWorkspace(workspace);
            Graph graph = Lookup.getDefault().lookup(GraphController.class)
                    .getGraphModel(workspace).getGraph();
            List<GephiColorSource.Choice> choices = GephiColorSource.candidates();
            for (GephiColorSource.Choice choice : choices) {
                GephiColorSource.Snapshot snapshot = GephiColorSource.snapshot(choice);
                System.out.println("workspace=" + workspace.getName() + " choice=" + choice.getColumnId()
                        + " matchesCurrentlyApplied=" + matches(snapshot, graph));
                if (activeChoice == null && matches(snapshot, graph)) {
                    activeChoice = choice;
                    activeSnapshot = snapshot;
                    activeChoices = new ArrayList<GephiColorSource.Choice>(choices);
                    activeWorkspace = workspace;
                }
            }
        }
        if (activeChoice == null) {
            throw new AssertionError("Could not find a partition matching the current node colours");
        }
        // In a normal Gephi window the Appearance panel puts its selected
        // function first. This headless window has no panel, so mimic that.
        activeChoices.remove(activeChoice);
        activeChoices.add(0, activeChoice);
        ((ProjectImpl) project).setCurrentWorkspace(activeWorkspace);
        Graph graph = Lookup.getDefault().lookup(GraphController.class)
                .getGraphModel(activeWorkspace).getGraph();
        Map<Integer, Integer> originalHistogram = histogram(graph);
        final Color[] originalColors = activeSnapshot.getColors();
        System.out.println("active workspace=" + activeWorkspace.getName() + " choice=" + activeChoice.getColumnId()
                + " entries=" + activeSnapshot.getEntries().size() + " nodes=" + activeSnapshot.getTotalNodes());

        Constructor<ColorManagerDialog> constructor = ColorManagerDialog.class.getDeclaredConstructor(
                Window.class, List.class, GephiColorSource.Snapshot.class);
        constructor.setAccessible(true);
        final GephiColorSource.Choice choice = activeChoice;
        final List<GephiColorSource.Choice> choices = activeChoices;
        final GephiColorSource.Snapshot snapshot = activeSnapshot;
        ColorManagerDialog[] holder = new ColorManagerDialog[1];
        onEdt(() -> {
            try {
                ColorManagerDialog dialog = constructor.newInstance(null, choices, snapshot);
                dialog.setLocation(-20000, -20000);
                dialog.setVisible(true);
                holder[0] = dialog;
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        final ColorManagerDialog dialog = holder[0];
        onEdt(dialog::validate);
        Thread.sleep(500);

        final JLabel summaryLabel = (JLabel) field(dialog, "summaryLabel");
        final JLabel statusLabel = (JLabel) field(dialog, "statusLabel");
        final JTable table = (JTable) field(dialog, "table");
        final JComboBox<?> columnBox = (JComboBox<?>) field(dialog, "columnBox");
        final JToggleButton nodeToggle = (JToggleButton) field(dialog, "nodeToggle");
        final JToggleButton edgeToggle = (JToggleButton) field(dialog, "edgeToggle");
        final JList<?> paletteList = (JList<?>) field(dialog, "paletteList");
        final JTextField hexField = (JTextField) field(dialog, "hexField");
        final JButton applyHexButton = (JButton) field(dialog, "applyHexButton");
        final JButton undoButton = (JButton) field(dialog, "undoButton");
        final JButton restoreButton = (JButton) field(dialog, "restoreButton");
        final JButton applyAllButton = (JButton) field(dialog, "applyAllButton");
        System.out.println("columnBox=" + columnBox.getSelectedItem() + " summary=" + summaryLabel.getText()
                + " rows=" + table.getRowCount() + " palettes=" + paletteList.getModel().getSize()
                + " status=" + statusLabel.getText());
        check(table.getRowCount() == activeSnapshot.getEntries().size(), "table row count");
        check(summaryLabel.getText().contains("个类别") && summaryLabel.getText().contains("个节点"),
                "summary did not populate");
        check(paletteList.getModel().getSize() >= 15, "palette library not populated");
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "dialog-initial.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        // The compact node/edge switch above the heading filters the column list.
        check(nodeToggle.isSelected() || edgeToggle.isSelected(), "one element toggle should be selected");
        check(!(nodeToggle.isSelected() && edgeToggle.isSelected()), "only one element type can be selected");
        check(nodeToggle.isEnabled(), "node toggle should be enabled for the sample project");
        check(edgeToggle.isEnabled(), "edge toggle should be enabled for the sample project");
        for (int i = 0; i < columnBox.getItemCount(); i++) {
            GephiColorSource.Choice item = (GephiColorSource.Choice) columnBox.getItemAt(i);
            check(item.isEdge() == edgeToggle.isSelected(), "dropdown should contain only the selected element type");
        }
        if (edgeToggle.isEnabled()) {
            onEdt(edgeToggle::doClick);
            Thread.sleep(500);
            GephiColorSource.Snapshot edgeView =
                    (GephiColorSource.Snapshot) field(dialog, "snapshot");
            check(edgeView.isEdge(), "edge toggle did not load an edge partition");
            check(summaryLabel.getText().contains("个边"), "edge summary should mention 边");
            check(table.getRowCount() == edgeView.getEntries().size(), "edge view row count");
            for (int i = 0; i < columnBox.getItemCount(); i++) {
                GephiColorSource.Choice item = (GephiColorSource.Choice) columnBox.getItemAt(i);
                check(item.isEdge(), "edge view dropdown contains a node partition");
            }
            System.out.println("edge toggle: column=" + columnBox.getSelectedItem()
                    + " summary=" + summaryLabel.getText() + " rows=" + table.getRowCount());
            onEdt(() -> {
                try {
                    saveWindow(dialog, new File(outDir, "dialog-edge.png"));
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            });
            onEdt(nodeToggle::doClick);
            Thread.sleep(500);
            GephiColorSource.Snapshot nodeAgain =
                    (GephiColorSource.Snapshot) field(dialog, "snapshot");
            check(!nodeAgain.isEdge(), "node toggle did not return to node partition");
            check(summaryLabel.getText().contains("个节点"), "node summary after return");
            check(treeHasOnlyNodes(columnBox), "node view still contains an edge partition");
            System.out.println("node toggle back: column=" + columnBox.getSelectedItem()
                    + " rows=" + table.getRowCount());
        }

        final int okabe = ((DefaultListModel<Palette>) paletteList.getModel()).getSize() > 0
                ? paletteIndex((JList<Palette>) paletteList, "Okabe") : -1;
        check(okabe >= 0, "could not find Okabe-Ito palette");
        final int finalOkabe = okabe;
        onEdt(() -> {
            paletteList.setSelectedIndex(finalOkabe);
            check(applyAllButton.isEnabled(), "apply-all should be enabled after selecting a palette");
            applyAllButton.doClick();
        });
        Thread.sleep(900);
        final GephiColorSource.Snapshot live = (GephiColorSource.Snapshot) field(dialog, "snapshot");
        Palette okabePalette = (Palette) paletteList.getSelectedValue();
        for (int i = 0; i < live.getEntries().size(); i++) {
            int actual = live.getEntry(i).getColor().getRGB() & 0xffffff;
            int expected = okabePalette.getColors().get(i % okabePalette.size()).getRGB() & 0xffffff;
            check(actual == expected, "palette colour mismatch at row " + i);
        }
        Set<Integer> allowed = new HashSet<Integer>();
        for (Color color : okabePalette.getColors()) {
            allowed.add(color.getRGB() & 0xffffff);
        }
        for (Node node : graph.getNodes()) {
            check(allowed.contains(node.getColor().getRGB() & 0xffffff),
                    "Gephi graph not repainted with the palette");
        }
        check(undoButton.isEnabled(), "undo should be enabled");
        check(restoreButton.isEnabled(), "restore should be enabled");
        System.out.println("palette applied and written back: " + statusLabel.getText());
        check(statusLabel.getText().contains("已写回 Gephi"), "status should confirm write-back");
        onEdt(() -> {
            try {
                saveWindow(dialog, new File(outDir, "dialog-applied.png"));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        final Color beforeHex = live.getEntry(0).getColor();
        onEdt(() -> {
            table.setRowSelectionInterval(0, 0);
            hexField.setText("#123456");
            applyHexButton.doClick();
        });
        Thread.sleep(900);
        check((live.getEntry(0).getColor().getRGB() & 0xffffff) == 0x123456,
                "HEX colour not applied to selected category");
        check(statusLabel.getText().contains("已写回 Gephi"), "HEX write-back status");
        System.out.println("HEX edit wrote back: " + statusLabel.getText());
        onEdt(undoButton::doClick);
        Thread.sleep(900);
        check(live.getEntry(0).getColor().equals(beforeHex), "undo did not restore the previous colour");
        System.out.println("undo status: " + statusLabel.getText());
        onEdt(restoreButton::doClick);
        Thread.sleep(900);
        check(Arrays.equals(live.getColors(), originalColors),
                "restore-to-open did not restore the original partition colours");
        check(originalHistogram.equals(histogram(graph)), "Gephi graph not restored to original colours");
        System.out.println("restore-to-open status: " + statusLabel.getText());

        if (columnBox.getItemCount() > 1) {
            onEdt(() -> columnBox.setSelectedIndex(1));
            Thread.sleep(500);
            GephiColorSource.Snapshot switched = (GephiColorSource.Snapshot) field(dialog, "snapshot");
            System.out.println("switched column=" + switched.getColumnTitle() + " rows=" + table.getRowCount());
            check(table.getRowCount() == switched.getEntries().size(), "table row count after column switch");
        }
        onEdt(dialog::dispose);
        pc.closeCurrentProject();
        if (unexpected.get() != null) {
            throw new AssertionError("Uncaught EDT exception", unexpected.get());
        }
        System.out.println("DIALOG SMOKE PASSED");
    }

    private static boolean treeHasOnlyNodes(JComboBox<?> box) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (((GephiColorSource.Choice) box.getItemAt(i)).isEdge()) {
                return false;
            }
        }
        return box.getItemCount() > 0;
    }
}
