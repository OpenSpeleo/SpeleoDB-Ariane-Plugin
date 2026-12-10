package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URL;
import java.util.ResourceBundle;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PATHS;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

@DisplayName("Project list search")
class ProjectSearchTest {
    @BeforeAll
    static void startToolkit() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(() -> Platform.setImplicitExit(false));
        }
    }

    @Test
    @DisplayName("Typing filters existing cards immediately and keeps the query across refreshes")
    void filterProjectCards() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            var controller = new SpeleoDBController(true) {
                @Override
                public void initialize(URL location, ResourceBundle resources) {
                    setupProjectSearch();
                }
            };
            FXMLLoader loader = new FXMLLoader(getClass().getResource(PATHS.SPELEODB_FXML));
            loader.setController(controller);
            loader.load();
            var controls = loader.getNamespace();
            var search = (TextField) controls.get("projectSearchField");
            var clear = (Button) controls.get("clearProjectSearchButton");
            var list = (ListView<?>) controls.get("projectListView");

            var cave = project("Cenote—Upper__West");
            var lake = project("Blue Lake");
            controller.displayProjects(Json.createArrayBuilder().add(cave).add(lake).build());
            Object caveCard = list.getItems().get(1);
            search.setText("  OTE__uPPeR- W  ");
            assertThat(list.getItems()).hasSize(1);
            assertThat(list.getItems().getFirst()).isSameAs(caveCard);

            search.setText("deep");
            assertThat(list.getItems()).isEmpty();
            assertThat(((Label) list.getPlaceholder()).getText()).isEqualTo("No matching projects");
            controller.displayProjects(Json.createArrayBuilder().add(project("Deep shaft")).add(lake).build());
            assertThat(list.getItems()).hasSize(1);

            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                    false, false, false, false));
            assertThat(search.getText()).isEmpty();
            assertThat(list.getItems()).hasSize(2);

            search.setText(" -- ");
            assertThat(list.getItems()).hasSize(2);
            assertThat(clear.isVisible()).isTrue();
            clear.fire();
            assertThat(search.getText()).isEmpty();
            assertThat(clear.isManaged()).isFalse();
            assertThat(list.getItems()).hasSize(2);
            return null;
        });
        Platform.runLater(test);
        test.get(10, TimeUnit.SECONDS);
    }

    private static JsonObject project(String name) {
        return Json.createObjectBuilder()
                .add("name", name)
                .add("permission", "READ_ONLY")
                .addNull("active_mutex")
                .build();
    }
}
