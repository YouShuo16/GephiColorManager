package org.gephi.plugins.colormanager;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.gephi.appearance.api.AppearanceController;
import org.gephi.appearance.api.AppearanceModel;
import org.gephi.appearance.api.Function;
import org.gephi.appearance.api.Partition;
import org.gephi.appearance.api.PartitionFunction;
import org.gephi.appearance.plugin.PartitionElementColorTransformer;
import org.gephi.desktop.appearance.AppearanceUIController;
import org.gephi.desktop.appearance.AppearanceUIModel;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.openide.util.Lookup;

/**
 * Reads and applies colours for the node-colour partition currently selected
 * in Gephi's Appearance panel. It deliberately has no dependency on the
 * separate legend-exporter plugin.
 */
public final class GephiColorSource {

    private GephiColorSource() {
    }

    /** One node or edge partition column which can be used as a colouring scheme. */
    public static final class Choice {

        private final Function function;
        private final String columnId;
        private final String title;
        private final boolean edge;

        Choice(Function function, String columnId, String title, boolean edge) {
            this.function = function;
            this.columnId = columnId;
            this.title = title;
            this.edge = edge;
        }

        public String getColumnId() {
            return columnId;
        }

        public String getTitle() {
            return title;
        }

        public boolean isEdge() {
            return edge;
        }

        public String getElementLabel() {
            return edge ? "边" : "节点";
        }

        public String getQualifiedTitle() {
            return getElementLabel() + " · " + title;
        }

        /** Stable identity even when a node and an edge column share an id. */
        public String getKey() {
            return (edge ? "E:" : "N:") + columnId;
        }

        @Override
        public String toString() {
            return getQualifiedTitle();
        }
    }

    /** One category (partition value), its current colour and its node count. */
    public static final class Entry {

        private final Object value;
        private final String label;
        private final int count;
        private Color color;

        Entry(Object value, String label, Color color, int count) {
            this.value = value;
            this.label = label;
            this.color = color;
            this.count = count;
        }

        public Object getValue() {
            return value;
        }

        public String getLabel() {
            return label;
        }

        public Color getColor() {
            return color;
        }

        public int getCount() {
            return count;
        }
    }

    /** A snapshot bound to the live Gephi partition and graph. */
    public static final class Snapshot {

        private final Choice choice;
        private final Partition partition;
        private final Graph graph;
        private final List<Entry> entries;
        private final int totalNodes;

        Snapshot(Choice choice, Partition partition, Graph graph, List<Entry> entries, int totalNodes) {
            this.choice = choice;
            this.partition = partition;
            this.graph = graph;
            this.entries = entries;
            this.totalNodes = totalNodes;
        }

        public Choice getChoice() {
            return choice;
        }

        public String getColumnTitle() {
            return choice.getTitle();
        }

        public List<Entry> getEntries() {
            return Collections.unmodifiableList(entries);
        }

        public Entry getEntry(int row) {
            return entries.get(row);
        }

        public int getTotalNodes() {
            return totalNodes;
        }

        public int getTotalElements() {
            return totalNodes;
        }

        public boolean isEdge() {
            return choice.isEdge();
        }

        public float getPercentage(int row) {
            if (totalNodes <= 0) {
                return 0f;
            }
            return 100f * entries.get(row).getCount() / totalNodes;
        }

        public Color[] getColors() {
            Color[] colors = new Color[entries.size()];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = entries.get(i).getColor();
            }
            return colors;
        }

        public void setEntryColor(int row, Color color) {
            if (color == null) {
                throw new IllegalArgumentException("颜色不能为空。");
            }
            Entry entry = entries.get(row);
            entry.color = color;
            partition.setColor(entry.getValue(), color);
        }

        public void setColors(Color[] colors) {
            if (colors == null || colors.length != entries.size()) {
                throw new IllegalArgumentException("颜色数量与类别数量不一致。");
            }
            for (int i = 0; i < colors.length; i++) {
                setEntryColor(i, colors[i]);
            }
        }
    }

    public static boolean hasProject() {
        ProjectController projectController = Lookup.getDefault().lookup(ProjectController.class);
        return projectController != null && projectController.hasCurrentProject();
    }

    /**
     * Returns all node and edge partition columns of the current workspace,
     * with the currently selected column first.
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
                    "当前项目没有可用的节点或边分类列。\n"
                    + "请先在“外观 → 节点 / 边 → 分区（Partition）”中按一列分类并着色，再回来管理颜色。");
        }
        Collections.sort(choices, new Comparator<Choice>() {
            @Override
            public int compare(Choice a, Choice b) {
                return a.getQualifiedTitle().compareToIgnoreCase(b.getQualifiedTitle());
            }
        });
        if (selected != null && selected.isValid() && selected.isPartition()
                && selected.getTransformer() instanceof PartitionElementColorTransformer) {
            String selectedKey = null;
            try {
                Partition selectedPartition = ((PartitionFunction) selected).getPartition();
                if (selectedPartition != null && selectedPartition.getColumn() != null) {
                    selectedKey = (Edge.class.equals(selected.getElementClass()) ? "E:" : "N:")
                            + selectedPartition.getColumn().getId();
                }
            } catch (RuntimeException ignored) {
                // Falling back to the first candidate is still useful.
            }
            if (selectedKey != null) {
                for (int i = 0; i < choices.size(); i++) {
                    if (selectedKey.equals(choices.get(i).getKey())) {
                        Choice first = choices.remove(i);
                        choices.add(0, first);
                        break;
                    }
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
            if (!function.isValid() || !function.isPartition()
                    || !(function.getTransformer() instanceof PartitionElementColorTransformer)) {
                continue;
            }
            Partition partition;
            try {
                partition = ((PartitionFunction) function).getPartition();
            } catch (RuntimeException ex) {
                continue;
            }
            if (partition == null || partition.getColumn() == null) {
                continue;
            }
            Column column = partition.getColumn();
            String id = column.getId();
            if (!seen.add((edge ? "E:" : "N:") + id)) {
                continue;
            }
            String title = column.getTitle();
            if (title == null || title.trim().isEmpty()) {
                title = id;
            }
            choices.add(new Choice(function, id, title, edge));
        }
    }

    /** Reads the current colours and counts of one chosen partition. */
    public static Snapshot snapshot(Choice choice) throws ColorManagerException {
        if (choice == null) {
            throw new ColorManagerException("请选择要管理颜色的节点或边分类列。");
        }
        if (!(choice.function instanceof PartitionFunction) || !choice.function.isValid()) {
            throw new ColorManagerException("所选分类列已经失效，请重新打开颜色管理窗口。");
        }
        PartitionFunction partitionFunction = (PartitionFunction) choice.function;
        Partition partition;
        Graph graph;
        try {
            partition = partitionFunction.getPartition();
            graph = partitionFunction.getGraph();
        } catch (RuntimeException ex) {
            throw new ColorManagerException("无法读取当前分类，请确认该分类仍应用于节点或边颜色。", ex);
        }
        if (partition == null || graph == null) {
            throw new ColorManagerException("无法读取当前分类，请确认该分类仍应用于节点或边颜色。");
        }
        List<Entry> entries = new ArrayList<Entry>();
        Collection<?> values = partition.getSortedValues(graph);
        if (values != null) {
            for (Object value : values) {
                String label = value == null ? "（空值）" : String.valueOf(value);
                Color color = partition.getColor(value);
                if (color == null) {
                    color = Partition.DEFAULT_COLOR;
                }
                entries.add(new Entry(value, label, color, partition.count(value, graph)));
            }
        }
        if (entries.isEmpty()) {
            throw new ColorManagerException("该分类列在当前图中没有可显示的类别。");
        }
        return new Snapshot(choice, partition, graph, entries, partition.getElementCount(graph));
    }

    /**
     * Re-applies the partition's colour function to Gephi's visible graph.
     * The caller may invoke this off the EDT after partition colours changed.
     */
    public static void apply(Choice choice) throws ColorManagerException {
        if (choice == null || choice.function == null || !choice.function.isValid()) {
            throw new ColorManagerException("所选分类列已经失效，请点击“重新读取”。");
        }
        AppearanceController controller = Lookup.getDefault().lookup(AppearanceController.class);
        if (controller == null) {
            throw new ColorManagerException("未能访问 Gephi 外观控制器。");
        }
        try {
            controller.transform(choice.function);
        } catch (RuntimeException ex) {
            throw new ColorManagerException("写入 Gephi 失败：" + message(ex), ex);
        }
    }

    private static String message(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
