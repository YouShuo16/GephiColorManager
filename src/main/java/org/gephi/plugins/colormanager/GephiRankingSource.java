package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.gephi.appearance.api.AppearanceController;
import org.gephi.appearance.api.AppearanceModel;
import org.gephi.appearance.api.Function;
import org.gephi.appearance.api.Ranking;
import org.gephi.appearance.api.RankingFunction;
import org.gephi.appearance.plugin.RankingElementColorTransformer;
import org.gephi.appearance.plugin.RankingElementColorTransformer.LinearGradient;
import org.gephi.desktop.appearance.AppearanceUIController;
import org.gephi.desktop.appearance.AppearanceUIModel;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.openide.util.Lookup;

/**
 * Reads and applies the colour gradient of a node or edge ranking from
 * Gephi's Appearance panel.
 */
public final class GephiRankingSource {

    private GephiRankingSource() {
    }

    /** One numeric ranking column that can use a colour gradient. */
    public static final class Choice {

        private final Function function;
        private final boolean edge;
        private final String key;
        private final String title;

        Choice(Function function, boolean edge) {
            this.function = function;
            this.edge = edge;
            this.key = (edge ? "E:" : "N:") + function.getId();
            String label = function.toString();
            this.title = label == null || label.trim().isEmpty() ? function.getId() : label;
        }

        public boolean isEdge() {
            return edge;
        }

        public String getElementLabel() {
            return edge ? "边" : "节点";
        }

        public String getKey() {
            return key;
        }

        public String getTitle() {
            return title;
        }

        public String getQualifiedTitle() {
            return getElementLabel() + " · " + title;
        }

        @Override
        public String toString() {
            return getQualifiedTitle();
        }
    }

    /** A snapshot of the transformer's gradient and the ranking's domain. */
    public static final class Snapshot {

        private final Choice choice;
        private final RankingFunction function;
        private final Ranking ranking;
        private final Graph graph;
        private final RankingElementColorTransformer transformer;
        private final Gradient gradient;
        private final double minValue;
        private final double maxValue;
        private final int totalElements;

        Snapshot(Choice choice, RankingFunction function, Ranking ranking, Graph graph,
                RankingElementColorTransformer transformer, Gradient gradient,
                double minValue, double maxValue, int totalElements) {
            this.choice = choice;
            this.function = function;
            this.ranking = ranking;
            this.graph = graph;
            this.transformer = transformer;
            this.gradient = gradient;
            this.minValue = minValue;
            this.maxValue = maxValue;
            this.totalElements = totalElements;
        }

        public Choice getChoice() {
            return choice;
        }

        public String getColumnTitle() {
            return choice.getTitle();
        }

        public Gradient getGradient() {
            return gradient;
        }

        public double getMinValue() {
            return minValue;
        }

        public double getMaxValue() {
            return maxValue;
        }

        public int getTotalElements() {
            return totalElements;
        }

        public boolean isEdge() {
            return choice.isEdge();
        }

        /** Applies the currently chosen gradient to this live function. */
        public void applyToGephi(Gradient next) throws ColorManagerException {
            apply(choice, next);
        }

        /** Used by tests and by the preview to inspect the live colours. */
        public RankingElementColorTransformer getTransformer() {
            return transformer;
        }

        public Ranking getRanking() {
            return ranking;
        }

        public Graph getGraph() {
            return graph;
        }
    }

    /**
     * Lists node and edge colour rankings, with the function currently shown
     * in Gephi's Appearance panel first.
     */
    public static List<Choice> candidates() throws ColorManagerException {
        ProjectController projectController = Lookup.getDefault().lookup(ProjectController.class);
        if (projectController == null || !projectController.hasCurrentProject()) {
            throw new ColorManagerException("请先在 Gephi 中打开或新建一个项目。");
        }
        Workspace workspace = projectController.getCurrentWorkspace();
        if (workspace == null) {
            throw new ColorManagerException("当前没有可用的工作区。");
        }
        AppearanceUIController uiController = Lookup.getDefault().lookup(AppearanceUIController.class);
        if (uiController == null) {
            throw new ColorManagerException("未找到 Gephi 的外观面板，请确认插件与 Gephi 0.11.4 匹配。");
        }
        AppearanceUIModel uiModel = uiController.getModel(workspace);
        AppearanceController appearanceController = uiController.getAppearanceController();
        if (appearanceController == null) {
            throw new ColorManagerException("未能访问 Gephi 外观控制器。");
        }
        AppearanceModel appearanceModel = appearanceController.getModel(workspace);
        Function selected = uiModel == null ? null : uiModel.getSelectedFunction();
        List<Choice> choices = new ArrayList<Choice>();
        Set<String> seen = new HashSet<String>();
        addChoices(appearanceModel.getNodeFunctions(), false, choices, seen);
        addChoices(appearanceModel.getEdgeFunctions(), true, choices, seen);
        if (choices.isEmpty()) {
            throw new ColorManagerException(
                    "当前项目没有可用于颜色渐变的数值排名。\n"
                    + "请先在“外观 → 节点 / 边 → 排名（Ranking）”中选择一个数值列。");
        }
        Collections.sort(choices, new Comparator<Choice>() {
            @Override
            public int compare(Choice a, Choice b) {
                return a.getQualifiedTitle().compareToIgnoreCase(b.getQualifiedTitle());
            }
        });
        if (selected != null && selected.isValid() && selected.isRanking()
                && selected instanceof RankingFunction
                && selected.getTransformer() instanceof RankingElementColorTransformer) {
            String selectedKey = (Edge.class.equals(selected.getElementClass()) ? "E:" : "N:")
                    + selected.getId();
            for (int i = 0; i < choices.size(); i++) {
                if (selectedKey.equals(choices.get(i).getKey())) {
                    Choice first = choices.remove(i);
                    choices.add(0, first);
                    break;
                }
            }
        }
        return choices;
    }

    private static void addChoices(Function[] functions, boolean edge,
            List<Choice> choices, Set<String> seen) {
        if (functions == null) {
            return;
        }
        for (Function function : functions) {
            if (!function.isValid() || !function.isRanking() || !(function instanceof RankingFunction)) {
                continue;
            }
            if (!(function.getTransformer() instanceof RankingElementColorTransformer)) {
                continue;
            }
            String key = (edge ? "E:" : "N:") + function.getId();
            if (!seen.add(key)) {
                continue;
            }
            choices.add(new Choice(function, edge));
        }
    }

    /** Reads the live ranking transformer's stops and value domain. */
    public static Snapshot snapshot(Choice choice) throws ColorManagerException {
        if (choice == null) {
            throw new ColorManagerException("请选择要调整渐变的数值排名列。");
        }
        if (!(choice.function instanceof RankingFunction) || !choice.function.isValid()) {
            throw new ColorManagerException("所选排名已经失效，请重新打开颜色管理窗口。");
        }
        RankingFunction rankingFunction = (RankingFunction) choice.function;
        Ranking ranking;
        Graph graph;
        try {
            ranking = rankingFunction.getRanking();
            graph = rankingFunction.getGraph();
        } catch (RuntimeException ex) {
            throw new ColorManagerException("无法读取当前排名，请确认该排名仍应用于节点或边颜色。", ex);
        }
        if (ranking == null || graph == null) {
            throw new ColorManagerException("无法读取当前排名，请确认该排名仍应用于节点或边颜色。");
        }
        RankingElementColorTransformer transformer;
        try {
            transformer = (RankingElementColorTransformer) rankingFunction.getTransformer();
        } catch (RuntimeException ex) {
            throw new ColorManagerException("无法读取当前渐变的颜色设置。", ex);
        }
        LinearGradient linear = transformer.getLinearGradient();
        Color[] colors = linear.getColors();
        float[] positions = linear.getPositions();
        Gradient gradient;
        try {
            gradient = new Gradient(colors, positions);
        } catch (IllegalArgumentException ex) {
            throw new ColorManagerException("当前排名的渐变设置无效：" + ex.getMessage(), ex);
        }
        Number min = ranking.getMinValue(graph);
        Number max = ranking.getMaxValue(graph);
        int total = choice.isEdge() ? graph.getEdgeCount() : graph.getNodeCount();
        if (total <= 0 || min == null || max == null) {
            throw new ColorManagerException("当前排名的图里没有可着色的" + choice.getElementLabel() + "。");
        }
        return new Snapshot(choice, rankingFunction, ranking, graph, transformer,
                gradient, min.doubleValue(), max.doubleValue(), total);
    }

    /**
     * Writes a gradient to the chosen ranking and repaints the graph through
     * Gephi's Appearance controller.
     */
    public static void apply(Choice choice, Gradient gradient) throws ColorManagerException {
        if (choice == null || !(choice.function instanceof RankingFunction)
                || !choice.function.isValid()) {
            throw new ColorManagerException("所选排名已经失效，请点击“重新读取”。");
        }
        if (gradient == null) {
            throw new ColorManagerException("没有可应用的渐变。");
        }
        AppearanceController controller = Lookup.getDefault().lookup(AppearanceController.class);
        if (controller == null) {
            throw new ColorManagerException("未能访问 Gephi 外观控制器。");
        }
        try {
            RankingElementColorTransformer transformer =
                    (RankingElementColorTransformer) choice.function.getTransformer();
            transformer.setColors(gradient.copyColors());
            transformer.setColorPositions(gradient.copyPositions());
            controller.transform(choice.function);
        } catch (RuntimeException ex) {
            throw new ColorManagerException("写入 Gephi 失败：" + message(ex), ex);
        }
    }

    public static Gradient gradientFromTransformer(RankingElementColorTransformer transformer) {
        LinearGradient linear = transformer.getLinearGradient();
        return new Gradient(linear.getColors(), linear.getPositions());
    }

    private static String message(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
