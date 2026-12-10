package org.speleodb.ariane.plugin.speleodb;


import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DEBUG;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.NETWORK;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.UPLOAD;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.ariane.plugin.api.DataServerPlugin;
import com.arianesline.ariane.plugin.api.PluginInterface;
import com.arianesline.ariane.plugin.api.PluginType;
import com.arianesline.cavelib.api.CaveSurveyInterface;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import javafx.stage.StageStyle;


public class SpeleoDBPlugin implements DataServerPlugin {

    public static final int TIMEOUT = NETWORK.DEFAULT_TIMEOUT_MILLIS;
    private final StringProperty commandProperty = new SimpleStringProperty();
    private final BooleanProperty dirtyProperty = new SimpleBooleanProperty();
    private CaveSurveyInterface survey;
    private File surveyFile;
    private Runnable surveyAvailable;
    private final AtomicBoolean lock = new AtomicBoolean(false);

    /* Executor Service for Background Tasks */
    public final ExecutorService executorService = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true); // Mark as daemon thread to allow JVM shutdown
        t.setName(DEBUG.SPELEODB_WORKER_THREAD_NAME);
        return t;
    });

    // ==================== CENTRALIZED LOGGING SYSTEM ====================

    /**
     * Centralized logger instance - used directly without wrapper methods
     */
    private static final SpeleoDBLogger logger = SpeleoDBLogger.getInstance();

    // ==================== PLUGIN IMPLEMENTATION ====================

    /**
     * Default constructor for SpeleoDBPlugin.
     */
    public SpeleoDBPlugin() {
    }

    @Override
    public synchronized File getSurveyFile() {
        return surveyFile;
    }

    @Override
    public synchronized void setSurveyFile(File file) {
        surveyFile = file;

    }

    /** Stable property for the host to publish unsaved survey changes. */
    @Override
    public BooleanProperty getDirtyProperty() {
        return dirtyProperty;
    }

    @Override
    public StringProperty getCommandProperty() {
        return commandProperty;
    }

    @Override
    public synchronized CaveSurveyInterface getSurvey() {
        return survey;
    }

    @Override
    public synchronized void setSurvey(CaveSurveyInterface survey) {
        this.survey = survey;
        lock.set(false);
        if (survey != null && surveyAvailable != null) {
            surveyAvailable.run();
        }
    }

    synchronized void onLoadSurveyAvailable(Runnable listener) {
        surveyAvailable = listener;
    }

    /**
     * Shows a confirmation dialog asking the user if they want to release the project lock before shutdown.
     *
     * @param projectName the name of the project that has an active lock
     * @return true if the user wants to release the lock, false otherwise
     */
    public boolean showShutdownConfirmation(String projectName) {
        // Deprecated behavior: always release without prompting. Keep method for compatibility.
        return true;
    }

    /**
     * Loads the FXML UI using the singleton controller instance.
     * This ensures the same controller is used whether called from showUI() or getUINode().
     */
    private Parent loadUIWithSharedController() {
        SpeleoDBController controller = SpeleoDBController.getInstance();
        controller.parentPlugin = this; // Set the parent plugin reference
        FXMLLoader fxmlLoader = new FXMLLoader(getClass().getResource("/fxml/SpeleoDB.fxml"));
        fxmlLoader.setClassLoader(SpeleoDBPlugin.class.getClassLoader());
        fxmlLoader.setController(controller);

        try {
            Parent root = fxmlLoader.load();

            return root;
        } catch (IOException e) {
            logger.error("Error loading FXML for SpeleoDB UI: " + e.getMessage(), e);
            return null;
        }
    }

    @Override
    public void showUI() {
        Parent root = loadUIWithSharedController();
        if (root != null) {
            Stage stage = new Stage();
            stage.initStyle(StageStyle.DECORATED);
            stage.setScene(new Scene(root));
            stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream("/images/logo.png"))));
            stage.setTitle("SpeleoDB");
            // Attach global FX event logger to help discover control IDs/events
            // FX Event Logger (disabled by default) — enable via SpeleoDBConstants.DEBUG.ENABLE_FX_EVENT_LOGGER
            if (SpeleoDBConstants.DEBUG.ENABLE_FX_EVENT_LOGGER) {
                stage.getScene().addEventFilter(javafx.event.Event.ANY, evt -> {
                    try {
                        Object tgt = evt.getTarget();
                        Object src = evt.getSource();
                        String target = (tgt != null) ? tgt.getClass().getName() : "unknown";
                        String source = (src != null) ? src.getClass().getName() : "unknown";
                        String type = (evt.getEventType() != null) ? evt.getEventType().getName() : "unknown";
                        String nodeId = (tgt instanceof javafx.scene.Node node) ? node.getId() : null;
                        String text = null;
                        if (tgt instanceof javafx.scene.control.Labeled labeled) {
                            text = labeled.getText();
                        } else if (tgt instanceof javafx.scene.control.TextInputControl textInputControl) {
                            text = textInputControl.getText();
                        }
                        logger.info("FX EVENT: type=" + type +
                                    ", target=" + target +
                                    (nodeId != null ? ", id=" + nodeId : "") +
                                    (text != null ? ", text=\"" + text + "\"" : "") +
                                    ", source=" + source);
                    } catch (Exception e) {
                        logger.debug("FX event logging error: " + e.getMessage());
                    }
                });
            }
            stage.show();
        }
    }

    @Override
    public Node getUINode() {
        Parent content = loadUIWithSharedController();
        if (content != null) {
            EmbeddedSidebar.preserveWidth(content);
        }
        return content;
    }

    @Override
    public Image getIcon() {
        return new Image(Objects.requireNonNull(getClass().getResourceAsStream("/images/logo.png")));
    }

    @Override
    public void closeUI() {
        // Plugin cleanup during application shutdown
        // NOTE: No confirmation dialogs here - they're handled by the window close handler
        // This prevents app crashes during the JavaFX shutdown sequence

        SpeleoDBController controller = SpeleoDBController.getInstance();

        // Just log the current state, don't show any dialogs
        if (controller.hasActiveProjectLock()) {
            String projectName = controller.getCurrentProjectName();
            logger.info("Application shutting down with active lock on: " + projectName);
            logger.info("JVM shutdown hook will release the project lock.");
        }

		// Proactively perform shutdown cleanup to release locks even if JVM is not terminated yet.
		// This call is idempotent and will not conflict with the JVM shutdown hook.
		controller.performShutdownCleanup();

        // Cleanup resources to prevent shutdown hangs
        controller.cleanup();

        // Shutdown the executor service quickly during application shutdown
        try {
            executorService.shutdown(); // Disable new tasks from being submitted
            if (!executorService.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                // Cancel currently executing tasks
                executorService.shutdownNow();
                // Wait briefly for tasks to respond to being cancelled
                if (!executorService.awaitTermination(500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    logger.warn("SpeleoDB executor did not terminate cleanly");
                }
            }
        } catch (InterruptedException ie) {
            // (Re-)Cancel if current thread also interrupted
            executorService.shutdownNow();
            // Preserve interrupt status
            Thread.currentThread().interrupt();
        }

        // Shutdown centralized logging system last
        logger.info("SpeleoDB Plugin shutting down");
        logger.shutdown();
    }


    public void saveSurvey() {
        requestSurveySave().exceptionally(error -> {
            logger.warn(UPLOAD.SAVE_FAILED + error.getClass().getSimpleName());
            return null;
        });
    }

    /** Completes after invoking ONE host action, not after the asynchronous disk save. */
    CompletableFuture<Void> requestSurveySave() {
        return requestSurveySave(() -> true);
    }

    /** Checks the requesting survey context on FX immediately before invoking the host. */
    CompletableFuture<Void> requestSurveySave(BooleanSupplier contextValid) {
        CompletableFuture<Void> dispatched = new CompletableFuture<>();
        Runnable request = () -> {
            if (dispatched.isDone()) {
                return;
            }
            try {
                if (!contextValid.getAsBoolean()) {
                    throw new IllegalStateException(UPLOAD.SESSION_CHANGED);
                }
                SpeleoDBController controller = SpeleoDBController.getInstance();
                Scene scene = controller.getSpeleoDBAnchorPane() == null ? null
                        : controller.getSpeleoDBAnchorPane().getScene();
                dispatchSurveySave(scene);
                dispatched.complete(null);
            } catch (Exception e) {
                dispatched.completeExceptionally(e);
            }
        };
        try {
            if (Platform.isFxApplicationThread()) {
                request.run();
            } else {
                Platform.runLater(request);
            }
        } catch (Exception e) {
            dispatched.completeExceptionally(e);
        }
        return dispatched;
    }

    /** Must be called on the FX thread. A failed invoked action never falls through. */
    void dispatchSurveySave(Scene scene) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(UPLOAD.SAVE_FAILED);
        }
        if (scene != null) {
            boolean isMac = System.getProperty(UPLOAD.OS_NAME_PROPERTY).toLowerCase(Locale.ROOT)
                    .contains(UPLOAD.MAC_OS);
            KeyCombination shortcut = new KeyCodeCombination(KeyCode.S,
                    isMac ? KeyCombination.META_DOWN : KeyCombination.CONTROL_DOWN);
            Runnable accelerator = scene.getAccelerators().get(shortcut);
            if (accelerator == null) {
                accelerator = scene.getAccelerators().get(
                        new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN));
            }
            if (accelerator != null) {
                dispatchSaveActions(accelerator, null);
                return;
            }
            Node node = scene.lookup(UPLOAD.SAVE_BUTTON_SELECTOR);
            if (node instanceof Button button && !button.isDisabled()) {
                dispatchSaveActions(null, button::fire);
                return;
            }
        }
        dispatchSaveActions(null, null);
    }

    /** Select exactly one action; never issue another save after a handler throws. */
    void dispatchSaveActions(Runnable accelerator, Runnable button) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(UPLOAD.SAVE_FAILED);
        }
        if (accelerator != null) {
            accelerator.run();
            logger.debug(UPLOAD.SAVE_LOG.formatted(UPLOAD.SAVE_ACCELERATOR));
            return;
        }
        if (button != null) {
            button.run();
            logger.debug(UPLOAD.SAVE_LOG.formatted(UPLOAD.SAVE_BUTTON));
            return;
        }
        if (DataServerCommands.SAVE.name().equals(commandProperty.get())) {
            commandProperty.set(DataServerCommands.DONE.name());
        }
        commandProperty.set(DataServerCommands.SAVE.name());
        logger.debug(UPLOAD.SAVE_LOG.formatted(UPLOAD.SAVE_COMMAND));
    }

    @Override
    public PluginInterface getInterfaceType() {
        return PluginInterface.LEFT_TAB;
    }

    @Override
    public String getName() {
        return "SpeleoDB";
    }

    @Override
    public PluginType getType() {
        return PluginType.DATASERVER;
    }

    @Override
    public void showSettings() {

    }
}
