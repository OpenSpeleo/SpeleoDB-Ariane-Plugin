package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.cavelib.api.CaveSurveyInterface;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;

@DisplayName("Import from local disk")
class SpeleoDBImportFlowTest {
    @TempDir Path temp;
    private final CountDownLatch uploadFinished = new CountDownLatch(1);
    private final CountDownLatch importFinished = new CountDownLatch(1);
    private SpeleoDBController controller;
    private SpeleoDBPlugin plugin;
    private SpeleoDBService service;
    private JsonObject project;
    private MockedStatic<SpeleoDBModals> modals;
    private MockedStatic<SpeleoDBTooltips> tooltips;

    @BeforeAll
    static void initFX() throws Exception {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            onFx(() -> Platform.setImplicitExit(false));
        }
    }

    @BeforeEach
    void setup() throws Exception {
        controller = new SpeleoDBController(true) {
            @Override
            public void initialize(URL location, ResourceBundle resources) {
                setupProjectSearch();
            }
        };
        plugin = new SpeleoDBPlugin() {
            @Override
            void dispatchSurveySave(Scene scene) { /* Ariane owns the save action. */ }
        };
        controller.parentPlugin = plugin;
        service = mock(SpeleoDBService.class);
        when(service.isAuthenticated()).thenReturn(true);
        when(service.getSDBInstance()).thenReturn("https://test.example.com");
        when(service.listProjects()).thenReturn(Json.createArrayBuilder().build());
        field("speleoDBService").set(controller, service);
        project = Json.createObjectBuilder().add("id", "test-project-import")
                .add("name", "Import Flow Project").add("permission", "ADMIN").build();
        field("currentProject").set(controller, project);

        onFx(() -> {
            modals = mockStatic(SpeleoDBModals.class);
            tooltips = mockStatic(SpeleoDBTooltips.class);
            var loader = new FXMLLoader(getClass().getResource(SpeleoDBConstants.PATHS.SPELEODB_FXML));
            loader.setController(controller);
            loader.load();
            ((CountDownLatch) field("fxmlInitializedLatch").get(controller)).countDown();
            var progress = controller.serverProgressIndicator;
            progress.visibleProperty().addListener((_, _, visible) -> {
                if (!visible) {
                    if (SpeleoDBConstants.LoadingState.UPLOADING.label.equals(progress.getAccessibleText())) {
                        uploadFinished.countDown();
                    } else if (SpeleoDBConstants.LoadingState.IMPORTING.label.equals(progress.getAccessibleText())) {
                        importFinished.countDown();
                    }
                }
            });
        });
    }

    @AfterEach
    void cleanup() throws Exception {
        plugin.executorService.shutdownNow();
        onFx(() -> {
            if (modals != null) modals.close();
            if (tooltips != null) tooltips.close();
        });
    }

    @Test
    @DisplayName("Should load project before uploading on successful import")
    void shouldLoadBeforeUploadOnSuccess() throws Exception {
        CaveSurveyInterface importedSurvey = mock(CaveSurveyInterface.class);
        when(importedSurvey.getExtraData()).thenReturn("");
        plugin.getCommandProperty().addListener((_, _, command) -> {
            if (DataServerCommands.LOAD.name().equals(command)) {
                plugin.setSurvey(importedSurvey);
                plugin.getCommandProperty().set(DataServerCommands.DONE.name());
            }
        });
        AtomicBoolean uploadedImportedSurvey = new AtomicBoolean();
        doAnswer(call -> {
            uploadedImportedSurvey.set(importedSurvey == plugin.getSurvey()
                    && plugin.getSurveyFile().toPath().equals(call.getArgument(2)));
            return null;
        }).when(service).uploadProject(eq("test message"), eq(project), any(), any());

        importFile();
        assertThat(uploadFinished.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(uploadedImportedSurvey.get()).isTrue();
    }

    @Test
    @DisplayName("Should not upload project when load fails")
    void shouldNotUploadWhenLoadFails() throws Exception {
        plugin.getCommandProperty().addListener((_, _, command) -> {
            if (DataServerCommands.LOAD.name().equals(command)) {
                plugin.getCommandProperty().set(SpeleoDBConstants.TML.FAILED + ": host rejected the survey");
            }
        });

        importFile();
        assertThat(importFinished.await(10, TimeUnit.SECONDS)).isTrue();
        verify(service, never()).uploadProject(any(), any(), any(), any());
    }

    private void importFile() throws Exception {
        Path file = Files.write(temp.resolve("survey.tml"), TestFixtures.surveyArchive(""));
        Method method = SpeleoDBController.class.getDeclaredMethod("performImportUploadAndLoad", File.class, String.class);
        method.setAccessible(true);
        method.invoke(controller, file.toFile(), "test message");
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = SpeleoDBController.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void onFx(FxAction action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxAction { void run() throws Exception; }
}
