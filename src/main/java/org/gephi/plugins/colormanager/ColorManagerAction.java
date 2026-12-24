package org.gephi.plugins.colormanager;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.JOptionPane;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle;

@ActionID(id = "org.gephi.plugins.colormanager.ColorManagerAction", category = "Tools")
@ActionRegistration(displayName = "#CTL_ManageColors", lazy = false)
@ActionReferences({
    @ActionReference(path = "Menu/Tools", position = 460)
})
public final class ColorManagerAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    public ColorManagerAction() {
        putValue(NAME, NbBundle.getMessage(ColorManagerAction.class, "CTL_ManageColors"));
        putValue(SHORT_DESCRIPTION, "查看并修改当前节点或边颜色分区的颜色，套用或保存配色");
    }

    @Override
    public boolean isEnabled() {
        return GephiColorSource.hasProject();
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        try {
            ColorManagerDialog.open();
        } catch (ColorManagerException | RuntimeException ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            JOptionPane.showMessageDialog(null, message, "无法打开颜色管理", JOptionPane.WARNING_MESSAGE);
        }
    }
}
