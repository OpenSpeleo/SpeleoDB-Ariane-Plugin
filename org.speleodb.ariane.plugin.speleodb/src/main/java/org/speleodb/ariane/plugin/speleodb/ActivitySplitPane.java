package org.speleodb.ariane.plugin.speleodb;

import javafx.scene.control.SplitPane;
import javafx.scene.layout.Region;

/** Starts Activity at its preferred row count, then lets the user position the divider. */
public final class ActivitySplitPane extends SplitPane {
    private boolean positioned;

    @Override
    protected void layoutChildren() {
        if (!positioned && getHeight() > 0 && !getItems().isEmpty() && getItems().getLast() instanceof Region activity
                && lookup(".split-pane-divider") instanceof Region divider) {
            double activityHeight = activity.prefHeight(getWidth());
            setDividerPosition(0, 1 - (activityHeight + divider.prefHeight(-1) / 2) / getHeight());
            positioned = true;
        }
        super.layoutChildren();
    }
}
