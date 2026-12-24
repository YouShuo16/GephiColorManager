package org.gephi.plugins.colormanager;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.text.DecimalFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import org.gephi.appearance.plugin.RankingElementColorTransformer;
import org.openide.windows.WindowManager;

/**
 * A focus-friendly editor for the numeric Ranking colour gradient currently
 * selected in Gephi's Appearance panel.  Category colours live in
 * {@link ColorManagerDialog}; this dialog handles continuous node or edge
 * rankings such as degree, weight, or a numeric attribute.
 */
@SuppressWarnings("serial")
public final class GradientColorDialog extends JDialog {

    private static final long serialVersionUID = 1L;
    private static final int MAX_UNDO = 40;

    private static final Color INK = new Color(17, 24, 39);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color SUCCESS = new Color(5, 122, 85);
    private static final Color ERROR = new Color(185, 28, 28);
    private static final Color ACCENT = new Color(37, 99, 235);
    private static final Color PAGE = new Color(243, 246, 251);
    private static final Color BORDER = new Color(218, 225, 236);

    private final DefaultComboBoxModel<GephiRankingSource.Choice> choiceModel =
            new DefaultComboBoxModel<GephiRankingSource.Choice>();
    private final JComboBox<GephiRankingSource.Choice> rankingBox =
            new JComboBox<GephiRankingSource.Choice>(choiceModel);
    private final JLabel summaryLabel = new JLabel(" ");
    private final JLabel openLabel = new JLabel(" ");
    private final JLabel domainLabel = new JLabel(" ");
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel presetNote = new JLabel(" ");
    private final GradientBar previewBar = new GradientBar();
    private final GradientBar appliedBar = new GradientBar();
    private final DefaultListModel<StopItem> stopModel = new DefaultListModel<StopItem>();
    private final JList<StopItem> stopList = new JList<StopItem>(stopModel);
    private final JList<GradientCatalog.Preset> presetList =
            new JList<GradientCatalog.Preset>(GradientCatalog.builtIn().toArray(
                    new GradientCatalog.Preset[0]));
    private final JTextField hexField = new JTextField();
    private final JSpinner positionSpinner = new JSpinner(
            new SpinnerNumberModel(0, 0, 100, 1));
    private final JButton applyStopButton = button("应用色标");
    private final JButton pickColorButton = button("选择颜色…");
    private final JButton addStopButton = button("添加色标");
    private final JButton removeStopButton = button("删除色标");
    private final JButton reverseButton = button("反转渐变");
    private final JButton undoButton = button("撤销上一步");
    private final JButton resetButton = button("还原为已应用");
    private final JButton reloadButton = button("重新读取");
    private final JButton applyPresetButton = button("套用所选预设（仅预览）");
    private final JButton applyButton = primaryButton("应用到 Gephi");

    private final Deque<Gradient> undoStack = new ArrayDeque<Gradient>();
    private GephiRankingSource.Snapshot snapshot;
    private Gradient workingGradient;
    private Gradient appliedGradient;
    private boolean updating;

    private GradientColorDialog(Window owner) {
        super(owner, "Ranking 颜色渐变管理", ModalityType.MODELESS);
        buildUi();
        attachListeners();
        refreshChoices(null);
    }

    /** Opens the ranking gradient editor for the current Gephi workspace. */
    public static void open() throws ColorManagerException {
        Window owner = WindowManager.getDefault().getMainWindow();
        GradientColorDialog dialog = new GradientColorDialog(owner);
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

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
        JLabel title = new JLabel("Ranking 颜色渐变管理");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        title.setForeground(INK);
        JLabel subtitle = new JLabel(
                "读取当前节点或边的数值排名渐变，调整色标后写回 Gephi。分类色请用“管理节点 / 边分区颜色”。");
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        subtitle.setForeground(MUTED);
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(14, 0));
        center.setOpaque(false);
        center.add(buildGradientCard(), BorderLayout.CENTER);
        center.add(buildPresetCard(), BorderLayout.EAST);
        root.add(center, BorderLayout.CENTER);

        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusLabel.setForeground(MUTED);
        statusLabel.setBorder(new EmptyBorder(2, 2, 0, 2));
        root.add(statusLabel, BorderLayout.SOUTH);

        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "close-gradient-manager");
        getRootPane().getActionMap().put("close-gradient-manager", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                dispose();
            }
        });
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("control Z"), "undo-gradient-change");
        getRootPane().getActionMap().put("undo-gradient-change", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                undo();
            }
        });
    }

    private JComponent buildGradientCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 10));

        JPanel top = new JPanel(new BorderLayout(8, 3));
        top.setOpaque(false);
        JLabel heading = new JLabel("当前 Ranking 渐变");
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        heading.setForeground(INK);
        top.add(heading, BorderLayout.WEST);
        JPanel chooser = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        chooser.setOpaque(false);
        JLabel choiceLabel = new JLabel("排名列");
        choiceLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        choiceLabel.setForeground(MUTED);
        rankingBox.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        rankingBox.setPreferredSize(new Dimension(340, 30));
        rankingBox.setToolTipText("选择节点或边的数值排名列");
        chooser.add(choiceLabel);
        chooser.add(rankingBox);
        chooser.add(reloadButton);
        top.add(chooser, BorderLayout.EAST);

        JPanel facts = new JPanel(new BorderLayout());
        facts.setOpaque(false);
        summaryLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        summaryLabel.setForeground(MUTED);
        openLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        openLabel.setForeground(MUTED);
        facts.add(summaryLabel, BorderLayout.WEST);
        facts.add(openLabel, BorderLayout.EAST);
        top.add(facts, BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        JPanel bars = new JPanel(new BorderLayout(0, 5));
        bars.setOpaque(false);
        JLabel previewHeading = new JLabel("正在编辑（仅预览）");
        previewHeading.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        previewHeading.setForeground(MUTED);
        previewBar.setPreferredSize(new Dimension(600, 46));
        bars.add(previewHeading, BorderLayout.NORTH);
        bars.add(previewBar, BorderLayout.CENTER);
        body.add(bars, BorderLayout.NORTH);

        JPanel applied = new JPanel(new BorderLayout(8, 0));
        applied.setOpaque(false);
        JLabel appliedCaption = new JLabel("当前已写入 Gephi");
        appliedCaption.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        appliedCaption.setForeground(MUTED);
        appliedBar.setPreferredSize(new Dimension(120, 18));
        domainLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        domainLabel.setForeground(MUTED);
        domainLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        applied.add(appliedCaption, BorderLayout.WEST);
        applied.add(appliedBar, BorderLayout.CENTER);
        applied.add(domainLabel, BorderLayout.EAST);
        body.add(applied, BorderLayout.SOUTH);
        card.add(body, BorderLayout.CENTER);

        JPanel editor = new JPanel(new BorderLayout(0, 7));
        editor.setOpaque(false);
        JPanel stopsHeader = new JPanel(new BorderLayout(8, 0));
        stopsHeader.setOpaque(false);
        JLabel stopsTitle = new JLabel("色标（从低值到高值）");
        stopsTitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        stopsTitle.setForeground(INK);
        JPanel stopButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        stopButtons.setOpaque(false);
        stopButtons.add(addStopButton);
        stopButtons.add(removeStopButton);
        stopButtons.add(reverseButton);
        stopButtons.add(undoButton);
        stopButtons.add(resetButton);
        stopsHeader.add(stopsTitle, BorderLayout.WEST);
        stopsHeader.add(stopButtons, BorderLayout.EAST);
        editor.add(stopsHeader, BorderLayout.NORTH);

        stopList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        stopList.setFixedCellHeight(32);
        stopList.setCellRenderer(new StopRenderer());
        stopList.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        JScrollPane stopScroll = new JScrollPane(stopList);
        stopScroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        stopScroll.setPreferredSize(new Dimension(500, 230));
        editor.add(stopScroll, BorderLayout.CENTER);

        JPanel stopEditor = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 1));
        stopEditor.setOpaque(false);
        JLabel hexLabel = new JLabel("色标颜色");
        hexLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        hexLabel.setForeground(MUTED);
        hexField.setPreferredSize(new Dimension(104, 29));
        hexField.setToolTipText("可输入 #RRGGBB 或 #RGB，然后按 Enter");
        JLabel posLabel = new JLabel("位置");
        posLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        posLabel.setForeground(MUTED);
        positionSpinner.setPreferredSize(new Dimension(68, 29));
        JLabel percent = new JLabel("%");
        percent.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        percent.setForeground(MUTED);
        stopEditor.add(hexLabel);
        stopEditor.add(hexField);
        stopEditor.add(pickColorButton);
        stopEditor.add(posLabel);
        stopEditor.add(positionSpinner);
        stopEditor.add(percent);
        stopEditor.add(applyStopButton);
        editor.add(stopEditor, BorderLayout.SOUTH);
        card.add(editor, BorderLayout.SOUTH);

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionRow.setOpaque(false);
        JLabel applyHint = new JLabel("修改先保留在预览中；点击“应用到 Gephi”才会写入当前排名。");
        applyHint.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        applyHint.setForeground(MUTED);
        actionRow.add(applyHint);
        actionRow.add(applyButton);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(actionRow, BorderLayout.EAST);
        // The action row is kept outside the scrolling editor so it stays visible.
        card.add(bottom, BorderLayout.SOUTH);
        // BorderLayout can only hold one SOUTH: combine editor and action row.
        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.setOpaque(false);
        south.add(editor, BorderLayout.CENTER);
        south.add(bottom, BorderLayout.SOUTH);
        card.remove(editor);
        card.remove(bottom);
        card.add(south, BorderLayout.SOUTH);
        return card;
    }

    private JComponent buildPresetCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 8));
        card.setPreferredSize(new Dimension(294, 500));
        JLabel heading = new JLabel("内置连续配色");
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        heading.setForeground(INK);
        card.add(heading, BorderLayout.NORTH);

        presetList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        presetList.setFixedCellHeight(42);
        presetList.setCellRenderer(new PresetRenderer());
        presetList.setSelectedIndex(0);
        JScrollPane scroll = new JScrollPane(presetList);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        scroll.setPreferredSize(new Dimension(270, 350));
        card.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(0, 6));
        footer.setOpaque(false);
        presetNote.setText("<html><div style='width:250px;color:#64748b'>预设按低值 → 高值排列；"
                + "可继续增删或调整色标。只改当前 Ranking 的颜色。</div></html>");
        presetNote.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        presetNote.setForeground(MUTED);
        applyPresetButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        footer.add(presetNote, BorderLayout.CENTER);
        footer.add(applyPresetButton, BorderLayout.SOUTH);
        card.add(footer, BorderLayout.SOUTH);
        applyPresetButton.setEnabled(false);
        return card;
    }

    private void attachListeners() {
        rankingBox.addActionListener(event -> {
            if (!updating) {
                readCurrent(true);
            }
        });
        reloadButton.addActionListener(event -> refreshChoices(selectedKey()));
        undoButton.addActionListener(event -> undo());
        resetButton.addActionListener(event -> {
            if (snapshot == null) {
                return;
            }
            workingGradient = snapshot.getGradient();
            rebuildStops(0);
            setStatus("已还原为当前写入 Gephi 的渐变（尚未写入）。", MUTED);
        });
        addStopButton.addActionListener(event -> {
            if (workingGradient == null) {
                return;
            }
            try {
                Gradient next = workingGradient.withStopInLargestGap();
                pushUndo();
                workingGradient = next;
                rebuildStops(findLargestGapIndex(snapshot.getGradient(), next));
                setStatus("已在最大色带间新增一个色标（仅预览）。", MUTED);
            } catch (IllegalArgumentException ex) {
                setStatus(ex.getMessage(), ERROR);
            }
        });
        removeStopButton.addActionListener(event -> {
            int index = stopList.getSelectedIndex();
            if (workingGradient == null || index < 0) {
                return;
            }
            try {
                Gradient next = workingGradient.withoutStop(index);
                pushUndo();
                workingGradient = next;
                rebuildStops(Math.min(index, next.size() - 1));
                setStatus("已删除一个色标（仅预览）。", MUTED);
            } catch (IllegalArgumentException ex) {
                setStatus(ex.getMessage(), ERROR);
            }
        });
        reverseButton.addActionListener(event -> {
            if (workingGradient == null) {
                return;
            }
            pushUndo();
            workingGradient = workingGradient.reversed();
            rebuildStops(stopList.getSelectedIndex());
            setStatus("已反转渐变色标顺序（仅预览）。", MUTED);
        });
        applyButton.addActionListener(event -> applyGradient());
        applyPresetButton.addActionListener(event -> applySelectedPreset());
        presetList.addListSelectionListener((ListSelectionEvent event) -> {
            if (!event.getValueIsAdjusting()) {
                updateControls();
            }
        });
        presetList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && presetList.getSelectedValue() != null) {
                    applySelectedPreset();
                }
            }
        });
        stopList.addListSelectionListener((ListSelectionEvent event) -> {
            if (!updating && !event.getValueIsAdjusting()) {
                updateStopEditor();
                updateControls();
            }
        });
        pickColorButton.addActionListener(event -> pickStopColor());
        applyStopButton.addActionListener(event -> applyStopEdits());
        hexField.addActionListener(event -> applyStopEdits());
        hexField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                updateControls();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                updateControls();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                updateControls();
            }
        });
    }

    private void refreshChoices(String preferredKey) {
        try {
            List<GephiRankingSource.Choice> available = GephiRankingSource.candidates();
            updating = true;
            choiceModel.removeAllElements();
            int select = 0;
            for (int i = 0; i < available.size(); i++) {
                GephiRankingSource.Choice choice = available.get(i);
                choiceModel.addElement(choice);
                if (preferredKey != null && preferredKey.equals(choice.getKey())) {
                    select = i;
                }
            }
            choiceModel.setSelectedItem(available.get(Math.min(select, available.size() - 1)));
            updating = false;
            readCurrent(true);
        } catch (ColorManagerException ex) {
            updating = false;
            clearData(ex.getMessage(), ERROR);
        }
    }

    private String selectedKey() {
        GephiRankingSource.Choice choice = (GephiRankingSource.Choice) rankingBox.getSelectedItem();
        return choice == null ? null : choice.getKey();
    }

    private void readCurrent(boolean resetUndo) {
        GephiRankingSource.Choice choice =
                (GephiRankingSource.Choice) rankingBox.getSelectedItem();
        if (choice == null) {
            clearData("请选择一个节点或边的数值排名列。", ERROR);
            return;
        }
        try {
            GephiRankingSource.Snapshot next = GephiRankingSource.snapshot(choice);
            snapshot = next;
            workingGradient = next.getGradient();
            appliedGradient = workingGradient;
            if (resetUndo) {
                undoStack.clear();
            }
            summaryLabel.setText(next.getColumnTitle() + " · " + next.getTotalElements() + " 个"
                    + (next.isEdge() ? "边" : "节点") + " · " + next.getGradient().size() + " 个色标");
            openLabel.setText("打开时：" + choice.getQualifiedTitle());
            appliedBar.setGradient(appliedGradient);
            previewBar.setGradient(workingGradient);
            domainLabel.setText("数值范围  "
                    + formatNumber(next.getMinValue()) + "  →  " + formatNumber(next.getMaxValue()));
            rebuildStops(0);
            setStatus("已读取当前「" + choice.getQualifiedTitle() + "」的颜色渐变。", MUTED);
        } catch (ColorManagerException | RuntimeException ex) {
            clearData(message(ex), ERROR);
        }
    }

    private void clearData(String message, Color color) {
        snapshot = null;
        workingGradient = null;
        appliedGradient = null;
        undoStack.clear();
        updating = true;
        stopModel.clear();
        updating = false;
        summaryLabel.setText(" ");
        openLabel.setText(" ");
        domainLabel.setText(" ");
        previewBar.setGradient(null);
        appliedBar.setGradient(null);
        hexField.setText("");
        hexField.setEnabled(false);
        positionSpinner.setEnabled(false);
        setStatus(message, color);
        updateControls();
    }

    private void rebuildStops(int selectedIndex) {
        updating = true;
        stopModel.clear();
        if (workingGradient != null) {
            for (int i = 0; i < workingGradient.size(); i++) {
                stopModel.addElement(new StopItem(i, workingGradient.getColor(i),
                        workingGradient.getPosition(i)));
            }
            stopList.setSelectedIndex(Math.max(0, Math.min(selectedIndex, stopModel.size() - 1)));
        }
        updating = false;
        previewBar.setGradient(workingGradient);
        updateStopEditor();
        updateControls();
    }

    private void updateStopEditor() {
        StopItem item = stopList.getSelectedValue();
        if (item == null) {
            hexField.setEnabled(false);
            positionSpinner.setEnabled(false);
            hexField.setText("");
            return;
        }
        updating = true;
        hexField.setEnabled(true);
        positionSpinner.setEnabled(true);
        hexField.setText(HexColor.format(item.color));
        positionSpinner.setValue(Math.round(item.position * 100f));
        updating = false;
    }

    private void updateControls() {
        boolean ready = snapshot != null && workingGradient != null;
        boolean hasStop = ready && stopList.getSelectedIndex() >= 0;
        applyButton.setEnabled(ready);
        applyStopButton.setEnabled(hasStop && !hexField.getText().trim().isEmpty());
        pickColorButton.setEnabled(hasStop);
        hexField.setEnabled(hasStop);
        positionSpinner.setEnabled(hasStop);
        addStopButton.setEnabled(ready);
        removeStopButton.setEnabled(hasStop && workingGradient.size() > 2);
        reverseButton.setEnabled(ready);
        undoButton.setEnabled(!undoStack.isEmpty());
        resetButton.setEnabled(ready);
        // Reload also recovers after a project was closed or replaced, when
        // the previous candidate list is temporarily empty.
        reloadButton.setEnabled(true);
        applyPresetButton.setEnabled(presetList.getSelectedValue() != null);
    }

    private void pushUndo() {
        if (workingGradient != null) {
            undoStack.push(workingGradient);
            while (undoStack.size() > MAX_UNDO) {
                undoStack.removeLast();
            }
        }
    }

    private int findLargestGapIndex(Gradient oldGradient, Gradient next) {
        if (oldGradient == null) {
            return 0;
        }
        float largest = -1f;
        int before = 0;
        for (int i = 0; i < oldGradient.size() - 1; i++) {
            float gap = oldGradient.getPosition(i + 1) - oldGradient.getPosition(i);
            if (gap > largest) {
                largest = gap;
                before = i;
            }
        }
        return before + 1;
    }

    private void applyStopEdits() {
        StopItem item = stopList.getSelectedValue();
        if (item == null || workingGradient == null) {
            return;
        }
        try {
            Color color = HexColor.parse(hexField.getText());
            float position = ((Integer) positionSpinner.getValue()) / 100f;
            Gradient next = workingGradient.withStop(item.index, color, position);
            pushUndo();
            workingGradient = next;
            rebuildStops(item.index);
            setStatus("已更新色标（仅预览，点击“应用到 Gephi”才会写回）。", MUTED);
        } catch (IllegalArgumentException ex) {
            setStatus(ex.getMessage(), ERROR);
            updateStopEditor();
        }
    }

    private void pickStopColor() {
        StopItem item = stopList.getSelectedValue();
        if (item == null) {
            return;
        }
        Color chosen = JColorChooser.showDialog(this, "选择色标颜色", item.color);
        if (chosen != null) {
            hexField.setText(HexColor.format(chosen));
            applyStopEdits();
        }
    }

    private void applySelectedPreset() {
        GradientCatalog.Preset preset = presetList.getSelectedValue();
        if (preset == null || snapshot == null) {
            return;
        }
        try {
            pushUndo();
            workingGradient = preset.toGradient();
            rebuildStops(0);
            setStatus("已套用「" + preset.getName() + "」到预览；点击“应用到 Gephi”写回。", MUTED);
        } catch (IllegalArgumentException ex) {
            undoStack.pop();
            setStatus(ex.getMessage(), ERROR);
        }
    }

    private void applyGradient() {
        if (snapshot == null || workingGradient == null) {
            return;
        }
        try {
            GephiRankingSource.apply(snapshot.getChoice(), workingGradient);
            snapshot = GephiRankingSource.snapshot(snapshot.getChoice());
            workingGradient = snapshot.getGradient();
            appliedGradient = workingGradient;
            appliedBar.setGradient(appliedGradient);
            summaryLabel.setText(snapshot.getColumnTitle() + " · " + snapshot.getTotalElements() + " 个"
                    + (snapshot.isEdge() ? "边" : "节点") + " · " + workingGradient.size() + " 个色标");
            rebuildStops(0);
            setStatus("已把 " + workingGradient.size() + " 个色标写回 Gephi。", SUCCESS);
        } catch (ColorManagerException | RuntimeException ex) {
            setStatus(message(ex), ERROR);
        }
    }

    private void undo() {
        if (undoStack.isEmpty() || snapshot == null) {
            return;
        }
        // Like every edit in this dialog, undo only changes the preview.
        // Write-back remains an explicit action through “应用到 Gephi”,
        // and the separate applied swatch shows what is currently live.
        workingGradient = undoStack.pop();
        rebuildStops(0);
        setStatus("已撤销上一步（仅预览）；点击“应用到 Gephi”才会写回。", MUTED);
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private static String formatNumber(double value) {
        DecimalFormat format = new DecimalFormat("0.####");
        return format.format(value);
    }

    private static String message(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName() : message;
    }

    private static JPanel whiteCard() {
        JPanel card = new JPanel();
        card.setOpaque(true);
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true),
                new EmptyBorder(12, 14, 12, 14)));
        return card;
    }

    private static JButton button(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private static JButton primaryButton(String text) {
        JButton button = button(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        button.setBackground(ACCENT);
        button.setForeground(Color.WHITE);
        button.setBorder(new EmptyBorder(8, 18, 8, 18));
        return button;
    }

    private static final class StopItem {
        private final int index;
        private final Color color;
        private final float position;

        private StopItem(int index, Color color, float position) {
            this.index = index;
            this.color = color;
            this.position = position;
        }
    }

    private static final class StopRenderer extends JLabel implements ListCellRenderer<StopItem> {
        private static final long serialVersionUID = 1L;

        private StopRenderer() {
            setOpaque(true);
            setBorder(new EmptyBorder(3, 8, 3, 8));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends StopItem> list, StopItem value,
                int index, boolean isSelected, boolean cellHasFocus) {
            setText(String.format(Locale.ROOT, "色标 %d    %s    %d%%",
                    value.index + 1, HexColor.format(value.color), Math.round(value.position * 100f)));
            setIcon(new SwatchIcon(value.color));
            setIconTextGap(10);
            setFont(list.getFont());
            setForeground(INK);
            setBackground(isSelected ? new Color(219, 234, 254) : Color.WHITE);
            return this;
        }
    }

    private static final class PresetRenderer extends JLabel
            implements ListCellRenderer<GradientCatalog.Preset> {
        private static final long serialVersionUID = 1L;

        private PresetRenderer() {
            setOpaque(true);
            setBorder(new EmptyBorder(5, 8, 5, 8));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends GradientCatalog.Preset> list,
                GradientCatalog.Preset value, int index, boolean isSelected, boolean cellHasFocus) {
            setText(value.getName());
            setIcon(new GradientIcon(value.toGradient(), 128, 14));
            setIconTextGap(8);
            setFont(list.getFont());
            setForeground(INK);
            setBackground(isSelected ? new Color(219, 234, 254) : Color.WHITE);
            return this;
        }
    }

    private static final class SwatchIcon implements Icon {
        private final Color color;

        private SwatchIcon(Color color) {
            this.color = color;
        }

        @Override
        public int getIconWidth() {
            return 22;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(x, y + 1, 22, 14, 5, 5);
                g.setColor(new Color(0, 0, 0, 45));
                g.drawRoundRect(x, y + 1, 22, 14, 5, 5);
            } finally {
                g.dispose();
            }
        }
    }

    private static final class GradientIcon implements Icon {
        private final Gradient gradient;
        private final int width;
        private final int height;

        private GradientIcon(Gradient gradient, int width, int height) {
            this.gradient = gradient;
            this.width = width;
            this.height = height;
        }

        @Override
        public int getIconWidth() {
            return width;
        }

        @Override
        public int getIconHeight() {
            return height;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            GradientPainter.paint((Graphics2D) graphics, gradient, x, y, width, height, 4);
        }
    }

    private static final class GradientBar extends JComponent {
        private static final long serialVersionUID = 1L;
        private Gradient gradient;

        private GradientBar() {
            setOpaque(false);
        }

        private void setGradient(Gradient gradient) {
            this.gradient = gradient;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            GradientPainter.paint((Graphics2D) graphics, gradient, 0, 0,
                    getWidth(), getHeight(), Math.min(12, Math.max(4, getHeight() / 3)));
        }
    }

    private static final class GradientPainter {
        private GradientPainter() {
        }

        private static void paint(Graphics2D source, Gradient gradient,
                int x, int y, int width, int height, int arc) {
            if (width <= 0 || height <= 0) {
                return;
            }
            Graphics2D g = (Graphics2D) source.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Shape clip = new RoundRectangle2D.Float(x, y, width, height, arc, arc);
                if (gradient == null) {
                    g.setColor(new Color(226, 232, 240));
                    g.fill(clip);
                } else {
                    g.setClip(clip);
                    int firstX = x + Math.round(gradient.getPosition(0) * width);
                    g.setColor(gradient.getColor(0));
                    g.fillRect(x, y, Math.max(0, firstX - x), height);
                    for (int i = 0; i < gradient.size() - 1; i++) {
                        float p1 = gradient.getPosition(i);
                        float p2 = gradient.getPosition(i + 1);
                        int x1 = x + Math.round(p1 * width);
                        int x2 = x + Math.round(p2 * width);
                        if (x2 <= x1) {
                            continue;
                        }
                        g.setPaint(new GradientPaint(x1, 0, gradient.getColor(i),
                                x2, 0, gradient.getColor(i + 1)));
                        g.fillRect(x1, y, x2 - x1 + 1, height);
                    }
                    int lastX = x + Math.round(gradient.getPosition(gradient.size() - 1) * width);
                    g.setColor(gradient.getColor(gradient.size() - 1));
                    g.fillRect(lastX, y, Math.max(0, x + width - lastX), height);
                }
            } finally {
                g.dispose();
            }
            Graphics2D border = (Graphics2D) source.create();
            try {
                border.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                border.setColor(BORDER);
                border.setStroke(new BasicStroke(1f));
                border.draw(new RoundRectangle2D.Float(x, y, width - 1, height - 1, arc, arc));
            } finally {
                border.dispose();
            }
        }
    }
}
