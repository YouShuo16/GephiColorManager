import java.awt.Color;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.Node;
import org.gephi.plugins.colormanager.GephiRankingSource;
import org.gephi.plugins.colormanager.Gradient;
import org.gephi.plugins.colormanager.GradientCatalog;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.ProjectImpl;
import org.openide.util.Lookup;

/** Real-project checks for node/edge Ranking colour gradients. */
public final class GradientColorSmoke {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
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
        return Arrays.equals(a.copyColors(), b.copyColors())
                && Arrays.equals(a.copyPositions(), b.copyPositions());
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
            throw new IllegalArgumentException("usage: GradientColorSmoke <copy.gephi> <output-dir>");
        }

        Gradient sample = Gradient.even(Arrays.asList(Color.RED, Color.GREEN, Color.BLUE));
        check(sample.size() == 3 && sample.colorAt(0f).equals(Color.RED)
                && sample.colorAt(1f).equals(Color.BLUE), "gradient interpolation");
        Gradient expanded = sample.withStopInLargestGap();
        check(expanded.size() == 4, "insert stop");
        check(expanded.withoutStop(1).size() == 3, "remove stop");
        check(sample.reversed().getColor(0).equals(Color.BLUE), "reverse gradient");
        try {
            sample.withStop(1, Color.BLACK, 1.1f);
            throw new AssertionError("invalid stop position accepted");
        } catch (IllegalArgumentException expected) {
            // expected
        }
        check(GradientCatalog.builtIn().size() >= 10, "built-in gradient count");
        System.out.println("gradient math passed: inserts, removes, reverses and validates stops");

        ProjectController projectController = Lookup.getDefault().lookup(ProjectController.class);
        check(projectController != null, "ProjectController lookup");
        projectController.openProject(new File(args[0]));
        check(projectController.hasCurrentProject(), "project opened");
        Workspace workspace = projectController.getCurrentWorkspace();
        Graph graph = Lookup.getDefault().lookup(GraphController.class).getGraphModel(workspace).getGraph();
        List<GephiRankingSource.Choice> choices = GephiRankingSource.candidates();
        System.out.println("ranking choices: " + choices.size());
        GephiRankingSource.Choice nodeChoice = null;
        GephiRankingSource.Choice edgeChoice = null;
        for (GephiRankingSource.Choice candidate : choices) {
            if (!candidate.isEdge() && candidate.getKey().contains("RankingElementColorTransformer")
                    && (nodeChoice == null || candidate.getKey().contains("degree"))) {
                if (nodeChoice == null || !nodeChoice.getKey().contains("degree")) {
                    nodeChoice = candidate;
                }
            }
            if (candidate.isEdge() && candidate.getKey().contains("RankingElementColorTransformer")
                    && (edgeChoice == null || candidate.getKey().contains("corr"))) {
                if (edgeChoice == null || !edgeChoice.getKey().contains("corr")) {
                    edgeChoice = candidate;
                }
            }
        }
        check(nodeChoice != null, "no node ranking choice");
        check(edgeChoice != null, "no edge ranking choice");
        System.out.println("picked node ranking: " + nodeChoice.getKey());
        System.out.println("picked edge ranking: " + edgeChoice.getKey());

        testRanking(nodeChoice, graph, GradientCatalog.builtIn().get(0).toGradient(),
                "node", true);
        testRanking(edgeChoice, graph, GradientCatalog.builtIn().get(9).toGradient(),
                "edge", false);
        System.out.println("GRADIENT SMOKE PASSED");
    }

    private static void testRanking(GephiRankingSource.Choice choice, Graph graph,
            Gradient next, String label, boolean node) throws Exception {
        GephiRankingSource.Snapshot snapshot = GephiRankingSource.snapshot(choice);
        check(snapshot.getTotalElements() == (node ? graph.getNodeCount() : graph.getEdgeCount()),
                label + " ranking total");
        check(snapshot.getMaxValue() >= snapshot.getMinValue(), label + " ranking range");
        Gradient original = snapshot.getGradient();
        check(original.size() >= 2, label + " original gradient stops");

        // Applying a Ranking replaces the currently visible colour function
        // for that element class.  Record the colouring produced by the
        // ranking's own original gradient as the baseline to restore.
        snapshot.applyToGephi(original);
        Map<Integer, Integer> before = node ? nodeHistogram(graph) : edgeHistogram(graph);
        snapshot.applyToGephi(next);
        Map<Integer, Integer> after = node ? nodeHistogram(graph) : edgeHistogram(graph);
        check(!before.equals(after), label + " histogram did not change after gradient apply");
        GephiRankingSource.Snapshot reread = GephiRankingSource.snapshot(choice);
        check(sameGradient(next, reread.getGradient()), label + " gradient round-trip");

        reread.applyToGephi(original);
        Map<Integer, Integer> restored = node ? nodeHistogram(graph) : edgeHistogram(graph);
        check(before.equals(restored), label + " original colouring not restored");
        System.out.println(label + " ranking passed: " + snapshot.getColumnTitle() + " | "
                + snapshot.getTotalElements() + " elements | " + original.size() + " -> "
                + next.size() + " stops");
    }
}
