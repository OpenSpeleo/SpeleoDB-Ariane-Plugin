package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javafx.application.Platform;
import javafx.geometry.Side;
import javafx.scene.Scene;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.StackPane;

@DisplayName("Embedded sidebar width")
class EmbeddedSidebarTest {
    @BeforeAll
    static void startToolkit() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(() -> Platform.setImplicitExit(false));
        }
    }

    @Test
    @DisplayName("Maximizing and restoring preserve the manually chosen width while SpeleoDB is selected")
    void preserveManualWidth() throws Exception {
        onFx(() -> {
            var content = new StackPane();
            EmbeddedSidebar.preserveWidth(content);
            var other = new Tab("Other", new StackPane());
            var plugin = new Tab("SpeleoDB", content);
            var tabs = new TabPane(other, plugin);
            tabs.setSide(Side.LEFT);
            tabs.setMinWidth(346);
            var split = new SplitPane(tabs, new StackPane());
            new Scene(split, 960, 600);
            split.applyCss();
            split.layout();

            assertThat(SplitPane.isResizableWithParent(tabs)).isTrue();
            tabs.getSelectionModel().select(plugin);
            assertThat(SplitPane.isResizableWithParent(tabs)).isFalse();
            double initial = tabs.getWidth();
            split.resize(1600, 900);
            split.layout();
            assertThat(tabs.getWidth()).isCloseTo(initial, within(1.0));

            split.setDividerPosition(0, 0.40);
            split.layout();
            double chosen = tabs.getWidth();
            assertThat(chosen).isGreaterThan(initial + 10);
            split.resize(960, 600);
            split.layout();
            assertThat(tabs.getWidth()).isCloseTo(chosen, within(1.0));

            tabs.getSelectionModel().select(other);
            assertThat(SplitPane.isResizableWithParent(tabs)).isTrue();
            split.resize(1600, 900);
            split.layout();
            assertThat(tabs.getWidth()).isGreaterThan(chosen + 10);
        });
    }

    @Test
    @DisplayName("Removing the active plugin content releases the sidebar and reattaching honors an existing fixed width")
    void detachFromHost() throws Exception {
        onFx(() -> {
            var content = new StackPane();
            EmbeddedSidebar.preserveWidth(content);
            var plugin = new Tab("SpeleoDB", content);
            var other = new Tab("Other", new StackPane());
            var tabs = new TabPane(plugin, other);
            var split = new SplitPane(tabs, new StackPane());
            new Scene(split, 960, 600);
            split.applyCss();
            split.layout();

            assertThat(SplitPane.isResizableWithParent(tabs)).isFalse();
            plugin.setContent(null);
            assertThat(SplitPane.isResizableWithParent(tabs)).isTrue();

            SplitPane.setResizableWithParent(tabs, false);
            plugin.setContent(content);
            tabs.getSelectionModel().select(other);
            assertThat(SplitPane.isResizableWithParent(tabs)).isFalse();
        });
    }

    private static void onFx(Runnable action) throws Exception {
        var result = new FutureTask<>(action, null);
        Platform.runLater(result);
        result.get(10, TimeUnit.SECONDS);
    }
}
