package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;

@DisplayName("SpeleoDB notifications")
class SpeleoDBTooltipsTest {
    @BeforeAll
    static void startToolkit() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(() -> Platform.setImplicitExit(false));
        }
    }

    @Test
    @DisplayName("Info and warning notifications become visible when the host attaches a scene after initialization")
    void notificationsFadeIn() throws Exception {
        var visible = new CountDownLatch(2);
        var test = new FutureTask<Stage>(() -> {
            var stage = new Stage();
            try {
                var scene = new Scene(new StackPane(), 300, 200);
                SpeleoDBTooltips.initialize(scene);
                stage.setScene(scene);
                stage.show();
                SpeleoDBTooltips.showInfo("Info message");
                SpeleoDBTooltips.showWarning("Warning message");
                var popups = Window.getWindows().stream().filter(Popup.class::isInstance).map(Popup.class::cast)
                        .filter(popup -> popup.getOwnerWindow() == stage).toList();
                assertThat(popups).hasSize(2);
                for (Popup popup : popups) {
                    assertThat(popup.getOpacity()).isEqualTo(1);
                    Label message = (Label) popup.getContent().getFirst();
                    message.opacityProperty().subscribe(opacity -> {
                        if (opacity.doubleValue() == 1) {
                            visible.countDown();
                        }
                    });
                }
                return stage;
            } catch (Throwable failure) {
                stage.close();
                SpeleoDBTooltips.cleanup();
                throw failure;
            }
        });
        Platform.runLater(test);
        Stage stage = test.get(5, TimeUnit.SECONDS);
        try {
            assertThat(visible.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            var cleanup = new FutureTask<Void>(() -> {
                stage.close();
                SpeleoDBTooltips.cleanup();
                return null;
            });
            Platform.runLater(cleanup);
            cleanup.get(5, TimeUnit.SECONDS);
        }
    }
}
