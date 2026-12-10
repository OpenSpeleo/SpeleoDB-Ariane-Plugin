package org.speleodb.ariane.plugin.speleodb;

import javafx.beans.value.ObservableValue;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

/** Keep Ariane's left sidebar at its chosen width while this plugin's tab is active. */
final class EmbeddedSidebar {
    private TabPane pinned;

    static void preserveWidth(Node content) {
        var policy = new EmbeddedSidebar();
        content.sceneProperty().flatMap(scene -> selectedSidebar(content)).subscribe(policy::select);
    }

    @SuppressWarnings("ReferenceEquality") // A tab must own this exact scene-graph node.
    private static ObservableValue<TabPane> selectedSidebar(Node content) {
        TabPane tabs = null;
        for (Parent parent = content.getParent(); parent != null; parent = parent.getParent()) {
            if (tabs == null && parent instanceof TabPane owner) {
                tabs = owner;
            } else if (tabs != null && parent instanceof SplitPane split && split.getOrientation() == Orientation.HORIZONTAL
                    && split.getItems().contains(tabs)) {
                for (Tab tab : tabs.getTabs()) {
                    if (tab.getContent() == content) {
                        return tab.selectedProperty().map(selected -> selected ? tab.getTabPane() : null);
                    }
                }
            }
        }
        return null;
    }

    private void select(TabPane active) {
        if (pinned != null) {
            SplitPane.setResizableWithParent(pinned, true);
            pinned = null;
        }
        if (active != null && SplitPane.isResizableWithParent(active)) {
            SplitPane.setResizableWithParent(active, false);
            pinned = active;
        }
    }
}
