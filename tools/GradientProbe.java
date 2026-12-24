import java.io.File;
import java.util.List;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.plugins.colormanager.GephiRankingSource;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.ProjectImpl;
import org.openide.util.Lookup;

/** Dumps the node and edge rankings available in a real Gephi project. */
public final class GradientProbe {
    public static void main(String[] args) throws Exception {
        ProjectController pc = Lookup.getDefault().lookup(ProjectController.class);
        org.gephi.project.api.Project project = pc.openProject(new File(args[0]));
        for (Workspace ws : project.getWorkspaces()) {
            ((ProjectImpl) project).setCurrentWorkspace(ws);
            Graph g = Lookup.getDefault().lookup(GraphController.class).getGraphModel(ws).getGraph();
            System.out.println("WORKSPACE " + ws.getName() + " nodes=" + g.getNodeCount() + " edges=" + g.getEdgeCount());
            List<GephiRankingSource.Choice> choices = GephiRankingSource.candidates();
            for (GephiRankingSource.Choice c : choices) {
                try {
                    GephiRankingSource.Snapshot s = GephiRankingSource.snapshot(c);
                    System.out.println("  " + c.getKey() + " | " + c.getQualifiedTitle() + " | n="
                            + s.getTotalElements() + " | range=" + s.getMinValue() + ".." + s.getMaxValue()
                            + " | stops=" + s.getGradient().size());
                } catch (Throwable t) {
                    System.out.println("  ERROR " + c.getKey() + " " + t);
                }
            }
        }
        pc.closeCurrentProject();
        System.exit(0);
    }
}
