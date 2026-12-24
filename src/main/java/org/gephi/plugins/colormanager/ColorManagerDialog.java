package org.gephi.plugins.colormanager;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ItemEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ListSelectionEvent;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumnModel;
import org.openide.windows.WindowManager;

/**
 * A non-modal colour editor for the node partition currently selected in
 * Gephi's Appearance panel.
 */
@SuppressWarnings("serial")
public final class ColorManagerDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private static final Color INK = new Color(17, 24, 39);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color SUCCESS = new Color(5, 122, 85);
    private static final Color ERROR = new Color(185, 28, 28);
    private static final Color ACCENT = new Color(37, 99, 235);
    private static final Color ACCENT_DARK = new Color(29, 78, 216);
    private static final Color PAGE = new Color(243, 246, 251);
    private static final Color BORDER = new Color(218, 225, 236);
    private static final Color ROW_BORDER = new Color(235, 239, 246);
    private static final Color SELECTED_ROW = new Color(219, 234, 254);

    private static final int MAX_UNDO = 40;
    private static final int APPLY_DELAY_MS = 45;

    private List<GephiColorSource.Choice> choices;
    private GephiColorSource.Snapshot snapshot;
    private Color[] initialColors;
    private final Deque<Color[]> undoStack = new ArrayDeque<Color[]>();
    private long changeVersion;
    private boolean updatingColumns;

    private final PaletteStore paletteStore = new PaletteStore();
    private final DefaultListModel<Palette> paletteModel = new DefaultListModel<Palette>();
    private List<Palette> palettes = new ArrayList<Palette>();
    private List<Palette> userPalettes = new ArrayList<Palette>();
    private String paletteLoadWarning;
    private File lastDirectory = new File(System.getProperty("user.home", "."));

    private final ScheduledExecutorService applyExecutor =
            Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "gephi-color-apply");
                    thread.setDaemon(true);
                    return thread;
                }
            });

    private JComboBox<GephiColorSource.Choice> columnBox;
    private JToggleButton nodeToggle;
    private JToggleButton edgeToggle;
    private String nodeChoiceKey;
    private String edgeChoiceKey;
    private JLabel summaryLabel;
    private JLabel openColumnLabel;
    private JTable table;
    private EntryTableModel entryModel;
    private JTextField hexField;
    private JButton applyHexButton;
    private JButton pickColorButton;
    private JButton undoButton;
    private JButton restoreButton;
    private JButton reloadButton;

    private JList<Palette> paletteList;
    private JLabel paletteDetailLabel;
    private JButton applyAllButton;
    private JButton applySelectedButton;
    private JButton savePaletteButton;
    private JButton deletePaletteButton;
    private JButton importButton;
    private JButton exportButton;
    private JLabel statusLabel;

    private ColorManagerDialog(Window owner, List<GephiColorSource.Choice> choices,
            GephiColorSource.Snapshot firstSnapshot) {
        super(owner, "颜色管理", ModalityType.MODELESS);
        this.choices = choices;
        this.snapshot = firstSnapshot;
        readUserPalettes();
        buildUi();
        installSnapshot(firstSnapshot);
        reloadPaletteLibrary(null);
        attachListeners();
        updateControls();
        if (paletteLoadWarning != null) {
            setStatus(paletteLoadWarning, ERROR);
        } else {
            setStatus("已读取「" + firstSnapshot.getColumnTitle() + "」的当前配色，共 "
                    + firstSnapshot.getEntries().size() + " 个类别。", MUTED);
        }
    }

    /** Opens the editor for the current Gephi workspace. */
    public static void open() throws ColorManagerException {
        List<GephiColorSource.Choice> available = GephiColorSource.candidates();
        GephiColorSource.Snapshot first = GephiColorSource.snapshot(available.get(0));
        Window owner = WindowManager.getDefault().getMainWindow();
        ColorManagerDialog dialog = new ColorManagerDialog(owner, available, first);
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    @Override
    public void dispose() {
        applyExecutor.shutdownNow();
        super.dispose();
    }

    // ------------------------------------------------------------------ UI --

    private void buildUi() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1060, 700));
        setSize(1120, 840);

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(PAGE);
        root.setBorder(new EmptyBorder(14, 18, 10, 18));
        setContentPane(root);

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setOpaque(false);
        JLabel title = new JLabel("颜色管理");
        title.setFont(titleFont(24));
        title.setForeground(INK);
        JLabel subtitle = new JLabel("当前节点或边分区的颜色与数量，实时读取自 Gephi。修改颜色会立刻写回当前图。");
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        subtitle.setForeground(MUTED);
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(14, 0));
        center.setOpaque(false);
        center.add(buildDataCard(), BorderLayout.CENTER);
        center.add(buildPaletteCard(), BorderLayout.EAST);
        root.add(center, BorderLayout.CENTER);

        statusLabel = new JLabel(" ");
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusLabel.setBorder(new EmptyBorder(2, 2, 0, 2));
        root.add(statusLabel, BorderLayout.SOUTH);

        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "close-color-manager");
        getRootPane().getActionMap().put("close-color-manager", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent event) {
                dispose();
            }
        });
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("control Z"), "undo-color-change");
        getRootPane().getActionMap().put("undo-color-change", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent event) {
                undo();
            }
        });
    }

    private JComponent buildDataCard() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setOpaque(true);
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true),
                new EmptyBorder(12, 14, 12, 14)));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);

        JPanel targetRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        targetRow.setOpaque(false);
        targetRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel targetLabel = new JLabel("颜色对象");
        targetLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        targetLabel.setForeground(MUTED);
        nodeToggle = new JToggleButton("节点");
        edgeToggle = new JToggleButton("边");
        nodeToggle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        edgeToggle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        nodeToggle.setFocusPainted(false);
        edgeToggle.setFocusPainted(false);
        nodeToggle.setPreferredSize(new Dimension(62, 27));
        edgeToggle.setPreferredSize(new Dimension(62, 27));
        nodeToggle.setToolTipText("只显示已用于节点颜色的分区列");
        edgeToggle.setToolTipText("只显示已用于边颜色的分区列");
        ButtonGroup elementGroup = new ButtonGroup();
        elementGroup.add(nodeToggle);
        elementGroup.add(edgeToggle);
        boolean initialEdge = snapshot != null && snapshot.isEdge();
        nodeToggle.setSelected(!initialEdge);
        edgeToggle.setSelected(initialEdge);
        targetRow.add(targetLabel);
        targetRow.add(nodeToggle);
        targetRow.add(edgeToggle);
        top.add(targetRow);
        top.add(Box.createVerticalStrut(5));

        JPanel headingRow = new JPanel(new BorderLayout(8, 2));
        headingRow.setOpaque(false);
        headingRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel heading = new JLabel("当前分区颜色");
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        heading.setForeground(INK);
        headingRow.add(heading, BorderLayout.WEST);

        JPanel columnWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        columnWrap.setOpaque(false);
        JLabel columnLabel = new JLabel("分类列");
        columnLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        columnLabel.setForeground(MUTED);
        columnBox = new JComboBox<GephiColorSource.Choice>();
        columnBox.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        columnBox.setPreferredSize(new Dimension(180, 29));
        columnBox.setToolTipText("选择要修改颜色的节点或边分类列");
        columnWrap.add(columnLabel);
        columnWrap.add(columnBox);
        headingRow.add(columnWrap, BorderLayout.EAST);

        JPanel summaryRow = new JPanel(new BorderLayout());
        summaryRow.setOpaque(false);
        summaryLabel = new JLabel(" ");
        summaryLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        summaryLabel.setForeground(MUTED);
        summaryRow.add(summaryLabel, BorderLayout.WEST);
        openColumnLabel = new JLabel(" ");
        openColumnLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        openColumnLabel.setForeground(MUTED);
        summaryRow.add(openColumnLabel, BorderLayout.EAST);
        headingRow.add(summaryRow, BorderLayout.SOUTH);
        top.add(headingRow);
        populateColumns(initialEdge, snapshot == null ? null : snapshot.getChoice().getKey());
        card.add(top, BorderLayout.NORTH);

        table = new JTable();
        table.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        table.setForeground(INK);
        table.setBackground(Color.WHITE);
        table.setSelectionBackground(SELECTED_ROW);
        table.setSelectionForeground(INK);
        table.setRowHeight(32);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(ROW_BORDER);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        JTableHeader tableHeader = table.getTableHeader();
        tableHeader.setReorderingAllowed(false);
        tableHeader.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        tableHeader.setBackground(new Color(248, 250, 252));
        tableHeader.setForeground(MUTED);
        tableHeader.setPreferredSize(new Dimension(0, 30));

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        tableScroll.getViewport().setBackground(Color.WHITE);
        tableScroll.setPreferredSize(new Dimension(600, 420));
        card.add(tableScroll, BorderLayout.CENTER);

        JPanel tools = new JPanel(new BorderLayout(0, 7));
        tools.setOpaque(false);
        JPanel hexRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        hexRow.setOpaque(false);
        JLabel hexLabel = new JLabel("选中颜色");
        hexLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        hexLabel.setForeground(INK);
        hexField = new JTextField(8);
        hexField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        hexField.setToolTipText("输入 #RRGGBB 或 RRGGBB，回车应用");
        hexField.setPreferredSize(new Dimension(94, 29));
        applyHexButton = new JButton("应用");
        applyHexButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        applyHexButton.setToolTipText("把输入的 HEX 颜色应用到选中的类别（可多选）");
        pickColorButton = new JButton("调色盘…");
        pickColorButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        pickColorButton.setToolTipText("用系统调色盘为选中的类别选择一种颜色");
        hexRow.add(hexLabel);
        hexRow.add(hexField);
        hexRow.add(applyHexButton);
        hexRow.add(pickColorButton);

        JPanel safetyRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        safetyRow.setOpaque(false);
        undoButton = new JButton("撤销上一步");
        undoButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        undoButton.setToolTipText("撤销最近一次改色，可连续撤销（Ctrl+Z）");
        restoreButton = new JButton("恢复打开时");
        restoreButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        restoreButton.setToolTipText("恢复到打开或重新读取该分区时的颜色");
        reloadButton = new JButton("重新读取");
        reloadButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        reloadButton.setToolTipText("重新从 Gephi 读取当前分区的颜色；会清空本窗口的撤销记录");
        JLabel hint = new JLabel("可按住 Ctrl / Shift 多选类别，再一起改色。");
        hint.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        hint.setForeground(MUTED);
        safetyRow.add(undoButton);
        safetyRow.add(restoreButton);
        safetyRow.add(reloadButton);
        safetyRow.add(hint);
        tools.add(hexRow, BorderLayout.NORTH);
        tools.add(safetyRow, BorderLayout.CENTER);
        card.add(tools, BorderLayout.SOUTH);
        return card;
    }

    private JComponent buildPaletteCard() {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setOpaque(true);
        card.setBackground(Color.WHITE);
        card.setPreferredSize(new Dimension(401, 0));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true),
                new EmptyBorder(12, 12, 12, 12)));

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BorderLayout(0, 2));
        JLabel title = new JLabel("配色库");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        title.setForeground(INK);
        JLabel sub = new JLabel("内置配色 + 我的配色；把选中的方案套到全部或选中类别。");
        sub.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        sub.setForeground(MUTED);
        heading.add(title, BorderLayout.NORTH);
        heading.add(sub, BorderLayout.CENTER);
        card.add(heading, BorderLayout.NORTH);

        paletteList = new JList<Palette>(paletteModel);
        paletteList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        paletteList.setFixedCellHeight(58);
        paletteList.setCellRenderer(new PaletteCardRenderer());
        paletteList.setBackground(Color.WHITE);
        paletteList.setVisibleRowCount(8);
        paletteList.setToolTipText("选择一套配色，然后应用到全部类别或当前选中的类别");
        JScrollPane scroll = new JScrollPane(paletteList);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.setPreferredSize(new Dimension(370, 388));
        card.add(scroll, BorderLayout.CENTER);

        JPanel controls = new JPanel();
        controls.setOpaque(false);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        paletteDetailLabel = new JLabel(" ");
        paletteDetailLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        paletteDetailLabel.setForeground(MUTED);
        paletteDetailLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        controls.add(paletteDetailLabel);
        controls.add(Box.createVerticalStrut(6));

        JPanel applyRow = new JPanel(new GridLayout(1, 2, 7, 0));
        applyRow.setOpaque(false);
        applyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        applyAllButton = primaryButton("应用到全部");
        applySelectedButton = new JButton("应用到选中");
        applySelectedButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        applySelectedButton.setToolTipText("按列表顺序套到选中的类别；可多选");
        applyRow.add(applyAllButton);
        applyRow.add(applySelectedButton);
        controls.add(applyRow);
        controls.add(Box.createVerticalStrut(7));

        JPanel manageRow = new JPanel(new GridLayout(1, 2, 7, 0));
        manageRow.setOpaque(false);
        manageRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        savePaletteButton = new JButton("保存为我的配色");
        savePaletteButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        savePaletteButton.setToolTipText("把当前所有类别的颜色按列表顺序保存为可重复使用的配色");
        deletePaletteButton = new JButton("删除我的配色");
        deletePaletteButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        deletePaletteButton.setToolTipText("只删除你保存的配色，不影响当前图上的颜色");
        manageRow.add(savePaletteButton);
        manageRow.add(deletePaletteButton);
        controls.add(manageRow);
        controls.add(Box.createVerticalStrut(7));

        JPanel fileRow = new JPanel(new GridLayout(1, 2, 7, 0));
        fileRow.setOpaque(false);
        fileRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        importButton = new JButton("导入配色…");
        importButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        importButton.setToolTipText("导入 GIMP Palette (.gpl) 或每行一个 #RRGGBB 的文本文件");
        exportButton = new JButton("导出配色…");
        exportButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        exportButton.setToolTipText("把选中的配色导出为 GIMP Palette (.gpl)");
        fileRow.add(importButton);
        fileRow.add(exportButton);
        controls.add(fileRow);
        controls.add(Box.createVerticalStrut(7));

        JLabel note = new JLabel("<html>类别多于配色色数时会按顺序循环使用。"
                + "<br>保存、导入或删除配色不会改变当前图；点“应用”才会改色。</html>");
        note.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        note.setForeground(MUTED);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        controls.add(note);
        card.add(controls, BorderLayout.SOUTH);
        return card;
    }

    private static JButton primaryButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        button.setBackground(ACCENT);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        try {
            button.setBorderPainted(false);
            button.setOpaque(true);
        } catch (RuntimeException ignored) {
            // Keep the plain look on unusual look-and-feels.
        }
        return button;
    }

    private static Font titleFont(int size) {
        return new Font(Font.SANS_SERIF, Font.BOLD, size);
    }

    private void attachListeners() {
        nodeToggle.addActionListener(event -> {
            if (nodeToggle.isSelected()) {
                switchElementType(false);
            }
        });
        edgeToggle.addActionListener(event -> {
            if (edgeToggle.isSelected()) {
                switchElementType(true);
            }
        });
        columnBox.addItemListener(event -> {
            if (event.getStateChange() == ItemEvent.SELECTED && !updatingColumns) {
                loadSelectedColumn();
            }
        });
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                updateSelectionControls();
            }
        });
        paletteList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                updatePaletteControls();
            }
        });
        hexField.addActionListener(event -> applyHexToSelected());
        applyHexButton.addActionListener(event -> applyHexToSelected());
        pickColorButton.addActionListener(event -> pickColorForSelected());
        undoButton.addActionListener(event -> undo());
        restoreButton.addActionListener(event -> restoreInitialColors());
        reloadButton.addActionListener(event -> reloadFromGephi());
        applyAllButton.addActionListener(event -> applyPalette(true));
        applySelectedButton.addActionListener(event -> applyPalette(false));
        savePaletteButton.addActionListener(event -> saveCurrentAsPalette());
        deletePaletteButton.addActionListener(event -> deleteSelectedPalette());
        importButton.addActionListener(event -> importPalette());
        exportButton.addActionListener(event -> exportSelectedPalette());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    int row = table.rowAtPoint(event.getPoint());
                    if (row >= 0) {
                        table.setRowSelectionInterval(row, row);
                        pickColorForSelected();
                    }
                }
            }
        });
    }

    // ----------------------------------------------------------- Data state --

    private List<GephiColorSource.Choice> choicesFor(boolean edge) {
        List<GephiColorSource.Choice> result = new ArrayList<GephiColorSource.Choice>();
        for (GephiColorSource.Choice choice : choices) {
            if (choice.isEdge() == edge) {
                result.add(choice);
            }
        }
        return result;
    }

    private void refreshElementToggleAvailability() {
        boolean hasNodes = !choicesFor(false).isEmpty();
        boolean hasEdges = !choicesFor(true).isEmpty();
        nodeToggle.setEnabled(hasNodes);
        edgeToggle.setEnabled(hasEdges);
        nodeToggle.setToolTipText(hasNodes ? "只显示已用于节点颜色的分区列"
                : "当前没有已用于节点颜色的分区列");
        edgeToggle.setToolTipText(hasEdges ? "只显示已用于边颜色的分区列"
                : "当前没有已用于边颜色的分区列");
    }

    private void populateColumns(boolean edge, String preferredKey) {
        List<GephiColorSource.Choice> filtered = choicesFor(edge);
        int selectedIndex = 0;
        if (preferredKey != null) {
            for (int i = 0; i < filtered.size(); i++) {
                if (preferredKey.equals(filtered.get(i).getKey())) {
                    selectedIndex = i;
                    break;
                }
            }
        }
        updatingColumns = true;
        try {
            columnBox.setModel(new DefaultComboBoxModel<GephiColorSource.Choice>(
                    filtered.toArray(new GephiColorSource.Choice[0])));
            if (!filtered.isEmpty()) {
                columnBox.setSelectedIndex(selectedIndex);
            }
        } finally {
            updatingColumns = false;
        }
        refreshElementToggleAvailability();
    }

    private void rememberSelectedChoice(GephiColorSource.Choice choice) {
        if (choice == null) {
            return;
        }
        if (choice.isEdge()) {
            edgeChoiceKey = choice.getKey();
        } else {
            nodeChoiceKey = choice.getKey();
        }
    }

    private void switchElementType(boolean edge) {
        List<GephiColorSource.Choice> filtered = choicesFor(edge);
        if (filtered.isEmpty()) {
            return;
        }
        GephiColorSource.Choice current = (GephiColorSource.Choice) columnBox.getSelectedItem();
        rememberSelectedChoice(current);
        populateColumns(edge, edge ? edgeChoiceKey : nodeChoiceKey);
        loadSelectedColumn();
    }

    private void installSnapshot(GephiColorSource.Snapshot next) {
        snapshot = next;
        entryModel = new EntryTableModel(next);
        table.setModel(entryModel);
        configureColumns();
        initialColors = next.getColors();
        undoStack.clear();
        changeVersion++;
        summaryLabel.setText(next.getEntries().size() + " 个类别 · " + next.getTotalElements() + " 个"
                + (next.isEdge() ? "边" : "节点"));
        openColumnLabel.setText("打开时：" + next.getColumnTitle());
        table.clearSelection();
        if (entryModel.getRowCount() > 0) {
            table.setRowSelectionInterval(0, 0);
        }
        updateControls();
    }

    private void configureColumns() {
        TableColumnModel columns = table.getColumnModel();
        if (columns.getColumnCount() < 4) {
            return;
        }
        columns.getColumn(0).setPreferredWidth(320);
        columns.getColumn(0).setMinWidth(180);
        columns.getColumn(1).setPreferredWidth(62);
        columns.getColumn(1).setMaxWidth(76);
        columns.getColumn(2).setPreferredWidth(60);
        columns.getColumn(2).setMaxWidth(76);
        columns.getColumn(3).setPreferredWidth(104);
        columns.getColumn(3).setMaxWidth(112);
        columns.getColumn(3).setCellRenderer(new ColorCellRenderer());
    }

    private void loadSelectedColumn() {
        GephiColorSource.Choice choice = (GephiColorSource.Choice) columnBox.getSelectedItem();
        if (choice == null) {
            return;
        }
        try {
            GephiColorSource.Snapshot loaded = GephiColorSource.snapshot(choice);
            installSnapshot(loaded);
            rememberSelectedChoice(choice);
            setStatus("已切换到「" + loaded.getColumnTitle() + "」，读取到 "
                    + loaded.getEntries().size() + " 个类别。", MUTED);
        } catch (ColorManagerException | RuntimeException ex) {
            setStatus(message(ex), ERROR);
        }
    }

    private void reloadFromGephi() {
        try {
            GephiColorSource.Choice current = (GephiColorSource.Choice) columnBox.getSelectedItem();
            String selectedKey = current == null ? null : current.getKey();
            boolean wantEdge = current != null && current.isEdge();
            List<GephiColorSource.Choice> fresh = GephiColorSource.candidates();
            updatingColumns = true;
            try {
                choices = fresh;
            } finally {
                updatingColumns = false;
            }
            populateColumns(wantEdge, selectedKey);
            GephiColorSource.Choice selected = (GephiColorSource.Choice) columnBox.getSelectedItem();
            if (selected == null) {
                throw new ColorManagerException("当前图没有可用于"
                        + (wantEdge ? "边" : "节点") + "颜色的分区列。");
            }
            GephiColorSource.Snapshot loaded = GephiColorSource.snapshot(selected);
            installSnapshot(loaded);
            rememberSelectedChoice(selected);
            setStatus("已重新读取「" + loaded.getColumnTitle() + "」的当前颜色；撤销记录已清空。", SUCCESS);
        } catch (ColorManagerException | RuntimeException ex) {
            setStatus(message(ex), ERROR);
        }
    }

    private void updateControls() {
        updateSelectionControls();
        updatePaletteControls();
    }

    private void updateSelectionControls() {
        if (snapshot == null) {
            return;
        }
        int[] selected = table.getSelectedRows();
        boolean hasSelection = selected.length > 0;
        if (hexField != null) {
            hexField.setEnabled(hasSelection);
            applyHexButton.setEnabled(hasSelection);
            pickColorButton.setEnabled(hasSelection);
            if (selected.length == 1) {
                hexField.setText(HexColor.format(snapshot.getEntry(selected[0]).getColor()));
            } else {
                hexField.setText("");
            }
        }
        if (undoButton != null) {
            undoButton.setEnabled(!undoStack.isEmpty());
            restoreButton.setEnabled(initialColors != null
                    && !Arrays.equals(snapshot.getColors(), initialColors));
        }
        if (applySelectedButton != null) {
            applySelectedButton.setEnabled(hasSelection && paletteList.getSelectedValue() != null);
        }
    }

    private void updatePaletteControls() {
        Palette selected = paletteList == null ? null : paletteList.getSelectedValue();
        boolean hasPalette = selected != null;
        if (paletteDetailLabel != null) {
            if (selected == null) {
                paletteDetailLabel.setText("请选择一套配色。");
            } else {
                paletteDetailLabel.setText(selected.size() + " 种颜色 · "
                        + (selected.isBuiltIn() ? "内置配色" : "我的配色")
                        + (selected.size() < snapshot.getEntries().size() ? " · 将循环使用" : ""));
            }
        }
        if (applyAllButton != null) {
            applyAllButton.setEnabled(hasPalette);
            applySelectedButton.setEnabled(hasPalette && table != null && table.getSelectedRowCount() > 0);
            exportButton.setEnabled(hasPalette);
            deletePaletteButton.setEnabled(hasPalette && !selected.isBuiltIn());
            savePaletteButton.setEnabled(snapshot != null);
        }
    }

    private void updateAfterColorChange() {
        table.repaint();
        updateSelectionControls();
        updatePaletteControls();
    }

    private void applyHexToSelected() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            setStatus("请先在列表中选择至少一个类别。", ERROR);
            return;
        }
        final Color parsed;
        try {
            parsed = HexColor.parse(hexField.getText());
        } catch (IllegalArgumentException ex) {
            setStatus(ex.getMessage(), ERROR);
            return;
        }
        hexField.setText(HexColor.format(parsed));
        applyColorToRows(rows, parsed, "已把 " + HexColor.format(parsed)
                + " 应用到 " + rows.length + " 个类别。");
    }

    private void pickColorForSelected() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            setStatus("请先在列表中选择至少一个类别。", ERROR);
            return;
        }
        Color chosen = JColorChooser.showDialog(this, "选择类别颜色",
                snapshot.getEntry(rows[0]).getColor());
        if (chosen != null) {
            applyColorToRows(rows, chosen, "已把 " + HexColor.format(chosen)
                    + " 应用到 " + rows.length + " 个类别。");
        }
    }

    private void applyColorToRows(int[] rows, Color color, String successMessage) {
        if (snapshot == null) {
            return;
        }
        Color[] before = snapshot.getColors();
        Color[] after = before.clone();
        for (int row : rows) {
            if (row >= 0 && row < after.length) {
                after[row] = color;
            }
        }
        if (Arrays.equals(before, after)) {
            setStatus("所选类别的颜色没有变化。", MUTED);
            return;
        }
        pushUndo(before);
        snapshot.setColors(after);
        updateAfterColorChange();
        scheduleApply(successMessage);
    }

    private void applyPalette(boolean allRows) {
        Palette palette = paletteList.getSelectedValue();
        if (palette == null) {
            setStatus("请先在配色库中选择一套配色。", ERROR);
            return;
        }
        int[] rows;
        if (allRows) {
            rows = new int[snapshot.getEntries().size()];
            for (int i = 0; i < rows.length; i++) {
                rows[i] = i;
            }
        } else {
            rows = table.getSelectedRows();
        }
        if (rows.length == 0) {
            setStatus("请先在颜色列表中选择要应用配色的类别，或改用“应用到全部”。", ERROR);
            return;
        }
        List<Color> colors = palette.getColors();
        Color[] before = snapshot.getColors();
        Color[] after = before.clone();
        for (int i = 0; i < rows.length; i++) {
            after[rows[i]] = colors.get(i % colors.size());
        }
        if (Arrays.equals(before, after)) {
            setStatus("所选类别已经是这套配色的对应颜色，无需改动。", MUTED);
            return;
        }
        pushUndo(before);
        snapshot.setColors(after);
        updateAfterColorChange();
        String success = "已把「" + palette.getName() + "」应用到 " + rows.length + " 个类别"
                + (colors.size() < rows.length ? "（颜色按顺序循环使用）。" : "。");
        scheduleApply(success);
    }

    private void pushUndo(Color[] state) {
        undoStack.push(state);
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
    }

    private void undo() {
        if (undoStack.isEmpty()) {
            return;
        }
        Color[] previous = undoStack.pop();
        snapshot.setColors(previous);
        updateAfterColorChange();
        scheduleApply("已撤销上一步改色。");
    }

    private void restoreInitialColors() {
        if (snapshot == null || initialColors == null) {
            return;
        }
        Color[] before = snapshot.getColors();
        Color[] restored = initialColors.clone();
        if (Arrays.equals(before, restored)) {
            setStatus("当前颜色已经是打开时的状态。", MUTED);
            return;
        }
        pushUndo(before);
        snapshot.setColors(restored);
        updateAfterColorChange();
        scheduleApply("已恢复为打开时的颜色。");
    }

    private void scheduleApply(String successMessage) {
        final GephiColorSource.Choice choice = snapshot.getChoice();
        final long version = ++changeVersion;
        if (!applyExecutor.isShutdown()) {
            applyExecutor.schedule(() -> {
                try {
                    GephiColorSource.apply(choice);
                    SwingUtilities.invokeLater(() -> {
                        if (isDisplayable() && version == changeVersion) {
                            setStatus(successMessage + " 已写回 Gephi。", SUCCESS);
                        }
                    });
                } catch (ColorManagerException | RuntimeException ex) {
                    SwingUtilities.invokeLater(() -> {
                        if (isDisplayable() && version == changeVersion) {
                            setStatus("颜色已改动，但写回 Gephi 失败：" + message(ex) + "。", ERROR);
                        }
                    });
                }
            }, APPLY_DELAY_MS, TimeUnit.MILLISECONDS);
        }
    }

    // ---------------------------------------------------------- Palette ops --

    private void readUserPalettes() {
        paletteLoadWarning = null;
        try {
            userPalettes = paletteStore.loadUserPalettes();
        } catch (IOException | RuntimeException ex) {
            userPalettes = new ArrayList<Palette>();
            paletteLoadWarning = "读取“我的配色”失败：" + message(ex);
        }
    }

    private void reloadPaletteLibrary(String selectName) {
        Palette current = selectName == null && paletteList != null
                ? paletteList.getSelectedValue() : null;
        String wanted = selectName != null ? selectName
                : current == null ? null : current.getName();
        palettes = new ArrayList<Palette>();
        palettes.addAll(PaletteCatalog.builtIn());
        palettes.addAll(userPalettes);
        paletteModel.clear();
        for (Palette palette : palettes) {
            paletteModel.addElement(palette);
        }
        int selectedIndex = 0;
        if (wanted != null) {
            for (int i = 0; i < palettes.size(); i++) {
                if (palettes.get(i).getName().equals(wanted)) {
                    selectedIndex = i;
                    break;
                }
            }
        }
        if (!palettes.isEmpty()) {
            paletteList.setSelectedIndex(selectedIndex);
        }
        updatePaletteControls();
    }

    private void saveCurrentAsPalette() {
        if (snapshot == null) {
            return;
        }
        String suggested = "我的配色 " + (userPalettes.size() + 1);
        String raw = (String) JOptionPane.showInputDialog(this,
                "把当前 " + snapshot.getEntries().size() + " 个类别的颜色按列表顺序保存：",
                "保存为我的配色", JOptionPane.PLAIN_MESSAGE, null, null, suggested);
        if (raw == null) {
            return;
        }
        String name = raw.trim();
        if (name.isEmpty()) {
            setStatus("配色名称不能为空。", ERROR);
            return;
        }
        if (name.length() > 80 || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            setStatus("配色名称需为单行，且不超过 80 个字符。", ERROR);
            return;
        }
        if (builtInNameExists(name)) {
            setStatus("“" + name + "”与内置配色重名，请换一个名称。", ERROR);
            return;
        }
        try {
            if (paletteStore.userPaletteExists(name)) {
                int answer = JOptionPane.showConfirmDialog(this,
                        "“我的配色”里已经有「" + name + "」。要覆盖它吗？",
                        "覆盖我的配色", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (answer != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            Palette saved = paletteStore.saveUserPalette(name, Arrays.asList(snapshot.getColors()));
            readUserPalettes();
            reloadPaletteLibrary(saved.getName());
            setStatus("已保存「" + saved.getName() + "」到“我的配色”（"
                    + saved.size() + " 种颜色）。当前图颜色不变。", SUCCESS);
        } catch (IOException | RuntimeException ex) {
            setStatus("保存配色失败：" + message(ex), ERROR);
        }
    }

    private void deleteSelectedPalette() {
        Palette selected = paletteList.getSelectedValue();
        if (selected == null) {
            setStatus("请先选择要删除的“我的配色”。", ERROR);
            return;
        }
        if (selected.isBuiltIn()) {
            setStatus("内置配色不能删除；可以另存为“我的配色”后再修改。", MUTED);
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "从“我的配色”中删除「" + selected.getName() + "」？\n"
                + "不会改变当前图上的颜色。",
                "删除我的配色", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            paletteStore.deleteUserPalette(selected.getName());
            readUserPalettes();
            reloadPaletteLibrary(null);
            setStatus("已删除“我的配色”「" + selected.getName() + "」。", SUCCESS);
        } catch (IOException | RuntimeException ex) {
            setStatus("删除配色失败：" + message(ex), ERROR);
        }
    }

    private void exportSelectedPalette() {
        Palette selected = paletteList.getSelectedValue();
        if (selected == null) {
            setStatus("请先选择要导出的配色。", ERROR);
            return;
        }
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setDialogTitle("导出配色为 GIMP Palette");
        chooser.setFileFilter(new FileNameExtensionFilter("GIMP Palette (*.gpl)", "gpl"));
        chooser.setSelectedFile(new File(lastDirectory, safeFileName(selected.getName()) + ".gpl"));
        int answer = chooser.showSaveDialog(this);
        if (answer != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File target = ensureExtension(chooser.getSelectedFile(), ".gpl");
        if (target.exists()) {
            int overwrite = JOptionPane.showConfirmDialog(this,
                    "文件已存在：\n" + target.getAbsolutePath() + "\n要覆盖它吗？",
                    "确认导出", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }
        try {
            PaletteIO.write(selected, target.toPath());
            lastDirectory = target.getParentFile() == null ? lastDirectory : target.getParentFile();
            setStatus("已导出「" + selected.getName() + "」→ " + target.getName()
                    + "（" + selected.size() + " 种颜色）。", SUCCESS);
        } catch (IOException | RuntimeException ex) {
            setStatus("导出配色失败：" + message(ex), ERROR);
        }
    }

    private void importPalette() {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setDialogTitle("导入配色文件");
        chooser.setFileFilter(new FileNameExtensionFilter(
                "配色文件 (*.gpl, *.txt, *.hex)", "gpl", "txt", "hex"));
        int answer = chooser.showOpenDialog(this);
        if (answer != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File source = chooser.getSelectedFile();
        final Palette read;
        try {
            read = PaletteIO.read(source.toPath());
        } catch (IOException | IllegalArgumentException ex) {
            setStatus("导入配色失败：" + message(ex), ERROR);
            return;
        }
        if (read.size() > 500) {
            setStatus("配色文件包含 " + read.size() + " 种颜色，超过 500 色上限。", ERROR);
            return;
        }
        String name = read.getName().trim();
        if (name.isEmpty()) {
            name = source.getName().replaceFirst("\\.[^.]+$", "");
        }
        if (builtInNameExists(name)) {
            name = name + "（导入）";
        }
        if (name.length() > 80) {
            name = name.substring(0, 80);
        }
        try {
            if (paletteStore.userPaletteExists(name)) {
                int overwrite = JOptionPane.showConfirmDialog(this,
                        "“我的配色”里已经有「" + name + "」。要覆盖它吗？",
                        "覆盖我的配色", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (overwrite != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            Palette saved = paletteStore.saveUserPalette(name, read.getColors());
            lastDirectory = source.getParentFile() == null ? lastDirectory : source.getParentFile();
            readUserPalettes();
            reloadPaletteLibrary(saved.getName());
            setStatus("已导入「" + saved.getName() + "」（" + saved.size()
                    + " 种颜色）到“我的配色”。当前图颜色不变。", SUCCESS);
        } catch (IOException | RuntimeException ex) {
            setStatus("导入配色失败：" + message(ex), ERROR);
        }
    }

    private boolean builtInNameExists(String name) {
        for (Palette palette : PaletteCatalog.builtIn()) {
            if (palette.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static String safeFileName(String name) {
        String safe = name.replaceAll("[\\\\/:*?\"<>|]+", "_").trim();
        return safe.isEmpty() ? "palette" : safe;
    }

    private static File ensureExtension(File file, String extension) {
        String path = file.getAbsolutePath();
        if (!path.toLowerCase(Locale.ROOT).endsWith(extension)) {
            path = path + extension;
        }
        return new File(path);
    }

    private void setStatus(String text, Color color) {
        if (statusLabel != null) {
            statusLabel.setText(text == null || text.trim().isEmpty() ? " " : text);
            statusLabel.setForeground(color);
            statusLabel.setToolTipText(text);
        }
    }

    private static String message(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName() : message;
    }

    // -------------------------------------------------------------- Models --

    private final class EntryTableModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;
        private static final String[] COLUMNS = {"类别", "数量", "占比", "当前颜色"};
        private final GephiColorSource.Snapshot modelSnapshot;

        EntryTableModel(GephiColorSource.Snapshot snapshot) {
            this.modelSnapshot = snapshot;
        }

        @Override
        public int getRowCount() {
            return modelSnapshot.getEntries().size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            switch (column) {
                case 0:
                    return String.class;
                case 1:
                    return Integer.class;
                case 2:
                    return String.class;
                case 3:
                    return Color.class;
                default:
                    return Object.class;
            }
        }

        @Override
        public Object getValueAt(int row, int column) {
            GephiColorSource.Entry entry = modelSnapshot.getEntry(row);
            switch (column) {
                case 0:
                    return entry.getLabel();
                case 1:
                    return entry.getCount();
                case 2:
                    return String.format(Locale.ROOT, "%.1f%%", modelSnapshot.getPercentage(row));
                case 3:
                    return entry.getColor();
                default:
                    return "";
            }
        }
    }

    private final class ColorCellRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable source, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(source, "", isSelected, hasFocus, row, column);
            setHorizontalAlignment(SwingConstants.LEFT);
            setBorder(new EmptyBorder(0, 8, 0, 4));
            if (value instanceof Color) {
                Color color = (Color) value;
                setIcon(new ColorSwatchIcon(color, 16));
                setText(HexColor.format(color));
                setToolTipText(HexColor.format(color));
            } else {
                setIcon(null);
                setText(value == null ? "" : String.valueOf(value));
            }
            return this;
        }
    }

    private final class PaletteCardRenderer extends JPanel implements javax.swing.ListCellRenderer<Palette> {

        private static final long serialVersionUID = 1L;
        private final JLabel nameLabel = new JLabel();
        private final JLabel metaLabel = new JLabel();
        private final PaletteStrip strip = new PaletteStrip();

        PaletteCardRenderer() {
            super(new BorderLayout(0, 5));
            setOpaque(true);
            JPanel top = new JPanel(new BorderLayout(6, 0));
            top.setOpaque(false);
            nameLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            nameLabel.setForeground(INK);
            metaLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            metaLabel.setForeground(MUTED);
            metaLabel.setHorizontalAlignment(SwingConstants.RIGHT);
            top.add(nameLabel, BorderLayout.CENTER);
            top.add(metaLabel, BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            add(strip, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Palette> list,
                Palette value, int index, boolean isSelected, boolean cellHasFocus) {
            setBackground(isSelected ? new Color(236, 244, 255) : Color.WHITE);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(isSelected ? new Color(147, 187, 250) : Color.WHITE, 1, true),
                    new EmptyBorder(6, 9, 7, 9)));
            if (value == null) {
                nameLabel.setText("");
                metaLabel.setText("");
                strip.setColors(new ArrayList<Color>());
            } else {
                nameLabel.setText(value.getName());
                metaLabel.setText((value.isBuiltIn() ? "内置" : "我的") + " · " + value.size() + " 色");
                strip.setColors(value.getColors());
            }
            return this;
        }
    }

    private static final class PaletteStrip extends JComponent {

        private static final long serialVersionUID = 1L;
        private List<Color> colors = new ArrayList<Color>();

        PaletteStrip() {
            setPreferredSize(new Dimension(300, 18));
            setMinimumSize(new Dimension(80, 18));
        }

        void setColors(List<Color> colors) {
            this.colors = colors == null ? new ArrayList<Color>() : colors;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth();
                int height = getHeight();
                if (width <= 1 || height <= 1 || colors.isEmpty()) {
                    return;
                }
                Shape oldClip = g.getClip();
                g.setClip(new RoundRectangle2D.Float(0.5f, 0.5f, width - 1f, height - 1f, 6f, 6f));
                int count = colors.size();
                for (int i = 0; i < count; i++) {
                    int x0 = (int) Math.floor(i * width / (double) count);
                    int x1 = (int) Math.ceil((i + 1) * width / (double) count);
                    g.setColor(colors.get(i));
                    g.fillRect(x0, 0, Math.max(1, x1 - x0), height);
                }
                g.setClip(oldClip);
                g.setColor(new Color(203, 213, 225));
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(0, 0, width - 1, height - 1, 6, 6);
            } finally {
                g.dispose();
            }
        }
    }

    private static final class ColorSwatchIcon implements Icon {

        private final Color color;
        private final int size;

        ColorSwatchIcon(Color color, int size) {
            this.color = color;
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(x + 1, y + 1, size - 2, size - 2, 4, 4);
                g.setColor(new Color(15, 23, 42, 45));
                g.drawRoundRect(x, y, size - 1, size - 1, 4, 4);
            } finally {
                g.dispose();
            }
        }
    }
}
