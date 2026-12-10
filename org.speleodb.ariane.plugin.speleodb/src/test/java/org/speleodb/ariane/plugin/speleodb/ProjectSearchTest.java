package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.MESSAGES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PATHS;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tab;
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
            FXMLLoader loader = loadProjectFinder();
            SpeleoDBController controller = loader.getController();
            var controls = loader.getNamespace();
            var search = (TextField) controls.get("projectSearchField");
            var clear = (Button) controls.get("clearProjectSearchButton");
            var list = (ListView<?>) controls.get("projectListView");

            var count = (Label) controls.get("projectCountLabel");
            var cave = project("Cenote—Upper__West");
            var lake = project("Blue Lake");
            controller.displayProjects(Json.createArrayBuilder().add(cave).add(lake).build());
            Object caveCard = list.getItems().get(1);
            search.setText("  OTE__uPPeR- W  ");
            assertThat(list.getItems()).hasSize(1);
            assertThat(list.getItems().getFirst()).isSameAs(caveCard);

            var tucha = project("O'ho Túcha");
            controller.displayProjects(Json.createArrayBuilder().add(tucha).add(lake).build());
            for (String query : List.of("oho", "O’HO", "oʼho", "oHoTu", "tucha oho", "tuhca", "tuucha", "tuca", "tusha")) {
                search.setText(query);
                assertThat(list.getItems()).as(query).hasSize(1);
                assertThat(count.getText()).isEqualTo("1 project");
                assertThat(((Button) list.getItems().getFirst()).getUserData()).isEqualTo(tucha);
            }
            search.setText("ozo");
            assertThat(list.getItems()).isEmpty();

            assertThat(count.getText()).isEqualTo("0 projects");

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
            // Identically named surveys remain separate, in list order, as the user types and backspaces.
            var firstSurvey = Json.createObjectBuilder(tucha).add("id", "first").build();
            var secondSurvey = Json.createObjectBuilder(tucha).add("id", "second").build();
            controller.displayProjects(Json.createArrayBuilder().add(firstSurvey).add(lake).add(secondSurvey).build());
            List<?> cards = List.copyOf(list.getItems());
            for (String query : List.of("o", "oh", "oho", "oho_", "oho_t", "oho_tu", "oho_tuq", "oho_tu", "o")) {
                search.setText(query);
                if (query.endsWith("tuq")) {
                    assertThat(list.getItems()).isEmpty();
                } else {
                    assertThat(list.getItems()).hasSize(2);
                    assertThat(list.getItems().get(0)).isSameAs(cards.get(1));
                    assertThat(list.getItems().get(1)).isSameAs(cards.get(2));
                    assertThat(((Button) list.getItems().get(0)).getUserData()).isEqualTo(firstSurvey);
                    assertThat(((Button) list.getItems().get(1)).getUserData()).isEqualTo(secondSurvey);
                }
            }
            controller.displayProjects(Json.createArrayBuilder().build());
            assertThat(list.getItems()).isEmpty();
            assertThat(((Label) list.getPlaceholder()).getText()).isEqualTo("No matching projects");
            search.clear();
            assertThat(((Label) list.getPlaceholder()).getText()).isEqualTo(MESSAGES.NO_PROJECTS);
            assertThat(count.getText()).isEqualTo("0 projects");
            return null;
        });
        Platform.runLater(test);
        test.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Down focuses the first match and Enter opens the selected result once")
    void navigateFilteredResultsWithKeyboard() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            FXMLLoader loader = loadProjectFinder();
            SpeleoDBController controller = loader.getController();
            Parent root = loader.getRoot();
            Scene scene = new Scene(root, 320, 600);
            var search = (TextField) loader.getNamespace().get("projectSearchField");
            var list = (ListView<?>) loader.getNamespace().get("projectListView");
            controller.displayProjects(Json.createArrayBuilder()
                    .add(project("Blue Lake")).add(project("East Cave")).add(project("West Cave")).build());
            search.setText("cave");
            root.applyCss();
            root.layout();
            search.requestFocus();
            list.setDisable(true);
            search.fireEvent(key(KeyCode.DOWN));
            assertThat(scene.getFocusOwner()).isSameAs(search);
            list.setDisable(false);
            search.fireEvent(key(KeyCode.DOWN));
            assertThat(scene.getFocusOwner()).isSameAs(list);
            assertThat(list.getSelectionModel().getSelectedIndex()).isZero();

            AtomicInteger opened = new AtomicInteger();
            Button second = (Button) list.getItems().get(1);
            second.setOnAction(event -> opened.incrementAndGet());
            list.fireEvent(key(KeyCode.DOWN));
            assertThat(list.getSelectionModel().getSelectedItem()).isSameAs(second);
            list.fireEvent(key(KeyCode.ENTER));
            assertThat(opened.get()).isOne();

            Button first = (Button) list.getItems().getFirst();
            first.setOnAction(event -> {});
            assertThat(first.getParent()).isNotNull();
            first.fireEvent(key(KeyCode.ENTER));
            second.setDisable(true);
            list.fireEvent(key(KeyCode.ENTER));
            assertThat(opened.get()).isOne();

            search.requestFocus();
            search.setText("no matches");
            search.fireEvent(key(KeyCode.DOWN));
            assertThat(scene.getFocusOwner()).isSameAs(search);
            list.fireEvent(key(KeyCode.ENTER));
            assertThat(opened.get()).isOne();
            return null;
        });
        Platform.runLater(test);
        test.get(10, TimeUnit.SECONDS);
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    private FXMLLoader loadProjectFinder() throws Exception {
        var controller = new SpeleoDBController(true) {
            @Override
            public void initialize(URL location, ResourceBundle resources) {
                setupProjectSearch();
            }
        };
        FXMLLoader loader = new FXMLLoader(getClass().getResource(PATHS.SPELEODB_FXML));
        loader.setController(controller);
        loader.load();
        Tab projects = (Tab) loader.getNamespace().get("projectsTab");
        projects.setDisable(false);
        projects.getTabPane().getSelectionModel().select(projects);
        return loader;
    }

    private static JsonObject project(String name) {
        return Json.createObjectBuilder()
                .add("name", name)
                .add("permission", "READ_ONLY")
                .addNull("active_mutex")
                .build();
    }
}
