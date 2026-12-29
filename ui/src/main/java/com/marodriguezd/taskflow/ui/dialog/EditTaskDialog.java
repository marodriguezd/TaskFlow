package com.marodriguezd.taskflow.ui.dialog;

import com.marodriguezd.taskflow.domain.Task;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import com.marodriguezd.taskflow.ui.theme.ThemeManager;
import javafx.stage.Stage;

/** Modal dialog for editing an existing Task. */
public class EditTaskDialog extends AddTaskDialog {

    /**
     * Creates the add-task dialog in edit mode, pre-filled with the given task's values.
     *
     * @param owner owner window the modal stage is attached to
     * @param themeManager theme manager applied to the dialog scene
     * @param task task whose name, duration and priority pre-fill the form
     */
    public EditTaskDialog(Stage owner, ThemeManager themeManager, Task task) {
        super(owner, themeManager);

        titleLabel.setText(Messages.get("dialog.edit.title"));
        confirmButton.setText(Messages.get("dialog.save"));

        nameField.setText(task.name());
        int totalMinutes = Math.max(1, task.totalSeconds() / 60);
        minutesSpinner.getValueFactory().setValue(totalMinutes);
        priorityCombo.setValue(task.priority());
    }
}
