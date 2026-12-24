package org.gephi.plugins.colormanager;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.JOptionPane;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle;

@ActionID(id = "org.gephi.plugins.colormanager.GradientColorAction", category = "Tools")
@ActionRegistration(displayName = "#CTL_ManageGradients", lazy = false)
@ActionReferences({
    @ActionReference(path = "Menu/Tools", position = 461)
})
public final class GradientColorAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    public GradientColorAction() {
        putValue(NAME, NbBundle.getMessage(GradientColorAction.class, "CTL_ManageGradients"));
        putValue(SHORT_DESCRIPTION, "编辑当前节点或边数值排名的连续颜色渐变");
    }

    @Override
    public boolean isEnabled() {
        return GephiColorSource.hasProject();
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        try {
            GradientColorDialog.open();
        } catch (ColorManagerException | RuntimeException ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            JOptionPane.showMessageDialog(null, message, "无法打开渐变颜色管理", JOptionPane.WARNING_MESSAGE);
        }
    }
}
