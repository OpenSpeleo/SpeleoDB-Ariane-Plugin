package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.cavelib.api.CaveSurveyInterface;
import com.arianesline.cavelib.api.SurveyDataInterface;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tab;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DIALOGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.LoadingState;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.MESSAGES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PATHS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TIMINGS;

@DisplayName("Project opening and empty survey UI regressions")
class SpeleoDBProjectOpeningTest {
    @TempDir Path root;
    private SpeleoDBController controller;
    private SpeleoDBService service;
    private SpeleoDBPlugin plugin;
    private SimpleStringProperty commands;
    private SimpleBooleanProperty dirty;
    private final BlockingQueue<Runnable> workers = new LinkedBlockingQueue<>();
    private final AtomicReference<CaveSurveyInterface> survey = new AtomicReference<>();
    private final AtomicInteger centerRequests = new AtomicInteger();
    private final AtomicInteger redrawRequests = new AtomicInteger();
    private MockedStatic<SpeleoDBModals> modals;
    private MockedStatic<SpeleoDBTooltips> tooltips;
    private Path tml;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        Runnable initialize = () -> {
            // Keep the shared toolkit alive when other tests close their last dialog.
            Platform.setImplicitExit(false);
            started.countDown();
        };
        try {
            Platform.startup(initialize);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(initialize);
        }
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @BeforeEach
    void setup() throws Exception {
        // Exercise real FXML injection, without startup authentication or network requests.
        controller = new SpeleoDBController(true) {
            @Override
            public void initialize(URL location, ResourceBundle resources) { }
        };
        service = mock(SpeleoDBService.class);
        plugin = mock(SpeleoDBPlugin.class);
        dirty = new SimpleBooleanProperty();
        when(plugin.getDirtyProperty()).thenReturn(dirty);
        ExecutorService executor = mock(ExecutorService.class);
        Field executorField = SpeleoDBPlugin.class.getField("executorService");
        executorField.setAccessible(true);
        executorField.set(plugin, executor);
        doAnswer(call -> { workers.add(call.getArgument(0)); return null; }).when(executor).execute(any());
        controller.parentPlugin = plugin;
        set("speleoDBService", service);
        when(service.isAuthenticated()).thenReturn(true);
        when(service.listProjects()).thenReturn(Json.createArrayBuilder().build());
        when(plugin.getSurvey()).thenAnswer(call -> survey.get());
        doAnswer(call -> { survey.set(call.getArgument(0)); return null; }).when(plugin).setSurvey(any());
        tml = Files.write(root.resolve("empty.tml"), TestFixtures.surveyArchive(""));
        when(service.downloadProject(any(), any(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(tml);
        onFx(() -> {
            modals = mockStatic(SpeleoDBModals.class);
            tooltips = mockStatic(SpeleoDBTooltips.class);
            FXMLLoader loader = new FXMLLoader(getClass().getResource(PATHS.SPELEODB_FXML));
            loader.setController(controller);
            loader.load();
            ((CountDownLatch) get("fxmlInitializedLatch")).countDown();
            Button center = new Button();
            center.setTooltip(new Tooltip(SpeleoDBConstants.ARIANE_JAVAFX.CENTER_VIEW_TOOLTIP));
            center.setOnAction(event -> centerRequests.incrementAndGet());
            new Scene(new VBox(controller.getSpeleoDBAnchorPane(), center));
            invoke("showAccount", new Class<?>[0]);
            pane("projectsTab").setDisable(false);
            pane("projectsTab").getTabPane().getSelectionModel().select(pane("projectsTab"));
            commands = new SimpleStringProperty();
            commands.addListener((property, before, after) -> {
                if (DataServerCommands.LOAD.name().equals(after)) {
                    survey.set(emptySurvey());
                    commands.set(DataServerCommands.DONE.name());
                } else if (DataServerCommands.REDRAW.name().equals(after)) {
                    redrawRequests.incrementAndGet();
                    commands.set(DataServerCommands.DONE.name());
                }
            });
            when(plugin.getCommandProperty()).thenReturn(commands);
        });
    }

    @Test
    @DisplayName("The centered overlay identifies refresh, load and upload and disappears when work finishes")
    void workspaceOperationFeedback() throws Exception {
        JsonObject project = project("ADMIN");
        when(service.acquireOrRefreshProjectMutex(project)).thenReturn(true);
        when(service.getSDBInstance()).thenReturn("https://test.example.com");
        when(plugin.requestSurveySave(any())).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
        onFx(() -> controller.onRefreshProjects(null));
        onFx(() -> assertOperation(LoadingState.REFRESHING));
        runWorker();
        onFx(() -> assertOperation(LoadingState.IDLE));

        onFx(() -> invoke("selectProject", new Class<?>[] {JsonObject.class}, project));
        onFx(() -> assertOperation(LoadingState.LOADING));
        runWorker();
        runWorker();
        finishLoad();
        onFx(() -> {
            assertOperation(LoadingState.IDLE);
            ((TextArea) get("uploadMessageArea")).setText("Updated survey");
            controller.onUploadSpeleoDB(null);
        });
        onFx(() -> assertOperation(LoadingState.UPLOADING));
        runWorker();
        onFx(() -> { });
        onFx(() -> assertOperation(LoadingState.IDLE));
    }

    @Test
    @DisplayName("A background list response from the previous session cannot populate the current finder")
    void oldSessionResponseIsDiscarded() throws Exception {
        var previousProjects = Json.createArrayBuilder().add(project("ADMIN")).build();
        when(service.listProjects()).thenReturn(previousProjects);
        onFx(() -> {
            controller.setupProjectSearch();
            invoke("listProjects", new Class<?>[0]);
        });
        // The previous session's HTTP response arrives after logout and reauthentication.
        when(service.sessionGeneration()).thenReturn(2L);
        runWorker();
        onFx(() -> {
            assertThat(get("cachedProjectList")).isNull();
            assertThat(((javafx.scene.control.ListView<?>) get("projectListView")).getItems()).isEmpty();
        });
    }

    @Test
    @DisplayName("A slower refresh cannot overwrite projects returned by a later refresh")
    void outOfOrderRefreshIsDiscarded() throws Exception {
        var newest = Json.createArrayBuilder().add(project("READ_ONLY")).build();
        var outdated = Json.createArrayBuilder().add(project("ADMIN")).build();
        when(service.listProjects()).thenReturn(newest, outdated);
        onFx(() -> {
            controller.setupProjectSearch();
            controller.onRefreshProjects(null);
            controller.onRefreshProjects(null);
        });
        Runnable slow = workers.remove();
        runWorker();
        slow.run();
        onFx(() -> {
            assertThat(get("cachedProjectList")).isEqualTo(newest);
            var list = (javafx.scene.control.ListView<?>) get("projectListView");
            assertThat(list.getItems()).singleElement().isInstanceOfSatisfying(Button.class,
                    button -> assertThat(button.getAccessibleText()).isEqualTo("READ_ONLY cave"));
            assertOperation(LoadingState.IDLE);
        });
    }

    @Test
    @DisplayName("The commit dialog preserves multiline pastes and applies the limit to the complete message")
    void commitMessagePasteRetainsWordBoundaries() throws Exception {
        onFx(() -> {
            modals.close();
            modals = null;
            AtomicReference<String> saved = new AtomicReference<>();
            FutureTask<Void> edit = new FutureTask<>(() -> {
                var dialog = (javafx.scene.control.DialogPane) javafx.stage.Window.getWindows().stream()
                        .map(window -> window.getScene().getRoot())
                        .filter(javafx.scene.control.DialogPane.class::isInstance)
                        .findFirst().orElseThrow();
                var window = dialog.getScene().getWindow();
                try {
                    var input = (TextArea) dialog.lookup(".text-area");
                    input.setText("firstend");
                    input.replaceText(5, 5, "\nsecond\n");
                    assertThat(CommitMessage.length(input.getText())).isEqualTo("first. second. end".length());
                    input.appendText("a".repeat(SpeleoDBConstants.UPLOAD.MAX_MESSAGE_LENGTH));
                    assertThat(input.getText()).isEqualTo("first\nsecond\nend");
                    var save = dialog.getButtonTypes().stream()
                            .filter(type -> type.getButtonData().isDefaultButton()).findFirst().orElseThrow();
                    ((Button) dialog.lookupButton(save)).fire();
                } finally {
                    window.hide();
                }
                return null;
            });
            Platform.runLater(edit);
            SpeleoDBModals.showCommitMessageDialog("Survey", "Changes", saved::set, null);
            edit.get(5, TimeUnit.SECONDS);
            assertThat(saved.get()).isEqualTo("first. second. end");
        });
    }

    private void assertOperation(LoadingState expected) {
        var spinner = controller.serverProgressIndicator;
        var root = controller.getSpeleoDBAnchorPane();
        root.resize(320, 600);
        root.applyCss();
        root.layout();
        var overlay = spinner.getParent();
        assertThat(overlay.isVisible()).isEqualTo(expected != LoadingState.IDLE);
        assertThat(overlay.isManaged()).isEqualTo(overlay.isVisible());
        if (expected != LoadingState.IDLE) {
            var label = (javafx.scene.control.Label) overlay.lookup(".operation-label");
            assertThat(label.getText()).isEqualTo(expected.label);
            assertThat(spinner.isIndeterminate()).isTrue();
            var workspace = overlay.getParent();
            var bounds = workspace.sceneToLocal(overlay.localToScene(overlay.getLayoutBounds()));
            assertThat(bounds.getCenterX()).isCloseTo(workspace.getLayoutBounds().getCenterX(), offset(1.0));
            assertThat(bounds.getCenterY()).isCloseTo(workspace.getLayoutBounds().getCenterY(), offset(1.0));
            assertThat(spinner.getWidth()).isEqualTo(80);
            assertThat(spinner.getHeight()).isEqualTo(80);
            assertThat(workspace.getChildrenUnmodifiable().getLast()).isSameAs(overlay);
            assertThat(overlay.isMouseTransparent()).isTrue();
        }
    }

    @Test
    @DisplayName("Copy feedback reflects the clipboard result and restores the current selection action")
    void copyActivityFeedback() throws Exception {
        CountDownLatch restored = new CountDownLatch(1);
        onFx(() -> {
            invoke("setupActivityCopy", new Class<?>[0]);
            var button = (Button) get("copyActivityButton");
            var activity = (TextArea) get("pluginUILogArea");
            assertThat(button.isDisabled()).isTrue();
            activity.setText("Survey saved");
            Clipboard clipboard = mock(Clipboard.class);
            try (var systemClipboard = mockStatic(Clipboard.class)) {
                systemClipboard.when(Clipboard::getSystemClipboard).thenReturn(clipboard);
                when(clipboard.setContent(java.util.Map.of(DataFormat.PLAIN_TEXT, "Survey saved"))).thenReturn(true);
                button.fire();
                assertThat(button.getText()).isEqualTo(DIALOGS.BUTTON_COPIED);

                activity.selectRange(0, 6);
                button.fire();
                verify(clipboard).setContent(java.util.Map.of(DataFormat.PLAIN_TEXT, "Survey"));
                assertThat(button.getText()).isEqualTo(DIALOGS.BUTTON_COPY_FAILED);
                button.textProperty().addListener((_, _, label) -> {
                    if (DIALOGS.BUTTON_COPY_SELECTION.equals(label)) {
                        restored.countDown();
                    }
                });
            }
        });
        assertThat(restored.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Incoming activity preserves text selected for copying")
    void activitySelectionSurvivesNewMessages() throws Exception {
        onFx(() -> {
            TextArea activity = (TextArea) get("pluginUILogArea");
            controller.appendToUILog("Connected to SpeleoDB.\n");
            activity.selectRange(9, 0);
            controller.appendToUILog("Project list refreshed.\n");
            assertThat(activity.getSelectedText()).isEqualTo("Connected");
            assertThat(activity.getAnchor()).isEqualTo(9);
            assertThat(activity.getCaretPosition()).isZero();
        });
    }

    @Test
    @DisplayName("Signed-out navigation starts on Account and keeps project destinations in place")
    void signedOutNavigation() throws Exception {
        onFx(() -> {
            invoke("showAccount", new Class<?>[0]);
            var navigation = (javafx.scene.control.TabPane) get("navigation");
            assertThat(navigation.getTabs()).extracting(Tab::getText)
                    .containsExactly("Account", "Projects", "Survey", "About");
            assertThat(navigation.getSelectionModel().getSelectedIndex()).isZero();
            assertThat(pane("projectsTab").isDisabled()).isTrue();
            assertThat(pane("surveyTab").isDisabled()).isTrue();
        });
    }

    @Test
    @DisplayName("All four tab headers stay in the sidebar when it shrinks and expands")
    void tabRowFitsAfterResize() throws Exception {
        onFx(() -> {
            controller.getSpeleoDBAnchorPane().applyCss();
            var navigation = pane("projectsTab").getTabPane();
            for (int width : List.of(180, 300, 201, 580, 220)) {
                navigation.resize(width, 400);
                navigation.layout();
                assertThat(navigation.lookup(".control-buttons-tab").isVisible()).isFalse();
                var headers = navigation.lookupAll(".tab");
                assertThat(headers).hasSize(4);
                for (var header : headers) {
                    var bounds = navigation.sceneToLocal(header.localToScene(header.getBoundsInLocal()));
                    assertThat(bounds.getWidth()).isPositive();
                    assertThat(bounds.getMinX()).isGreaterThanOrEqualTo(0);
                    assertThat(bounds.getMaxX()).isLessThanOrEqualTo(width);
                }
            }
        });
    }

    @AfterEach
    void cleanup() throws Exception {
        onFx(() -> {
            @SuppressWarnings("unchecked")
            List<Timeline> animations = (List<Timeline>) get("runningAnimations");
            animations.forEach(Timeline::stop);
            animations.clear();
            if (tooltips != null) tooltips.close();
            if (modals != null) modals.close();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"READ_ONLY", "READ_AND_WRITE"})
    @DisplayName("Read-only permission and failed lock both select the project and disable every action")
    void readOnlyProject(String permission) throws Exception {
        JsonObject project = project(permission);
        open(project);
        onFx(() -> {
            assertProjectPane(project, true);
            assertThat(controller.hasActiveProjectLock()).isFalse();
            VBox status = (VBox) get("lockStatusBox");
            assertThat(status.getChildren().getFirst()).isInstanceOf(SVGPath.class);
            assertThat(statusText()).isEqualTo(MESSAGES.PROJECT_READ_ONLY_STATUS);
            // Loading/list refresh must not re-enable project actions.
            invoke("setUILoadingState", new Class<?>[] {LoadingState.class}, LoadingState.REFRESHING);
            invoke("setUILoadingState", new Class<?>[] {LoadingState.class}, LoadingState.IDLE);
        });
        onFx(() -> assertProjectPane(project, true));
        if (permission.equals("READ_ONLY")) {
            verify(service, never()).acquireOrRefreshProjectMutex(any());
        } else {
            verify(service).acquireOrRefreshProjectMutex(project);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"READ_ONLY", "READ_AND_WRITE"})
    @DisplayName("Creating a project uses normal switching and releases only a held lock")
    void newProject(String permission) throws Exception {
        JsonObject previous = project(permission);
        when(service.acquireOrRefreshProjectMutex(previous)).thenReturn(true);
        when(service.releaseProjectMutex(previous)).thenReturn(true);
        open(previous);
        JsonObject created = project("ADMIN");
        when(service.createProject(anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn(created);
        when(service.acquireOrRefreshProjectMutex(created)).thenReturn(true);
        onFx(() -> {
            pane("projectsTab").getTabPane().getSelectionModel().select(pane("projectsTab"));
            ((TextArea) get("uploadMessageArea")).setText("previous message");
            try (var dialogs = mockConstruction(NewProjectDialog.class, (dialog, context) ->
                    when(dialog.showAndWait()).thenReturn(Optional.of(
                        new NewProjectDialog.ProjectData("New cave", "Description", "US", "", ""))))) {
                controller.onCreateNewProject(null);
                assertThat(dialogs.constructed()).hasSize(1);
            }
        });
        runWorker(); // Create via API and queue normal selection on FX.
        onFx(() -> { });
        runWorker(); // Release the previous lock, if held.
        runWorker(); // Acquire the new lock and download the empty project.
        onFx(() -> assertThat(pane("surveyTab").isDisabled()).isTrue());
        finishLoad();
        onFx(() -> {
            assertProjectPane(created, false);
            assertThat(controller.hasActiveProjectLock()).isTrue();
            assertThat(((TextArea) get("uploadMessageArea")).getText()).isEmpty();
            assertThat(((VBox) get("lockStatusBox")).getChildren().getFirst().getAccessibleText())
                    .isEqualTo(MESSAGES.EDITING_LOCK_DESCRIPTION);
            assertThat(statusText()).isEqualTo(MESSAGES.PROJECT_EDITING_STATUS);
        });
        awaitAnimations(TIMINGS.REDRAW_DELAY_MILLIS + TIMINGS.REDRAW_DELAY_MILLIS_2
                + TIMINGS.CENTER_VIEW_DELAY_MILLIS + 300);
        assertThat(redrawRequests.get()).isZero();
        assertThat(centerRequests.get()).isZero();
        var order = inOrder(service);
        order.verify(service).createProject("New cave", "Description", "US", "", "");
        if (permission.equals("READ_AND_WRITE")) {
            order.verify(service).releaseProjectMutex(previous);
        } else {
            verify(service, never()).releaseProjectMutex(any());
        }
        order.verify(service).acquireOrRefreshProjectMutex(created);
        order.verify(service).downloadProject(created, null, false);
        verify(service, never()).createEmptyTmlFileFromTemplate(anyString(), anyString());
    }

    @Test
    @DisplayName("The host dirty property persists across reads and save notifications")
    void persistentDirtyProperty() throws Exception {
        onFx(() -> {
            SpeleoDBPlugin realPlugin = new SpeleoDBPlugin();
            try {
                var hostProperty = realPlugin.getDirtyProperty();
                assertThat(hostProperty.get()).isFalse();
                hostProperty.set(true);
                assertThat(realPlugin.getDirtyProperty()).isSameAs(hostProperty);
                assertThat(realPlugin.getDirtyProperty().get()).isTrue();
                hostProperty.set(false);
                assertThat(realPlugin.getDirtyProperty().get()).isFalse();
            } finally {
                realPlugin.executorService.shutdownNow();
            }
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "select"})
    @DisplayName("Unsaved changes block creation and normal selection before any lock is released")
    void unsavedChangesBlockReplacement(String action) throws Exception {
        JsonObject previous = openLockedProject();
        onFx(() -> {
            dirty.set(true);
            try (var dialogs = mockConstruction(NewProjectDialog.class)) {
                if (action.equals("create")) {
                    controller.onCreateNewProject(null);
                } else {
                    invoke("selectProject", new Class<?>[] {JsonObject.class}, project("ADMIN"));
                }
                assertThat(dialogs.constructed()).isEmpty();
            }
            modals.verify(() -> SpeleoDBModals.showWarning(
                    DIALOGS.TITLE_UNSAVED_CHANGES, MESSAGES.UNSAVED_PROJECT_CHANGES));
            assertProjectPane(previous, false);
        });
        assertThat(workers).isEmpty();
        verify(service, never()).createProject(anyString(), anyString(), anyString(), anyString(), anyString());
        verify(service, never()).releaseProjectMutex(any());
    }

    @Test
    @DisplayName("Cancelling creation keeps the current project and its lock")
    void cancelledCreation() throws Exception {
        JsonObject previous = openLockedProject();
        onFx(() -> {
            try (var dialogs = mockConstruction(NewProjectDialog.class, (dialog, context) ->
                    when(dialog.showAndWait()).thenReturn(Optional.empty()))) {
                controller.onCreateNewProject(null);
                assertThat(dialogs.constructed()).hasSize(1);
            }
            assertProjectPane(previous, false);
        });
        assertThat(workers).isEmpty();
        verify(service, never()).createProject(anyString(), anyString(), anyString(), anyString(), anyString());
        verify(service, never()).releaseProjectMutex(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"apiFailure", "releaseFailure", "dirtyDuringCreation", "dirtyDuringDialog"})
    @DisplayName("Creation failures and newly unsaved edits preserve the current survey and lock")
    void creationDoesNotReplaceCurrentOnFailure(String failure) throws Exception {
        JsonObject previous = openLockedProject();
        CaveSurveyInterface previousSurvey = survey.get();
        JsonObject created = project("ADMIN");
        if (failure.equals("apiFailure")) {
            when(service.createProject(anyString(), anyString(), anyString(), anyString(), anyString()))
                    .thenThrow(new IllegalStateException("Creation failed"));
        } else {
            when(service.createProject(anyString(), anyString(), anyString(), anyString(), anyString()))
                    .thenReturn(created);
        }
        onFx(() -> {
            try (var dialogs = mockConstruction(NewProjectDialog.class, (dialog, context) ->
                    when(dialog.showAndWait()).thenAnswer(call -> {
                        if (failure.equals("dirtyDuringDialog")) dirty.set(true);
                        return Optional.of(new NewProjectDialog.ProjectData("New cave", "Description", "US", "", ""));
                    }))) {
                controller.onCreateNewProject(null);
                assertThat(dialogs.constructed()).hasSize(1);
            }
            if (failure.equals("dirtyDuringCreation")) dirty.set(true);
        });
        if (!failure.equals("dirtyDuringDialog")) {
            runWorker(); // API creation.
            onFx(() -> { });
        }
        if (failure.equals("releaseFailure")) {
            runWorker(); // Failed release aborts the switch.
            verify(service).releaseProjectMutex(previous);
        } else {
            verify(service, never()).releaseProjectMutex(any());
        }
        onFx(() -> {
            assertProjectPane(previous, false);
            assertThat(controller.hasActiveProjectLock()).isTrue();
        });
        assertThat(survey.get()).isSameAs(previousSurvey);
        assertThat(workers).isEmpty();
        verify(service, never()).acquireOrRefreshProjectMutex(created);
        verify(service, never()).downloadProject(created, null, false);
        if (failure.equals("dirtyDuringDialog")) {
            verify(service, never()).createProject(anyString(), anyString(), anyString(), anyString(), anyString());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"dirtyDuringDownload", "downloadFailure"})
    @DisplayName("A failed download or edits made during download never replace the current survey")
    void failedDownloadDoesNotReplaceSurvey(String failure) throws Exception {
        JsonObject previous = openLockedProject();
        CaveSurveyInterface previousSurvey = survey.get();
        JsonObject target = project("ADMIN");
        when(service.releaseProjectMutex(previous)).thenReturn(true);
        when(service.acquireOrRefreshProjectMutex(target)).thenReturn(true);
        when(service.downloadProject(target, null, false)).thenAnswer(call -> {
            if (failure.equals("downloadFailure")) {
                throw new IllegalStateException("Download failed");
            }
            onFx(() -> dirty.set(true));
            return tml;
        });
        onFx(() -> invoke("selectProject", new Class<?>[] {JsonObject.class}, target));
        runWorker(); // Release previous lock.
        runWorker(); // Acquire target lock and attempt download.
        onFx(() -> { });
        if (failure.equals("dirtyDuringDownload")) {
            runWorker(); // Recheck unsaved edits immediately before host LOAD.
        }
        onFx(() -> { });
        onFx(() -> {
            assertThat(pane("projectsTab").isDisabled()).isFalse();
            if (failure.equals("dirtyDuringDownload")) {
                modals.verify(() -> SpeleoDBModals.showWarning(
                        DIALOGS.TITLE_UNSAVED_CHANGES, MESSAGES.UNSAVED_PROJECT_CHANGES));
            }
        });
        assertThat(survey.get()).isSameAs(previousSurvey);
        assertThat(workers).isEmpty();
    }

    @Test
    @DisplayName("A denied lock refresh followed by a failed download removes the old write access")
    void failedReopenAfterLosingLock() throws Exception {
        JsonObject project = openLockedProject();
        when(service.acquireOrRefreshProjectMutex(project)).thenReturn(false);
        when(service.downloadProject(project, null, false)).thenThrow(new IOException("Download interrupted"));
        onFx(() -> invoke("selectProject", new Class<?>[] {JsonObject.class}, project));
        runWorker();
        runWorker();
        onFx(() -> { });
        onFx(() -> {
            assertProjectPane(project, true);
            assertThat(controller.hasActiveProjectLock()).isFalse();
        });
    }

    @Test
    @DisplayName("A missing START station leaves A visible and allows B to open on the first try")
    void invalidTargetThenValidProject() throws Exception {
        JsonObject previous = openLockedProject();
        CaveSurveyInterface original = survey.get();
        JsonObject bad = project("ADMIN");
        when(service.releaseProjectMutex(previous)).thenReturn(true);
        when(service.acquireOrRefreshProjectMutex(bad)).thenReturn(true);
        when(service.releaseProjectMutex(bad)).thenReturn(true);
        Path invalid = Files.write(root.resolve("invalid.tml"), TestFixtures.surveyArchive(
                "<SurveyData><Name>START</Name><Type>VIRTUAL</Type></SurveyData>".repeat(5)));
        when(service.downloadProject(bad, null, false)).thenReturn(invalid);
        onFx(() -> invoke("selectProject", new Class<?>[] {JsonObject.class}, bad));
        runWorker();
        runWorker();
        runWorker();
        onFx(() -> modals.verify(() -> SpeleoDBModals.showSurveyError(
                DIALOGS.TITLE_ARIANE_SURVEY_ERROR, SpeleoDBConstants.TML.MISSING_START + "\n\n" + DIALOGS.ARIANE_SURVEY_SUPPORT)));
        assertThat(survey.get()).isSameAs(original);
        verify(service).releaseProjectMutex(bad);
        assertThat(controller.hasActiveProjectLock()).isFalse();
        open(project("READ_ONLY"));
        assertThat(survey.get()).isNotSameAs(original);
    }

    @Test
    @DisplayName("A successful download with incompatible survey data identifies the Ariane requirement")
    void downloadedInvalidSurveyShowsArianeModal() throws Exception {
        JsonObject bad = project("READ_ONLY");
        when(service.downloadProject(bad, null, false)).thenThrow(
                new TmlSurveyFile.InvalidSurvey(SpeleoDBConstants.TML.INVALID));
        onFx(() -> invoke("selectProject", new Class<?>[] {JsonObject.class}, bad));
        runWorker();
        runWorker();
        onFx(() -> modals.verify(() -> SpeleoDBModals.showSurveyError(DIALOGS.TITLE_ARIANE_SURVEY_ERROR,
                DIALOGS.DOWNLOAD_COMPLETED + "\n\n" + SpeleoDBConstants.TML.INVALID + "\n\n" + DIALOGS.ARIANE_SURVEY_SUPPORT)));
    }

    @Test
    @DisplayName("An Ariane editor failure shows the host detail followed by support contact information")
    void hostFailureShowsSupport() throws Exception {
        String reason = "Invalid passage geometry";
        onFx(() -> {
            invoke("showSurveyFailure", new Class<?>[] {Exception.class, String.class, boolean.class},
                    new ArianeSurveyLoader.HostFailure(reason, null), DIALOGS.TITLE_IMPORT_ERROR, false);
            modals.verify(() -> SpeleoDBModals.showSurveyError(DIALOGS.TITLE_ARIANE_LOAD_ERROR,
                    reason + "\n\n" + DIALOGS.ARIANE_SURVEY_SUPPORT));
        });
    }

    private JsonObject openLockedProject() throws Exception {
        JsonObject previous = project("READ_AND_WRITE");
        when(service.acquireOrRefreshProjectMutex(previous)).thenReturn(true);
        open(previous);
        return previous;
    }

    @Test
    @DisplayName("Opening a writable project restores controls and editing status after read-only")
    void writableAfterReadOnly() throws Exception {
        open(project("READ_ONLY"));
        JsonObject writable = project("READ_AND_WRITE");
        when(service.acquireOrRefreshProjectMutex(writable)).thenReturn(true);
        open(writable);
        onFx(() -> {
            assertProjectPane(writable, false);
            assertThat(statusText()).isEqualTo(MESSAGES.PROJECT_EDITING_STATUS);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"populated", "empty", "nullSurvey", "nullData", "emptiedDuringDelay"})
    @DisplayName("Automatic centering runs only when the current survey has data at dispatch time")
    void centerOnlyWithData(String mode) throws Exception {
        CaveSurveyInterface data = emptySurvey();
        if (mode.equals("populated") || mode.equals("emptiedDuringDelay")) {
            when(data.getSurveyDataInterface()).thenReturn(new ArrayList<>(List.of(mock(SurveyDataInterface.class))));
        } else if (mode.equals("nullData")) {
            when(data.getSurveyDataInterface()).thenReturn(null);
        }
        survey.set(mode.equals("nullSurvey") ? null : data);
        onFx(() -> {
            invoke("centerMapViewerAsync", new Class<?>[0]);
            if (mode.equals("emptiedDuringDelay")) survey.set(emptySurvey());
        });
        awaitAnimations(TIMINGS.CENTER_VIEW_DELAY_MILLIS + 200);
        assertThat(centerRequests.get()).isEqualTo(mode.equals("populated") ? 1 : 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"populated", "empty", "nullSurvey", "nullData", "emptiedBeforeFirst", "emptiedBeforeSecond"})
    @DisplayName("Each delayed redraw checks for data before asking Ariane to render")
    void redrawOnlyWithData(String mode) throws Exception {
        CaveSurveyInterface data = emptySurvey();
        if (mode.equals("populated") || mode.startsWith("emptiedBefore")) {
            when(data.getSurveyDataInterface()).thenReturn(new ArrayList<>(List.of(mock(SurveyDataInterface.class))));
        } else if (mode.equals("nullData")) {
            when(data.getSurveyDataInterface()).thenReturn(null);
        }
        survey.set(mode.equals("nullSurvey") ? null : data);
        onFx(() -> {
            if (mode.equals("emptiedBeforeSecond")) {
                commands.addListener((property, before, after) -> {
                    // The host acknowledges REDRAW by setting DONE inside its listener.
                    if (redrawRequests.get() == 1) {
                        survey.set(emptySurvey());
                    }
                });
            }
            invoke("scheduleRedrawAfterMillis", new Class<?>[] {long.class, boolean.class}, 1L, true);
            if (mode.equals("emptiedBeforeFirst")) survey.set(emptySurvey());
        });
        awaitAnimations(TIMINGS.REDRAW_DELAY_MILLIS_2 + TIMINGS.CENTER_VIEW_DELAY_MILLIS + 300);
        assertThat(redrawRequests.get()).isEqualTo(switch (mode) {
            case "populated" -> 2;
            case "emptiedBeforeSecond" -> 1;
            default -> 0;
        });
        assertThat(centerRequests.get()).isEqualTo(mode.equals("populated") ? 2 : 0);
    }

    private void open(JsonObject project) throws Exception {
        onFx(() -> {
            invoke("selectProject", new Class<?>[] {JsonObject.class}, project);
        });
        runWorker(); // Normal project switch.
        runWorker(); // Lock attempt and download.
        finishLoad();
    }

    private void finishLoad() throws Exception {
        runWorker(); // Host LOAD, then successful completion on FX.
        onFx(() -> { });
        runWorker(); // Actual list refresh.
        onFx(() -> { });
        onFx(() -> { }); // Drain loading-state update queued by completion.
    }

    private void runWorker() throws Exception {
        Runnable worker = workers.poll(5, TimeUnit.SECONDS);
        assertThat(worker).as("Expected background work").isNotNull();
        worker.run();
    }

    private void assertProjectPane(JsonObject project, boolean disabled) throws Exception {
        Tab actions = pane("surveyTab");
        assertThat(actions.isSelected()).isTrue();
        assertThat(actions.isDisabled()).isFalse();
        assertThat(((javafx.scene.control.Label) get("surveyName")).getText()).contains(project.getString("name"));
        assertThat(pane("projectsTab").isSelected()).isFalse();
        for (String field : List.of("uploadButton", "importFromDiskButton", "reloadProjectButton", "uploadMessageArea")) {
            assertThat(((javafx.scene.Node) get(field)).isDisabled()).as(field).isEqualTo(disabled);
        }
        assertThat(((VBox) get("lockStatusBox")).isDisabled()).isFalse();
    }

    private String statusText() throws Exception {
        TextFlow text = (TextFlow) ((VBox) get("lockStatusBox")).getChildren().get(1);
        return ((Text) text.getChildren().getFirst()).getText();
    }

    private static CaveSurveyInterface emptySurvey() {
        CaveSurveyInterface empty = mock(CaveSurveyInterface.class);
        when(empty.getSurveyDataInterface()).thenReturn(new ArrayList<>());
        return empty;
    }

    private static JsonObject project(String permission) {
        return Json.createObjectBuilder().add("id", permission).add("name", permission + " cave")
                .add("permission", permission).addNull("active_mutex").build();
    }

    private Tab pane(String name) throws Exception { return (Tab) get(name); }

    private Object get(String name) throws Exception {
        Field field = SpeleoDBController.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(controller);
    }

    private void set(String name, Object value) throws Exception {
        Field field = SpeleoDBController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    private void invoke(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = SpeleoDBController.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        method.invoke(controller, args);
    }

    private static void awaitAnimations(int millis) throws Exception {
        CountDownLatch elapsed = new CountDownLatch(1);
        onFx(() -> {
            PauseTransition wait = new PauseTransition(Duration.millis(millis));
            wait.setOnFinished(event -> elapsed.countDown());
            wait.play();
        });
        assertThat(elapsed.await(10, TimeUnit.SECONDS)).isTrue();
    }

    private static void onFx(FxAction action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxAction { void run() throws Exception; }
}
