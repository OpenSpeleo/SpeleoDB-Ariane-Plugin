package org.speleodb.ariane.plugin.speleodb;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.prefs.Preferences;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.API;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.ARIANE_JAVAFX;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.AccessLevel;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.BUTTON_TYPES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DIALOGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DIMENSIONS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.JSON_FIELDS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.LoadingState;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.MESSAGES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PATHS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PREFERENCES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.STYLES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.SortMode;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TIMINGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.UPLOAD;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.URLS;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.cavelib.api.CaveSurveyInterface;

import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Worker;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;
import javafx.scene.web.WebView;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Controller for managing the SpeleoDB user interface.
 * Delegates server communication to SpeleoDBService.
 */
public class SpeleoDBController implements Initializable {
    // Centralized logger instance (MUST be initialized before 'instance')
    private static final SpeleoDBLogger logger = SpeleoDBLogger.getInstance();

    // Singleton instance - eagerly initialized
    private static final SpeleoDBController instance = new SpeleoDBController();

    // Latch to ensure FXML is fully initialized before UI operations can proceed.
    // This prevents NullPointerExceptions when background threads try to access UI components
    // before FXMLLoader has injected the @FXML fields.
    private final CountDownLatch fxmlInitializedLatch = new CountDownLatch(1);

    // Track scenes that already have the global event logger attached
    private final java.util.Set<javafx.scene.Scene> eventLoggedScenes =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /**
     * Gets the singleton instance of SpeleoDBController.
     *
     * @return the singleton instance
     */
    public static SpeleoDBController getInstance() {
        return instance;
    }

    /**
     * Resets the singleton instance state.
     * Since we use eager initialization, we can't null the instance,
     * but we can reset its state for testing purposes.
     */
    protected static void resetInstance() {
        // Clear the controller state for tests
        instance.currentProject = null;
        instance.cachedProjectList = null;
        if (instance.speleoDBService != null) {
            instance.speleoDBService.logout();
        }
    }

    public SpeleoDBPlugin parentPlugin;
    public Button signupButton;
    public TextArea serverTextArea;

    // UI Components (Injected by FXML)
    @FXML
    AnchorPane speleoDBAnchorPane;

    public AnchorPane getSpeleoDBAnchorPane() {
        return speleoDBAnchorPane;
    }
    @FXML
    private Button connectionButton;
    // Removed unlock button; save action is full width in UI
    @FXML
    private Button uploadButton;
    @FXML
    private Button importFromDiskButton;
    @FXML
    private Button reloadProjectButton;
    @FXML
    private ListView<Button> projectListView;
    @FXML
    private TextField projectSearchField;
    @FXML
    private Button clearProjectSearchButton;
    @FXML
    private Label projectCountLabel;
    private static final Object PROJECT_SEARCH_KEY = new Object();
    private final ObservableList<Button> projectButtons = FXCollections.observableArrayList();
    @FXML
    private Button createNewProjectButton;
    @FXML
    private Button refreshProjectsButton;
    @FXML
    private Button sortByNameButton;
    @FXML
    private Button sortByDateButton;
    @FXML
    private PasswordField oauthtokenPasswordField;
    @FXML
    private PasswordField passwordPasswordField;
    @FXML
    public ProgressIndicator serverProgressIndicator;
    @FXML
    private TextArea pluginUILogArea;
    @FXML
    private TextField emailTextField;
    @FXML
    private TextField instanceTextField;
    @FXML
    private TextArea uploadMessageArea;
    @FXML
    private Label commitMessageCount;
    @FXML
    private Label surveyName;
    @FXML
    private Tab surveyTab;
    @FXML
    private Tab projectsTab;
    @FXML
    private WebView aboutWebView;
    @FXML
    private VBox aboutError;
    @FXML
    private Button copyActivityButton;
    @FXML
    private TabPane navigation;
    @FXML
    private Button resetButton;
    @FXML
    private Label versionLabel;
    @FXML
    private javafx.scene.layout.VBox lockStatusBox;

    // SpeleoDBService instance for handling server communication.
    private SpeleoDBService speleoDBService;

    // Note: Constants moved to SpeleoDBConstants class

    // Thread-safe shutdown coordination
    private volatile boolean shutdownInProgress = false;
    private final Object shutdownLock = new Object();
    private Thread jvmShutdownHook;
    private volatile boolean uncaughtHandlerInstalled = false;

    // Internal Controller Data
    // A read-only survey also has an available tab, even though currentProject tracks only edits.
    private boolean surveyAvailable;
    private volatile JsonObject currentProject = null;
    private final AtomicBoolean replacementInProgress = new AtomicBoolean();
    private volatile JsonObject pendingOpenLock;
    private final ArianeSurveyLoader surveyLoader = new ArianeSurveyLoader();
    private final AtomicBoolean uploadInProgress = new AtomicBoolean();

    // Sorting state
    private SortMode currentSortMode = SortMode.BY_NAME; // Default to sort by name

    // Store the original project data for sorting without API calls
    private JsonArray cachedProjectList = null;
    private long latestListingRequest;
    private long foregroundListingRequest;

    // Track running animations to stop them during cleanup
    private final List<Timeline> runningAnimations = new ArrayList<>();

    /**
     * Helper method to create and track Timeline animations for cleanup
     */
    private Timeline createTrackedTimeline(KeyFrame... keyFrames) {
        Timeline timeline = new Timeline(keyFrames);
        synchronized (runningAnimations) {
            runningAnimations.add(timeline);
        }
        timeline.setOnFinished(e -> {
            synchronized (runningAnimations) {
                runningAnimations.remove(timeline);
            }
        });
        return timeline;
    }

    /**
     * Schedules a delayed REDRAW command on the JavaFX Application Thread.
     * Adds a configurable delay before notifying the host to redraw.
     */
    private void scheduleRedrawAfterMillis(long delayMillis, boolean recursive) {
        if (parentPlugin == null) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> scheduleRedrawAfterMillis(delayMillis, recursive));
            return;
        }

        Timeline delay = createTrackedTimeline(
            new KeyFrame(Duration.millis((double) delayMillis), e -> {
                try {
                    // Ariane's REDRAW handler warns when the survey is empty.
                    // Check at dispatch time, including the second delayed redraw.
                    if (!surveyLoader.canEdit(parentPlugin) || !hasSurveyData()) {
                        return;
                    }
                    // Need to be executed twice to ensure proper REDRAW
                    parentPlugin.getCommandProperty().set(DataServerCommands.REDRAW.name());
                    // After the final (non-recursive) REDRAW, trigger CENTER VIEW
                    centerMapViewerAsync();
                    if (recursive) {
                        scheduleRedrawAfterMillis(TIMINGS.REDRAW_DELAY_MILLIS_2, false);
                    }
                    else {
                        // Only log in the nested call - end of routine
                        logger.info("Project loaded successfully, triggering redraw");
                    }
                } catch (Exception ex) {
                    logger.debug("Redraw scheduling error: " + ex.getMessage());
                }
            })
        );
        delay.play();
    }

    private boolean hasSurveyData() {
        CaveSurveyInterface survey = parentPlugin.getSurvey();
        if (survey == null) {
            return false;
        }
        var data = survey.getSurveyDataInterface();
        return data != null && !data.isEmpty();
    }

    /**
     * Returns the CENTER VIEW button if available, preferring lookup by assigned id.
     */
    public Button findCenterViewButton() {
        if (speleoDBAnchorPane == null || speleoDBAnchorPane.getScene() == null) return null;
        javafx.scene.Scene scene = speleoDBAnchorPane.getScene();
        return findButtonByTooltip(scene.getRoot(), ARIANE_JAVAFX.CENTER_VIEW_TOOLTIP);
    }

    private Button findButtonByTooltip(javafx.scene.Node node, String tooltipText) {
        if (node == null || tooltipText == null) return null;
        if (node instanceof Button btn) {
            Tooltip tt = btn.getTooltip();
            if (tt != null && tooltipText.equalsIgnoreCase(String.valueOf(tt.getText()).trim())) {
                return btn;
            }
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                Button found = findButtonByTooltip(child, tooltipText);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Triggers the CENTER VIEW button shortly after the final redraw.
     * Uses a small delay to let host layout settle before lookup and fire.
     */
    private void centerMapViewerAsync() {
        if (speleoDBAnchorPane == null || speleoDBAnchorPane.getScene() == null) {
            return;
        }

        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> centerMapViewerAsync());
            return;
        }

        Timeline delay = createTrackedTimeline(
            new KeyFrame(Duration.millis(TIMINGS.CENTER_VIEW_DELAY_MILLIS), e -> {
                try {
                    if (!surveyLoader.canEdit(parentPlugin) || !hasSurveyData()) {
                        return;
                    }
                    Button btn = findCenterViewButton();
                    if (btn != null) {
                        btn.fire();
                        logger.info("Map has been recentered successfully ...");
                    } else {
                        logger.warn(
                            "CENTER VIEW button (tooltip '" + ARIANE_JAVAFX.CENTER_VIEW_TOOLTIP + "') not found. " +
                            "Impossible to center the map. Skipping ..."
                        );
                    }
                } catch (Exception ex) {
                    logger.warn("Failed to trigger center the map: " + ex.getMessage());
                }
            })
        );
        delay.play();


    }


    /**
     * Private constructor for singleton pattern.
     * SpeleoDBService initialization moved to initialize() method.
     */
    private SpeleoDBController() {
        // Service initialization moved to initialize() to avoid 'this' escape
        // Install shutdown safety as early as possible; both are idempotent
        setupShutdownHook();
        setupUncaughtExceptionHandler();
    }

    /**
     * Protected constructor for test subclasses only.
     * This allows test classes to extend SpeleoDBController for mocking
     * while maintaining the singleton pattern in production code.
     *
     * @param testOnly marker parameter to distinguish from private constructor
     */
    protected SpeleoDBController(boolean testOnly) {
        // Service initialization moved to initialize() to avoid 'this' escape
        // This constructor is only for test subclasses
    }

    // ========================= UTILITY FUNCTIONS ========================= //

    /**
     * Appends a message directly to the UI log area.
     * This method should only be called from the JavaFX Application Thread.
     * Used by the centralized logging system in SpeleoDBPlugin.
     */
    public void appendToUILog(String message) {
        if (pluginUILogArea == null) {
            return;
        }
        var viewport = (ScrollPane) pluginUILogArea.lookup(".scroll-pane");
        int anchor = pluginUILogArea.getAnchor();
        int caret = pluginUILogArea.getCaretPosition();
        double top = pluginUILogArea.getScrollTop();
        boolean follow = anchor == caret && (viewport == null || viewport.getVvalue() >= viewport.getVmax()
                || viewport.getContent().getLayoutBounds().getHeight() <= viewport.getViewportBounds().getHeight());
        pluginUILogArea.appendText(message);
        if (follow) {
            pluginUILogArea.setScrollTop(Double.MAX_VALUE);
        } else {
            pluginUILogArea.selectRange(anchor, caret);
            pluginUILogArea.setScrollTop(top);
        }
    }

    /**
     * Shows a success animation overlay with customizable message.
     *
     * @param message the success message to display (optional, defaults to "Success")
     */
    private void showSuccessAnimation(String message) {
        SpeleoDBTooltips.showSuccess(message);
    }

    /**
     * Shows an error animation overlay with customizable message.
     * Enhanced with a more prominent red ERROR styling.
     *
     * @param message the error message to display (optional, defaults to "ERROR")
     */
    private void showErrorAnimation(String message) {
        SpeleoDBTooltips.showError(message);
    }

    /**
     * Shows an error animation with the default "ERROR" message.
     */
    private void showErrorAnimation() {
        showErrorAnimation(null);
    }

    /** Stamp only the survey that Ariane confirmed for this project. Runs on the FX thread. */
    private void checkAndUpdateSpeleoDBId(JsonObject project) {
        CaveSurveyInterface loaded = surveyLoader.confirmedSurvey();
        try {
            String id = project.getString(JSON_FIELDS.ID);
            if (loaded != null && !id.equals(loaded.getExtraData())) {
                loaded.setExtraData(id);
                logger.debug("Updated the loaded survey's SpeleoDB ID: " + id);
            }
        } catch (RuntimeException e) {
            logger.error("Could not update the loaded survey's SpeleoDB ID", e);
        }
    }

    // ===================== NETWORK ERROR DETECTION ======================= //

    /**
     * Safely extracts a meaningful error message from an exception.
     * Handles cases where getMessage() returns null by falling back to exception class name.
     *
     * @param exception the exception to extract message from
     * @return a non-null error message
     */
    private String getSafeErrorMessage(Exception exception) {
        if (exception == null) return "Unknown error";

        String message = exception.getMessage();
        if (message != null && !message.trim().isEmpty()) {
            return message;
        }

        // Fall back to exception class name if message is null or empty
        return exception.getClass().getSimpleName();
    }

    /**
     * Analyzes an exception to determine if it's a server offline error.
     * Detects various network connectivity issues that indicate the server is unreachable.
     *
     * @param exception the exception to analyze
     * @return true if the error indicates the server is offline/unreachable
     */
    private boolean isServerOfflineError(Exception exception) {
        if (exception == null) return false;

        String message = exception.getMessage();
        if (message == null) message = "";
        message = message.toLowerCase(Locale.ROOT);

        // Check exception type
        String exceptionType = exception.getClass().getSimpleName().toLowerCase(Locale.ROOT);

        // Connection refused, host unreachable, network errors
        return message.contains("connection refused") ||
               message.contains("no route to host") ||
               message.contains("host unreachable") ||
               message.contains("network is unreachable") ||
               message.contains("connection reset") ||
               message.contains("unknown host") ||
               message.contains("name resolution failed") ||
               exceptionType.contains("connectexception") ||
               exceptionType.contains("unknownhostexception") ||
               exceptionType.contains("noroutetohostexception");
    }

    /**
     * Analyzes an exception to determine if it's a timeout error.
     * Detects various timeout scenarios during network operations.
     *
     * @param exception the exception to analyze
     * @return true if the error indicates a timeout occurred
     */
    private boolean isTimeoutError(Exception exception) {
        if (exception == null) return false;

        String message = exception.getMessage();
        if (message == null) message = "";
        message = message.toLowerCase(Locale.ROOT);

        // Check exception type
        String exceptionType = exception.getClass().getSimpleName().toLowerCase(Locale.ROOT);

        // Various timeout conditions
        return message.contains("timed out") ||
               message.contains("timeout") ||
               message.contains("read timeout") ||
               message.contains("connect timeout") ||
               message.contains("operation timeout") ||
               exceptionType.contains("timeout") ||
               exceptionType.contains("sockettimeoutexception") ||
               exceptionType.contains("httptimeoutexception") ||
               exceptionType.contains("interruptedexception");
    }

    /**
     * Creates an appropriate error message based on the type of network error.
     * Provides user-friendly messages for different error scenarios.
     *
     * @param exception the exception that occurred
     * @param operation the operation that was being performed (e.g., "Connection", "Upload")
     * @return a user-friendly error message
     */
    private String getNetworkErrorMessage(Exception exception, String operation) {
        if (isServerOfflineError(exception)) {
            return """
                   Can't reach server - Please check:
                   \u2022 Server is online and accessible
                   \u2022 Network connection is working
                   \u2022 Server URL is correct
                   \u2022 Firewall isn't blocking the connection""";
        } else if (isTimeoutError(exception)) {
            return """
                   Request timed out - Server may be:
                   \u2022 Overloaded or slow to respond
                   \u2022 Experiencing network issues
                   \u2022 Temporarily unavailable
                   Try again in a few moments""";
        } else {
            // Generic network error
            return operation + " failed: " + exception.getMessage();
        }
    }

    /**
     * Builds the guidance text appended to upload error messages (without the URL).
     * The URL should be passed separately to enable clickable links in dialogs.
     */
    static String buildUploadFailureGuidance() {
        return MESSAGES.CONTACT_ADMIN_HINT + "\n\n" +
               MESSAGES.UPLOAD_FALLBACK_HINT;
    }

    /**
     * Builds the web-upload fallback URL for a given instance and project.
     *
     * @param instance  the resolved SpeleoDB instance URL (e.g. "https://www.speleodb.org")
     * @param projectId the project UUID
     * @return the full upload URL
     */
    static String buildUploadUrl(String instance, String projectId) {
        return instance + String.format(API.WEB_UPLOAD_PATH, projectId);
    }

    // ====================== INPUT VALIDATION METHODS ====================== //

    /**
     * Validates OAuth token format using regex pattern.
     * OAuth tokens should be exactly 40 hexadecimal characters (0-9, a-f).
     *
     * @param token the OAuth token to validate
     * @return true if token matches the expected format, false otherwise
     */
    private boolean validateOAuthToken(String token) {
        if (token == null) {
            return false;
        }

        // Remove any whitespace and convert to lowercase for validation
        String cleanToken = token.trim().toLowerCase(Locale.ROOT);

        // Regex pattern: exactly 40 hexadecimal characters
        String oauthPattern = "^[a-f0-9]{40}$";

        boolean isValid = cleanToken.matches(oauthPattern);

        if (!isValid) {
            logger.info("OAuth token format validation: FAILED - Expected 40 hex characters, got: " +
                      cleanToken.length() + " characters");
        }

        return isValid;
    }

    // ==================== USER PREFERENCES' MANAGEMENT =================== //

    /**
     * Gets the preferences node for this controller.
     * Uses test-specific preferences when running in test mode to avoid affecting user preferences.
     */
    protected Preferences getPreferencesNode() {
        // Check if we're running in test mode using the constant from SpeleoDBConstants
        if (SpeleoDBConstants.TEST_MODE) {
            // Use test-specific preferences node to avoid affecting user's real preferences
            return Preferences.userRoot().node(PREFERENCES.TEST_PREFERENCES_NODE);
        } else {
            // Use normal preferences for production
            return Preferences.userNodeForPackage(SpeleoDBController.class);
        }
    }

    private void loadPreferences() {
        Preferences prefs = getPreferencesNode();
        emailTextField.setText(prefs.get(PREFERENCES.PREF_EMAIL, ""));
        passwordPasswordField.setText(prefs.get(PREFERENCES.PREF_PASSWORD, ""));
        oauthtokenPasswordField.setText(prefs.get(PREFERENCES.PREF_OAUTH_TOKEN, ""));
        instanceTextField.setText(prefs.get(PREFERENCES.PREF_INSTANCE, PREFERENCES.DEFAULT_INSTANCE));
    }

    /**
     * Saves user preferences based on the current UI state.
     * Validates OAuth token format before saving to prevent invalid tokens from being persisted.
     * Always saves credentials.
     */
    private void savePreferences() {
        Preferences prefs = getPreferencesNode();

        // Save email and instance
        prefs.put(PREFERENCES.PREF_EMAIL, emailTextField.getText());
        prefs.put(PREFERENCES.PREF_INSTANCE, instanceTextField.getText());

        String oauthToken = oauthtokenPasswordField.getText();
        String password = passwordPasswordField.getText();

        if (oauthToken != null && !oauthToken.trim().isEmpty()) {
            // If OAuth token is provided, save it and remove password
            prefs.put(PREFERENCES.PREF_PASSWORD, password);

            if (validateOAuthToken(oauthToken)) {
                prefs.put(PREFERENCES.PREF_OAUTH_TOKEN, oauthToken);
                logger.debug(MESSAGES.OAUTH_TOKEN_SAVED);
            } else {
                oauthtokenPasswordField.setText("");
                prefs.remove(PREFERENCES.PREF_OAUTH_TOKEN);
                logger.error(MESSAGES.OAUTH_TOKEN_INVALID_NOT_SAVED);
            }

        } else {
            // Remove OAuth token if field is empty
            prefs.remove(PREFERENCES.PREF_OAUTH_TOKEN);

            // Save password only if not empty, otherwise remove it
            if (password != null && !password.trim().isEmpty()) {
                prefs.put(PREFERENCES.PREF_PASSWORD, password);
                logger.info(MESSAGES.PASSWORD_SAVED);
            } else {
                // Don't save invalid token, but log the issue
                prefs.remove(PREFERENCES.PREF_PASSWORD);
                logger.error("Password fieldis empty.");
            }
        }
    }

    // ==================== UI INITIALIZATION FUNCTIONS ==================== //

    /**
     * Determines if the application is running in debug mode.
     * Checks multiple sources: debug properties file, system properties, and environment variables.
     */
    private boolean isDebugMode() {
        // First, check for debug.properties file in resources
        try {
            var debugPropsStream = getClass().getResourceAsStream("/debug.properties");
            if (debugPropsStream != null) {
                java.util.Properties props = new java.util.Properties();
                props.load(debugPropsStream);
                if (Boolean.parseBoolean(props.getProperty("debug.mode", "false"))) {
                    return true;
                }
            }
        } catch (IOException e) {
            // If loading properties fails, continue with other checks
        }

        // Check system property
        if (Boolean.parseBoolean(System.getProperty("speleodb.debug.mode", "false"))) {
            return true;
        }

        return Boolean.parseBoolean(System.getenv("SPELEODB_DEBUG_MODE"));
    }

    private void showAccount() {
        surveyAvailable = false;
        surveyName.setText("");
        navigation.getSelectionModel().selectFirst();
        projectsTab.setDisable(true);
        surveyTab.setDisable(true);
    }

    /**
     * Sets up default UI configurations.
     */
    private void setupUI() {
        showAccount();
        createNewProjectButton.setDisable(true); // Disabled until authenticated
        refreshProjectsButton.setDisable(true); // Disabled until authenticated
        serverProgressIndicator.setVisible(false);

        // ====================== CONNECTION PANE ====================== //
        connectionButton.setText(DIALOGS.BUTTON_CONNECT);

        signupButton.managedProperty().bind(signupButton.visibleProperty());
        signupButton.setVisible(true);

        // ====================== ABOUT PANE ====================== //

        aboutError.visibleProperty().bind(aboutWebView.getEngine().getLoadWorker().stateProperty()
                .isEqualTo(Worker.State.FAILED));
        aboutWebView.visibleProperty().bind(aboutError.visibleProperty().not());
        loadAboutPage();

        // ====================== PROJECT ACTIONS PANE ====================== //

        // Set prompt text for upload message field
        uploadMessageArea.setPromptText(DIALOGS.PROMPT_UPLOAD_MESSAGE);
        SpeleoDBModals.configureCommitMessageInput(uploadMessageArea, commitMessageCount);

        setupProjectStatusMessage(true);

        // ====================== LOG PANE ====================== //

        setupActivityCopy();
    }

    private void setupActivityCopy() {
        TextArea activity = pluginUILogArea;
        var prompt = Bindings.when(activity.selectedTextProperty().isEmpty())
                .then(DIALOGS.BUTTON_COPY_LOG).otherwise(DIALOGS.BUTTON_COPY_SELECTION);
        var feedback = new SimpleStringProperty("");
        var reset = new PauseTransition(Duration.seconds(TIMINGS.COPY_FEEDBACK_SECONDS));
        reset.setOnFinished(event -> feedback.set(""));

        copyActivityButton.disableProperty().bind(activity.textProperty().isEmpty());
        copyActivityButton.textProperty().bind(Bindings.when(feedback.isEmpty()).then(prompt).otherwise(feedback));
        copyActivityButton.setOnAction(event -> {
            feedback.set(copyActivity(activity) ? DIALOGS.BUTTON_COPIED : DIALOGS.BUTTON_COPY_FAILED);
            reset.playFromStart();
        });
    }

    @FXML
    private void loadAboutPage() {
        aboutWebView.getEngine().load(URLS.WEBVIEW);
    }

    private static boolean copyActivity(TextArea activity) {
        var content = new ClipboardContent();
        String selection = activity.getSelectedText();
        content.putString(selection.isEmpty() ? activity.getText() : selection);
        try {
            return Clipboard.getSystemClipboard().setContent(content);
        } catch (RuntimeException e) {
            logger.debug("Could not copy activity to the clipboard: " + e);
            return false;
        }
    }

    /**
     * Sets up keyboard shortcuts for the application.
     */
    private void setupKeyboardShortcuts() {
        // Create Ctrl+S (Windows/Linux) / Cmd+S (Mac) key combination
        // SHORTCUT_DOWN automatically maps to Ctrl on Windows/Linux and Cmd on Mac
        KeyCombination saveKeyCombination = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);

        // Add key event filter to the main anchor pane
        speleoDBAnchorPane.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (saveKeyCombination.match(event)) {
                // Only handle the shortcut if user has an active project lock
                if (hasActiveProjectLock()) {
                    event.consume(); // Prevent default behavior

                    String projectName = currentProject.getString("name");
                    SpeleoDBModals.showSaveModal(projectName, this::uploadProjectWithMessage, speleoDBAnchorPane);
                }
                // If no active lock, let the key event pass through (don't consume it)
            }
        });
    }

    /**
     * Sets up the version display label.
     * Initializes the version label with the current plugin version from constants.
     */
    private void setupVersionDisplay() {
        if (versionLabel != null) {
            versionLabel.setText(SpeleoDBConstants.VERSION_DISPLAY);
        }
    }

    /**
     * Sets up robust shutdown handling that works 100% of the time on all platforms.
     * Uses a JVM shutdown hook to catch ALL termination scenarios including:
     * - Normal window closes, Task Manager kills, System shutdown, Force termination
     *
     * This ensures project locks are always released regardless of how the application terminates.
     */
    private void setupShutdownHook() {
        // Avoid double-registration if initialize() also calls this
        if (jvmShutdownHook != null) {
            logger.debug("JVM shutdown hook already installed; skipping duplicate install");
            return;
        }
        // JVM shutdown hook catches ALL termination scenarios on Windows
        jvmShutdownHook = new Thread(this::performShutdownCleanup, "SpeleoDB-ShutdownHook");
        Runtime.getRuntime().addShutdownHook(jvmShutdownHook);
        logger.info("JVM shutdown hook installed - will catch all termination scenarios");
    }

    /**
     * Installs a default uncaught exception handler to log uncaught exceptions.
     * Idempotent: will only install once.
     *
     * Forward failures from the active Ariane load to its waiting caller.
     * The JVM shutdown hook handles cleanup when the application actually terminates.
     * Uncaught exceptions in JavaFX do not necessarily terminate the application,
     * so calling performShutdownCleanup() here would incorrectly release project locks
     * while the user is still working.
     */
    private void setupUncaughtExceptionHandler() {
        if (uncaughtHandlerInstalled) {
            return;
        }
        try {
            var previousHandler = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    logger.error("Uncaught exception in thread: " + thread.getName() +
                        " - Exception: " + throwable.getClass().getSimpleName() + ": " + throwable.getMessage(), throwable);
                    // Log stack trace for debugging
                    StringBuilder stackTrace = new StringBuilder("Stack trace:\n");
                    for (StackTraceElement element : throwable.getStackTrace()) {
                        stackTrace.append("\t").append(element.toString()).append("\n");
                    }
                    // Include cause chain
                    Throwable cause = throwable.getCause();
                    while (cause != null) {
                        stackTrace.append("Caused by: ").append(cause.getClass().getName())
                            .append(": ").append(cause.getMessage()).append("\n");
                        for (StackTraceElement element : cause.getStackTrace()) {
                            stackTrace.append("\t").append(element.toString()).append("\n");
                        }
                        cause = cause.getCause();
                    }
                    logger.error(stackTrace.toString());
                } catch (Throwable ignored) {
                    // Logging may be unavailable during shutdown/crash
                }
                try {
                    surveyLoader.hostLoadThrew(throwable);
                } finally {
                    if (previousHandler != null) {
                        previousHandler.uncaughtException(thread, throwable);
                    }
                }
                // NOTE: Do NOT call performShutdownCleanup() here!
                // Uncaught exceptions don't mean the application is terminating.
                // The JVM shutdown hook will handle cleanup when the app actually exits.
            });
            uncaughtHandlerInstalled = true;
            logger.debug("Default uncaught exception handler installed");
        } catch (Throwable t) {
            // Never fail application init due to handler installation
            logger.debug("Failed to install default uncaught exception handler");
        }
    }

    /**
     * Shows the editing or read-only status below the project actions.
     */
    private void setupProjectStatusMessage(boolean hasWriteAccess) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setupProjectStatusMessage(hasWriteAccess));
            return;
        }

        try {
            if (lockStatusBox == null) {
                return;
            }

            SVGPath icon = new SVGPath();
            icon.setContent(hasWriteAccess ? SpeleoDBConstants.ICONS.EDITING_LOCK_PATH : SpeleoDBConstants.ICONS.FORBIDDEN_PATH);
            icon.setAccessibleText(hasWriteAccess ? MESSAGES.EDITING_LOCK_DESCRIPTION : MESSAGES.PROJECT_READ_ONLY_ICON_DESCRIPTION);
            icon.getStyleClass().add("access-icon");
            VBox.setMargin(icon, new javafx.geometry.Insets(0, 0, DIMENSIONS.PROJECT_STATUS_ICON_MARGIN, 0));

            TextFlow textFlow = new TextFlow();
            textFlow.setMaxWidth(Double.MAX_VALUE);
            textFlow.setTextAlignment(TextAlignment.CENTER);

            Text text = new Text(
                hasWriteAccess ? MESSAGES.PROJECT_EDITING_STATUS : MESSAGES.PROJECT_READ_ONLY_STATUS
            );

            lockStatusBox.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("read-only"), !hasWriteAccess);
            text.getStyleClass().add("access-message");

            // Wrap text to container width minus padding
            text.wrappingWidthProperty().bind(lockStatusBox.widthProperty().subtract(DIMENSIONS.PROJECT_STATUS_TEXT_PADDING));

            // Add text to text flow
            textFlow.getChildren().setAll(text);
            // Add icon and text flow to lock status box
            lockStatusBox.getChildren().setAll(icon, textFlow);
        } catch (Exception e) {
            logger.debug("Could not display the project access status: " + e.getMessage());
        }
    }


    /**
     * Performs the actual shutdown cleanup in a thread-safe manner.
     * This method is called by the JVM shutdown hook and ensures cleanup only happens once.
     */
    public void performShutdownCleanup() {
        synchronized (shutdownLock) {
            if (shutdownInProgress) {
                logger.debug("Shutdown cleanup already in progress, skipping duplicate call");
                return;
            }
            shutdownInProgress = true;
        }

        logger.info("JVM shutdown hook executing - starting cleanup...");

        try {
            releasePendingOpenLock();
            // Release project lock if active
            if (hasActiveProjectLock()) {
                String projectName = getCurrentProjectName();
                logger.info("Releasing active project lock: " + projectName);

                try {
                    releaseCurrentProjectLock();
                    logger.info("Project lock released successfully during shutdown");
                } catch (IOException | InterruptedException | URISyntaxException e) {
                    logger.error("Error releasing project lock during shutdown: " + e.getMessage());
                    // Don't re-throw - we want shutdown to continue even if lock release fails
                }
            } else {
                logger.debug("No active project lock to release");
            }

            logger.info("Shutdown cleanup completed successfully");

        } catch (Exception e) {
            logger.error("Unexpected error during shutdown cleanup: " + e.getMessage(), e);
            // Continue with shutdown even if cleanup fails
        }
    }

    /**
     * Initializes the controller, setting up default UI states and preferences.
     *
     * @param location  the location of the FXML file.
     * @param resources additional resources, such as localized strings.
     */
    @Override
    public void initialize(URL location, ResourceBundle resources) {
        speleoDBService = new SpeleoDBService(this);

        // Connect this controller to the centralized logger for UI console integration
        logger.setUIController(this);

        // Initialize logging
        logger.debug("SpeleoDBController initializing");
        logger.info("Ariane version: " + SpeleoDBConstants.ARIANE_VERSION);

        // Create SDB projects directory if it doesn't exist
        createSDBProjectsDirectory();

        Platform.runLater(() -> {
            setupUI();
            setupProjectSearch();
            setupKeyboardShortcuts();
            setupVersionDisplay();
            setupShutdownHook();
            loadPreferences();

            // Initialize sorting button styles (default to sort by name)
            updateSortButtonStyles();

            // Pre-warm modal system for instant display
            SpeleoDBModals.preWarmModalSystem();

            // Schedule information popup
            scheduleInformationPopup();

            // Attempt automatic login if credentials are present (silent, no popups on failure)
            attemptAutomaticLogin();

            // Initialize tooltip system when scene is available and attach FX event logger
            if (speleoDBAnchorPane != null) {
                if (speleoDBAnchorPane.getScene() != null) {
                    SpeleoDBTooltips.initialize(speleoDBAnchorPane.getScene());
                    if (SpeleoDBConstants.DEBUG.ENABLE_FX_EVENT_LOGGER) {
                        attachGlobalEventLogger(speleoDBAnchorPane.getScene());
                    }
                }
                // Also attach when Scene becomes available later
                speleoDBAnchorPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
                    try {
                        if (newScene != null) {
                            SpeleoDBTooltips.initialize(newScene);
                            if (SpeleoDBConstants.DEBUG.ENABLE_FX_EVENT_LOGGER) {
                                attachGlobalEventLogger(newScene);
                            }
                        }
                    } catch (Exception e) {
                        logger.debug("Scene listener initialization error: " + e.getMessage());
                    }
                });
            }

            logger.debug("SpeleoDBController initialization complete");

            // Signal that FXML is fully initialized - background threads waiting on this can now proceed
            fxmlInitializedLatch.countDown();
        });
    }

    /**
     * Attempts an automatic login at startup if credentials are present (token or email+password).
     * This runs silently: failures only log and never show popups.
     * On success, switches to the Projects pane and loads the project list.
     */
    private void attemptAutomaticLogin() {
        try {
            // Credentials should already be in the UI from loadPreferences()
            String email = emailTextField.getText();
            String password = passwordPasswordField.getText();
            String oauthToken = oauthtokenPasswordField.getText();

            boolean hasToken = oauthToken != null && !oauthToken.trim().isEmpty();
            boolean hasEmailPassword = (email != null && !email.trim().isEmpty()) &&
                                       (password != null && !password.trim().isEmpty());

            if (!hasToken && !hasEmailPassword) {
                return; // No credentials available; skip silently
            }

            connectToSpeleoDB(true);
        } catch (Exception e) {
            // Silent: log only, no popups
            logger.error("Automatic login setup failed: " + getSafeErrorMessage(e));
        }
    }

    /**
     * Creates the log directory if it doesn't exist
     */
    private void createSDBProjectsDirectory() {
        try {
            java.nio.file.Path sdbProjects = java.nio.file.Paths.get(PATHS.SDB_PROJECT_DIR);
            if (!Files.exists(sdbProjects)) {
                Files.createDirectories(sdbProjects);
            }
        } catch (IOException e) {
            logger.error("Impossible to create SDB projects directory: " + e.getMessage());
            throw new RuntimeException(e);
        }
    }

    private void attachGlobalEventLogger(javafx.scene.Scene scene) {
        if (scene == null) return;
        if (eventLoggedScenes.contains(scene)) return;
        eventLoggedScenes.add(scene);
        // Capture all events (including MOUSE_MOVED, MOUSE_ENTERED/EXITED, TOUCH, SCROLL, KEY, ACTION)
        scene.addEventFilter(javafx.event.Event.ANY, evt -> {
            try {
                Object tgt = evt.getTarget();
                Object src = evt.getSource();
                String target = (tgt != null) ? tgt.getClass().getName() : "unknown";
                String source = (src != null) ? src.getClass().getName() : "unknown";
                String type = (evt.getEventType() != null) ? evt.getEventType().getName() : "unknown";
                String nodeId = (tgt instanceof javafx.scene.Node node) ? node.getId() : null;
                String text = null;
                switch (tgt) {
                    case null -> {}
                    case javafx.scene.control.Labeled labeled -> text = labeled.getText();
                    case javafx.scene.control.TextInputControl textInputControl -> text = textInputControl.getText();
                    default -> {}
                }

                // Try to capture tooltip and accessibility info
                String tooltip = null;
                String accText = null;
                String styleClasses = null;
                String path = null;
                if (tgt instanceof javafx.scene.Node n) {
                    if (tgt instanceof Control control) {
                        Tooltip tt = control.getTooltip();
                        if (tt != null) {
                            tooltip = tt.getText();
                        }
                    }
                    accText = n.getAccessibleText();
                    styleClasses = String.join(" ", n.getStyleClass());
                    path = describeNodePath(n);
                }

                StringBuilder sb = new StringBuilder();
                sb.append("FX EVENT: type=").append(type)
                  .append(", target=").append(target);
                String idLabel = (nodeId == null || nodeId.isEmpty()) ? "null" : nodeId;
                sb.append(", id=").append(idLabel);
                if (text != null && !text.isEmpty()) sb.append(", text=\"").append(text).append("\"");
                if (tooltip != null && !tooltip.isEmpty()) sb.append(", tooltip=\"").append(tooltip).append("\"");
                if (accText != null && !accText.isEmpty()) sb.append(", a11y=\"").append(accText).append("\"");
                if (styleClasses != null && !styleClasses.isEmpty()) sb.append(", classes=[").append(styleClasses).append("]");
                if (path != null && !path.isEmpty()) sb.append(", path=").append(path);
                sb.append(", source=").append(source);
                logger.info(sb.toString());
            } catch (Exception e) {
                logger.debug("FX event logging error: " + e.getMessage());
            }
        });

        // Also log when CENTER VIEW button is created or added later (post-layout)
        try {
            scene.getRoot().layoutBoundsProperty().addListener((obs, o, n) -> {
                try {
                    Button btn = findCenterViewButton();
                    if (btn != null) {
                        logger.info("SCAN: CENTER VIEW present in scene with id='" + btn.getId() + "'");
                    }
                } catch (Exception e) {
                    logger.debug("CENTER VIEW scan error: " + e.getMessage());
                }
            });
        } catch (Exception e) {
            logger.debug("Layout listener setup error: " + e.getMessage());
        }
    }

    private String describeNodePath(javafx.scene.Node node) {
        StringBuilder path = new StringBuilder();
        javafx.scene.Node current = node;
        int depth = 0;
        while (current != null && depth < 6) { // limit depth to avoid huge logs
            if (depth > 0) path.insert(0, " < ");
            String cls = current.getClass().getSimpleName();
            String id = current.getId();
            String classes = String.join(".", current.getStyleClass());
            String segment = cls + (id != null ? "#" + id : "") + (!classes.isEmpty() ? "." + classes : "");
            path.insert(0, segment);
            if (current instanceof javafx.scene.Parent) {
                current = ((javafx.scene.Parent) current).getParent();
            } else {
                break;
            }
            depth++;
        }
        return path.toString();
    }


    // ========================= UI EVENT FUNCTIONS ======================== //

    // ********************* Authentication Management ********************* //

    /**
     * Establishes a connection to SpeleoDB using the provided credentials.
     * Validates the OAuth token format before attempting connection.
     * Updates the UI state based on the connection result.
     */
    private void connectToSpeleoDB(boolean silent) {
        String email = emailTextField.getText();
        String password = passwordPasswordField.getText();
        String oauthToken = oauthtokenPasswordField.getText();
        String instanceUrl = instanceTextField.getText();

        // Validate credentials presence
        boolean hasOAuthToken = oauthToken != null && !oauthToken.trim().isEmpty();
        boolean hasEmailPassword = (email != null && !email.trim().isEmpty()) &&
                                   (password != null && !password.trim().isEmpty());

        if (!hasOAuthToken && !hasEmailPassword) {
            if (!silent) {
                SpeleoDBModals.showError(
                    "Invalid SpeleoDB Credentials",
                    """
                    Please provide authentication credentials to connect to SpeleoDB.

                    You must provide either:
                    • An OAuth Token (40-character hex string)
                    • Both Email and Password

                    Please fill in the required fields and try again.
                    """
                );
            }
            return;
        }

        // Validate OAuth token format if provided
        if (hasOAuthToken && !validateOAuthToken(oauthToken)) {
            if (!silent) {
                SpeleoDBModals.showError(
                    "Invalid OAuth Token",
                    """
                    OAuth token must be exactly 40 hexadecimal characters (0-9, a-f).

                    Please check your token format and try again.
                    """
                );
            } else {
                logger.error("Auth aborted: invalid OAuth token format");
            }
            return;
        }

        final String targetInstance = (instanceUrl != null && !instanceUrl.trim().isEmpty()) ? instanceUrl.trim() : PREFERENCES.DEFAULT_INSTANCE;

        logger.info("Connecting to " + targetInstance);

        parentPlugin.executorService.execute(() -> {
            setUILoadingState(LoadingState.CONNECTING);
            try {
                if (speleoDBService == null) {
                    speleoDBService = new SpeleoDBService(this);
                }
                speleoDBService.authenticate(email, password, oauthToken, targetInstance);
                logger.info("Connected successfully.");

                // Always save preferences on successful connection
                savePreferences();

                Platform.runLater(() -> {
                    projectsTab.setDisable(false);
                    navigation.getSelectionModel().select(projectsTab);
                    createNewProjectButton.setDisable(false);
                    refreshProjectsButton.setDisable(false);

                    // Update UI state for connected mode
                    connectionButton.setText(DIALOGS.BUTTON_DISCONNECT);
                    signupButton.setVisible(false);

                    // Disable connection form fields while connected
                    setConnectionFormEnabled(false);
                    listProjects(true);
                });

            } catch (Exception e) {
                String errorMessage = getNetworkErrorMessage(e, "Connection");
                logger.error("Connection failed: " + getSafeErrorMessage(e));

                if (!silent) {
                    Platform.runLater(() -> {
                        if (isServerOfflineError(e)) {
                            showErrorAnimation("Can't reach server");
                            SpeleoDBModals.showError("Server Offline", errorMessage);
                        } else if (isTimeoutError(e)) {
                            showErrorAnimation("Request timed out");
                            SpeleoDBModals.showError("Connection Timeout", errorMessage);
                        } else {
                            showErrorAnimation("Connection Failed: " + getSafeErrorMessage(e));
                        }
                    });
                }
                setUILoadingState(LoadingState.IDLE);
            }
        });
    }


    /**
     * Disconnects from SpeleoDB and updates the UI state.
     * Releases any active project lock before logout, then clears the current project,
     * updates button states, and hides project-related UI elements.
     */
    private void disconnectFromSpeleoDB() {
        String disconnectedInstance = speleoDBService != null ? speleoDBService.getSDBInstance() : "SpeleoDB";

        if (pendingOpenLock != null) {
            setUILoadingState(LoadingState.DISCONNECTING);
            parentPlugin.executorService.execute(() -> {
                boolean released = releasePendingOpenLock();
                Platform.runLater(() -> {
                    setUILoadingState(LoadingState.IDLE);
                    if (released) {
                        disconnectFromSpeleoDB();
                    }
                });
            });
            return;
        }
        // Release any active project lock BEFORE logout clears the auth token
        if (hasActiveProjectLock() && speleoDBService != null) {
            String projectName = getCurrentProjectName();
            logger.info("Releasing active project lock before disconnect: " + projectName);
            LockReleaseResult result = releaseProjectLock(currentProject, "disconnect");
            if (result.isReleased()) {
                logger.info("Project lock released successfully before disconnect");
            } else {
                logger.warn("Failed to release project lock before disconnect: " + result.getMessage());
            }
        }

        if (speleoDBService != null) {
            speleoDBService.logout();
        }

        currentProject = null;

        // Clear cached project list and UI
        cachedProjectList = null;
        projectButtons.clear();
        projectSearchField.clear();

        // Update UI state for disconnected mode
        connectionButton.setText(DIALOGS.BUTTON_CONNECT);
        signupButton.setVisible(true);

        showAccount();
        createNewProjectButton.setDisable(true);
        refreshProjectsButton.setDisable(true);

        // Re-enable connection form fields
        setConnectionFormEnabled(true);

        // Clear only password and OAuth token from preferences
        Preferences prefs = getPreferencesNode();
        prefs.remove(PREFERENCES.PREF_PASSWORD);
        prefs.remove(PREFERENCES.PREF_OAUTH_TOKEN);

        // Clear only password and OAuth token from UI (leave email and instance)
        passwordPasswordField.clear();
        oauthtokenPasswordField.clear();

        logger.info("Disconnected from " + disconnectedInstance + " and cleared password/OAuth token");
    }

    /**
     * Enables or disables the connection form fields.
     * When connected, fields are disabled to prevent changes during active session.
     * When disconnected, fields are enabled to allow user input.
     *
     * @param enabled true to enable the fields, false to disable them
     */
    private void setConnectionFormEnabled(boolean enabled) {
        emailTextField.setDisable(!enabled);
        passwordPasswordField.setDisable(!enabled);
        oauthtokenPasswordField.setDisable(!enabled);
        instanceTextField.setDisable(!enabled);
        resetButton.setDisable(!enabled);
    }

    /**
     * Sets the loading state for the entire UI, disabling/enabling all interactive elements.
     * This provides comprehensive visual feedback during loading operations.
     *
     * This method waits for FXML initialization to complete before accessing UI components,
     * preventing NullPointerExceptions when called from background threads before the
     * FXMLLoader has injected the @FXML fields.
     *
     * @param state the operation to display, or IDLE when it finishes
     */
    private void setUILoadingState(LoadingState state) {
        // Wait for FXML to be fully initialized before accessing UI components.
        // This is necessary because the singleton controller instance is created before
        // FXML loading, so background threads might try to access UI components before
        // they're injected by FXMLLoader.
        try {
            // Wait up to 10 seconds for FXML initialization - this should be more than enough
            if (!Platform.isFxApplicationThread() && !fxmlInitializedLatch.await(10, TimeUnit.SECONDS)) {
                logger.error("Timeout waiting for FXML initialization in setUILoadingState");
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Interrupted while waiting for FXML initialization: " + e.getMessage());
            return;
        }

        if (Platform.isFxApplicationThread()) {
            applyLoadingState(state);
        } else {
            Platform.runLater(() -> applyLoadingState(state));
        }
    }

    private void applyLoadingState(LoadingState state) {
        LoadingState displayed = uploadInProgress.get() ? LoadingState.UPLOADING : state;
        boolean busy = displayed != LoadingState.IDLE || replacementInProgress.get();
        // Project-related controls
        projectListView.setDisable(busy);
        createNewProjectButton.setDisable(busy);
        refreshProjectsButton.setDisable(busy);
        sortByNameButton.setDisable(busy);
        sortByDateButton.setDisable(busy);

        if (displayed != LoadingState.IDLE) {
            serverProgressIndicator.setAccessibleText(displayed.label);
        }
        serverProgressIndicator.setVisible(busy);

        setProjectActionsDisabled(busy || !hasActiveProjectLock() || !surveyLoader.canEdit(parentPlugin));

        if (connectionButton != null) {
            connectionButton.setDisable(busy);
        }
        // Connection controls (only if not authenticated)
        if (speleoDBService == null || !speleoDBService.isAuthenticated()) {
            setConnectionFormEnabled(!busy);
        }

        projectsTab.setDisable(busy || speleoDBService == null || !speleoDBService.isAuthenticated());
        surveyTab.setDisable(busy || !surveyAvailable);
    }

    /**
     * Performs the import: copy selected file into Ariane project path, load it first,
     * and only after a successful load proceed with upload (errors handled by uploadProjectWithMessage).
     */
    private void performImportUploadAndLoad(java.io.File selectedFile, String message) throws Exception {
        JsonObject project = currentProject;
        long generation = speleoDBService.sessionGeneration();
        CaveSurveyInterface original = parentPlugin.getSurvey();
        String projectId = project.getString(JSON_FIELDS.ID);
        Path target = TmlSurveyFile.destination(projectId, parentPlugin.getSurveyFile(), false);
        try (var input = Files.newInputStream(selectedFile.toPath())) {
            TmlSurveyFile.stage(input, target);
        }

        setUILoadingState(LoadingState.IMPORTING);

        loadSurveyAsync(target.toFile(),
            // Load succeeded — update UI, then proceed with upload
            () -> {
                Platform.runLater(() -> {
                    if (generation != speleoDBService.sessionGeneration() || !Objects.equals(project, currentProject)
                            || !target.toFile().equals(parentPlugin.getSurveyFile())) {
                        finishReplacement();
                        return;
                    }
                    String projectName = project.getString(JSON_FIELDS.NAME);
                    logger.info("Import loaded successfully: " + projectName);
                    speleoDBService.beginProjectEditing(project);

                    checkAndUpdateSpeleoDBId(project);
                    listProjects();

                    scheduleRedrawAfterMillis(TIMINGS.REDRAW_DELAY_MILLIS, true);
                    finishReplacement();

                    uploadProjectWithMessage(message);
                });
            },
            // Load failed — show error and stop
            (Exception e) -> {
                logger.error("Failed to load imported file: " + getSafeErrorMessage(e));
                Platform.runLater(() -> {
                    showSurveyFailure(e, DIALOGS.TITLE_IMPORT_ERROR, false);
                    finishReplacement();
                });
            }, () -> projectContextValid(project, generation, original)
        );
    }

    /**
     * Resets the connection form to default values.
     * Clears email, password, and OAuth token fields, and resets instance to default.
     * Only available when not connected to prevent accidental data loss.
     */
    @FXML
    public void onResetConnectionForm(ActionEvent actionEvent) {
        // Only allow reset when not connected
        if (speleoDBService != null && speleoDBService.isAuthenticated()) {
            showErrorAnimation("Cannot reset form while connected");
            return;
        }

        // Show confirmation dialog
        boolean confirmed = SpeleoDBModals.showConfirmation(
            "Reset Connection Form",
            "This will clear all connection form fields and reset the instance to default.\n\nAre you sure you want to continue?",
            "Reset",
            "Cancel"
        );

        if (confirmed) {
            // Reset all form fields
            emailTextField.setText("");
            passwordPasswordField.setText("");
            oauthtokenPasswordField.setText("");
            instanceTextField.setText(PREFERENCES.DEFAULT_INSTANCE);

            // Clear all saved preferences when resetting form
            Preferences prefs = getPreferencesNode();
            prefs.remove(PREFERENCES.PREF_INSTANCE);
            prefs.remove(PREFERENCES.PREF_EMAIL);
            prefs.remove(PREFERENCES.PREF_PASSWORD);
            prefs.remove(PREFERENCES.PREF_OAUTH_TOKEN);

            logger.info("Connection form reset to defaults and cleared all preferences");
            showSuccessAnimation("Form reset successfully");
        }
    }

    /**
     * Handles the connection/disconnection to/from SpeleoDB.
     * Toggles between connecting and disconnecting states based on current authentication status.
     */
    @FXML
    public void onHandleAuthentication(ActionEvent actionEvent) throws URISyntaxException, IOException, InterruptedException {
        if (replacementInProgress.get() || uploadInProgress.get() || surveyLoader.awaitingHost()) {
            showErrorAnimation(SpeleoDBConstants.TML.BUSY);
            return;
        }
        if (speleoDBService.isAuthenticated()) {
            disconnectFromSpeleoDB();
        } else {
            connectToSpeleoDB(false);
        }
    }


    // ************************* Project Management ************************ //

    // -------------------------- Project Creation ------------------------- //
    // Note: Once a project is created:
    //   - immediately acquire mutex
    //   - create an empty TML in Ariane, wait on "first save" to do first commit.

    // -------------------------- Project Listing -------------------------- //

    void setupProjectSearch() {
        projectButtons.clear();
        FilteredList<Button> matches = new FilteredList<>(projectButtons);
        projectListView.setItems(matches);
        projectCountLabel.textProperty().bind(Bindings.createStringBinding(() -> matches.size() == 1
                ? MESSAGES.SINGLE_PROJECT : MESSAGES.PROJECT_COUNT.formatted(matches.size()), matches));
        Label emptyMessage = new Label(MESSAGES.NO_PROJECTS);
        projectListView.setPlaceholder(emptyMessage);
        clearProjectSearchButton.visibleProperty().bind(projectSearchField.textProperty().isNotEmpty());
        clearProjectSearchButton.managedProperty().bind(clearProjectSearchButton.visibleProperty());
        clearProjectSearchButton.setOnAction(event -> {
            projectSearchField.clear();
            projectSearchField.requestFocus();
        });
        projectSearchField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && !projectSearchField.getText().isEmpty()) {
                projectSearchField.clear();
                event.consume();
            } else if (event.getCode() == KeyCode.DOWN && !projectListView.isDisabled() && !matches.isEmpty()) {
                projectListView.requestFocus();
                projectListView.getSelectionModel().selectFirst();
                projectListView.scrollTo(0);
                event.consume();
            }
        });
        projectListView.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && event.getTarget() == projectListView && !projectListView.isDisabled()) {
                Button selected = projectListView.getSelectionModel().getSelectedItem();
                if (selected != null && !selected.isDisabled()) {
                    event.consume();
                    selected.fire();
                }
            }
        });
        projectSearchField.textProperty().addListener((observable, previous, text) -> {
            ProjectSearchKey query = ProjectSearchKey.from(text);
            emptyMessage.setText(query.compact().isEmpty() ? MESSAGES.NO_PROJECTS : MESSAGES.NO_MATCHING_PROJECTS);
            matches.setPredicate(query.compact().isEmpty() ? null
                    : button -> ((ProjectSearchKey) button.getProperties().get(PROJECT_SEARCH_KEY)).matches(query));
        });
    }

    /**
     * Creates a Button to represent a SpeleoDB project with specific actions.
     *
     * @param card        A VBox containing project details for display.
     * @param projectItem A JsonObject representing the project metadata.
     * @return A Button configured with the given card and actions.
     */
    private Button createProjectButton(VBox card, JsonObject projectItem) {
        // Initialize the button and set its graphic to the provided card.
        Button button = new Button();
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        Label chevron = new Label(MESSAGES.PROJECT_CHEVRON);
        chevron.getStyleClass().add("project-chevron");
        HBox row = new HBox(card, chevron);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox.setHgrow(card, Priority.ALWAYS);
        row.setMaxWidth(Double.MAX_VALUE);
        button.setGraphic(row);
        button.getStyleClass().add("project-row");
        button.setAccessibleText(projectItem.getString(JSON_FIELDS.NAME));

        // Make the button scale with the ListView width
        button.setMaxWidth(Double.MAX_VALUE);
        button.prefWidthProperty().bind(projectListView.widthProperty().subtract(20)); // 20px for scrollbar/padding

        // Define the action handler for button clicks.
        button.setOnAction(event -> selectProject(projectItem));

        // Normalize once per card so typing only scans cached search keys.
        button.getProperties().put(PROJECT_SEARCH_KEY, ProjectSearchKey.from(projectItem.getString(JSON_FIELDS.NAME)));
        button.setUserData(projectItem);
        return button;
    }

    /**
     * Creates a UI card for a project.
     *
     * @param projectItem A JsonObject containing project metadata.
     * @return A VBox representing the project card.
     */
    private VBox createProjectCard(JsonObject projectItem) {
        VBox card = new VBox();

        Label title = new Label(projectItem.getString(JSON_FIELDS.NAME));
        title.getStyleClass().add("project-name");
        title.setWrapText(true);
        String permission = projectItem.getString(JSON_FIELDS.PERMISSION).replace('_', ' ').toLowerCase(Locale.ROOT);
        if (!permission.isEmpty()) {
            permission = Character.toUpperCase(permission.charAt(0)) + permission.substring(1);
        }
        JsonObject lock = projectItem.isNull(JSON_FIELDS.ACTIVE_MUTEX) ? null : projectItem.getJsonObject(JSON_FIELDS.ACTIVE_MUTEX);
        String status = lock == null ? MESSAGES.UNLOCKED : MESSAGES.LOCKED_BY + lock.getString(JSON_FIELDS.USER);
        Label metadata = new Label(MESSAGES.PROJECT_ACCESS_STATUS.formatted(permission, status));
        metadata.setWrapText(true);
        metadata.getStyleClass().add("project-metadata");
        card.getChildren().addAll(title, metadata);
        if (lock != null) {
            for (String field : List.of(JSON_FIELDS.CREATION_DATE, JSON_FIELDS.MODIFIED_DATE)) {
                String timestamp = lock.getString(field);
                LocalDateTime time = LocalDateTime.parse(timestamp, DateTimeFormatter.ISO_DATE_TIME);
                String prefix = field.equals(JSON_FIELDS.CREATION_DATE) ? MESSAGES.LOCK_CREATED : MESSAGES.LOCK_UPDATED;
                Label detail = new Label(prefix + time.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)));
                detail.getStyleClass().add("project-metadata");
                detail.setWrapText(true);
                card.getChildren().add(detail);
            }
        }

        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private void rebuildProjectListFromCache() {
        if (cachedProjectList != null) {
            displayProjects(cachedProjectList);
        }
    }

    void displayProjects(JsonArray projectList) {
        List<JsonObject> projects = new ArrayList<>(projectList.getValuesAs(JsonObject.class));

        // Sort projects based on current sort mode
        if (currentSortMode == SortMode.BY_NAME) {
            projects.sort(Comparator.comparing(project ->
                project.getString(JSON_FIELDS.NAME, "").toLowerCase(Locale.ROOT)));
            logger.debug("Projects sorted by name (A-Z)");
        } else { // BY_DATE
            projects.sort(Comparator.comparing((JsonObject project) ->
                project.getString("modified_date", "")).reversed()); // Most recent first
            logger.debug("Projects sorted by modified_date (newest first)");
        }

        // Create UI elements for sorted projects
        List<Button> buttons = new ArrayList<>(projects.size());
        for (JsonObject projectItem : projects) {
            VBox card = createProjectCard(projectItem);
            Button button = createProjectButton(card, projectItem);
            buttons.add(button);
        }
        for (Button button : projectButtons) {
            button.prefWidthProperty().unbind();
        }
        projectButtons.setAll(buttons);

        // Update button styles to reflect current sort mode
        updateSortButtonStyles();

        logger.debug("Project list rebuilt with " + projects.size() + " projects");
    }

    private void listProjects(boolean foregroundRefresh) {
        long request = ++latestListingRequest;
        SpeleoDBService service = speleoDBService;
        long generation = service.sessionGeneration();
        if (foregroundRefresh) {
            foregroundListingRequest = request;
            setUILoadingState(LoadingState.REFRESHING);
        }
        logger.info("Listing Projects on " + service.getSDBInstance());

        parentPlugin.executorService.execute(() -> {
            try {
                JsonArray projects = service.listProjects();
                Platform.runLater(() -> finishProjectListing(service, generation, request, projects, null));
            } catch (Exception e) {
                Platform.runLater(() -> finishProjectListing(service, generation, request, null, e));
            }
        });
    }

    private void finishProjectListing(SpeleoDBService service, long generation, long request,
            JsonArray projects, Exception failure) {
        if (service != speleoDBService || generation != service.sessionGeneration()) {
            return;
        }
        if (request == foregroundListingRequest) {
            setUILoadingState(LoadingState.IDLE);
        }
        if (request != latestListingRequest) {
            return;
        }
        if (failure == null) {
            cachedProjectList = projects;
            rebuildProjectListFromCache();
            logger.info("Project listing successful on " + service.getSDBInstance());
            return;
        }
        String errorMessage = getNetworkErrorMessage(failure, "Project listing");
        logger.error("Failed to list projects: " + getSafeErrorMessage(failure));
        if (isServerOfflineError(failure)) {
            showErrorAnimation("Can't reach server");
            SpeleoDBModals.showError("Server Offline", errorMessage);
        } else if (isTimeoutError(failure)) {
            showErrorAnimation("Request timed out");
            SpeleoDBModals.showError("Request Timeout", errorMessage);
        } else {
            showErrorAnimation("Failed to Load Projects");
        }
    }

    private void listProjects() {
        listProjects(false);
    }

    /**
     * Handles the refresh projects button click event.
     * Refreshes the project listing with visual feedback to the user.
     */
    @FXML
    public void onRefreshProjects(ActionEvent actionEvent) {
        if (!speleoDBService.isAuthenticated()) {
            logger.info("Cannot refresh projects: Not authenticated");
            return;
        }

        logger.info("User requested project list refresh");

        listProjects(true);
    }

    /**
     * Handles the sort by name button click event.
     * Uses the shared rebuildProjectListFromCache method.
     */
    @FXML
    public void onSortByName(ActionEvent actionEvent) {
        if (!speleoDBService.isAuthenticated()) {
            logger.info("Cannot sort projects: Not authenticated");
            return;
        }

        logger.info("User requested sort by name");
        currentSortMode = SortMode.BY_NAME;
        rebuildProjectListFromCache();
    }

    /**
     * Handles the sort by date button click event.
     * Uses the shared rebuildProjectListFromCache method.
     */
    @FXML
    public void onSortByDate(ActionEvent actionEvent) {
        if (!speleoDBService.isAuthenticated()) {
            logger.info("Cannot sort projects: Not authenticated");
            return;
        }

        logger.info("User requested sort by date");
        currentSortMode = SortMode.BY_DATE;
        rebuildProjectListFromCache();
    }

    /**
     * Updates the visual style of sorting buttons based on current sort mode
     */
    private void updateSortButtonStyles() {
        var active = javafx.css.PseudoClass.getPseudoClass("active");
        sortByNameButton.pseudoClassStateChanged(active, currentSortMode == SortMode.BY_NAME);
        sortByDateButton.pseudoClassStateChanged(active, currentSortMode == SortMode.BY_DATE);
    }

    /**
     * Handles the create new project button click event.
     * Shows a dialog to collect project information.
     */
    @FXML
    public void onCreateNewProject(ActionEvent actionEvent) {
        if (!speleoDBService.isAuthenticated()) {
            logger.info("Cannot create new project: Not authenticated");
            return;
        }

        if (!ensureCurrentSurveySaved()) {
            return;
        }

        // Show the new project dialog
        NewProjectDialog dialog = new NewProjectDialog();
        var result = dialog.showAndWait();

        if (result.isPresent() && ensureCurrentSurveySaved()) {
            NewProjectDialog.ProjectData projectData = result.get();
            logger.info("Creating new project: " + projectData.getName());

            setUILoadingState(LoadingState.CREATING);

            parentPlugin.executorService.execute(() -> {
                boolean selectionScheduled = false;
                try {
                    // Create the project via API
                    JsonObject createdProject = speleoDBService.createProject(
                        projectData.getName(),
                        projectData.getDescription(),
                        projectData.getCountryCode(),
                        projectData.getLatitude(),
                        projectData.getLongitude()
                    );

                    logger.info("Project '" + projectData.getName() + "' created successfully!");
                    logger.info("Project ID: " + createdProject.getString("id"));

                    // Creation uses the same switch, lock, and download path as a project card.
                    Platform.runLater(() -> selectProject(createdProject));
                    selectionScheduled = true;

                } catch (Exception e) {
                    String errorMessage = getNetworkErrorMessage(e, "Project creation");
                    logger.error("Failed to create project: " + e.getMessage());

                    Platform.runLater(() -> {
                        if (isServerOfflineError(e)) {
                            showErrorAnimation("Can't reach server");
                            SpeleoDBModals.showError("Server Offline", errorMessage);
                        } else if (isTimeoutError(e)) {
                            showErrorAnimation("Request timed out");
                            SpeleoDBModals.showError("Creation Timeout", errorMessage);
                        } else {
                            showErrorAnimation("Project Creation Failed");
                        }
                    });

                } finally {
                    // Once selection starts, its completion callbacks own the busy state.
                    if (!selectionScheduled) {
                        setUILoadingState(LoadingState.IDLE);
                    }
                }
            });
        } else {
            logger.info("New project creation cancelled");
        }
    }

    /** Blocks replacement of a survey until the host reports that it has been saved. */
    private boolean ensureCurrentSurveySaved() {
        if (parentPlugin.getDirtyProperty().get()) {
            SpeleoDBModals.showWarning(DIALOGS.TITLE_UNSAVED_CHANGES, MESSAGES.UNSAVED_PROJECT_CHANGES);
            return false;
        }
        return true;
    }

    // -------------------------- Project Opening -------------------------- //

    private void openProject(JsonObject project) {
        parentPlugin.executorService.execute(() -> {
            try {
                lockAndDownloadProject(project);
            } catch (RuntimeException e) {
                finishFailedOpen(project);
                logger.error("Could not open project", e);
                Platform.runLater(() -> {
                    setUILoadingState(LoadingState.IDLE);
                    showSurveyFailure(e, DIALOGS.TITLE_PROJECT_OPEN_ERROR, false);
                });
            }
        });
    }

    private void lockAndDownloadProject(JsonObject project) {
        String projectName = project.getString(JSON_FIELDS.NAME);
        AccessLevel permission = AccessLevel.fromString(project.getString(JSON_FIELDS.PERMISSION, AccessLevel.READ_ONLY.name()));
        JsonObject active = currentProject;
        boolean sameProject = active != null && active.getString(JSON_FIELDS.ID).equals(project.getString(JSON_FIELDS.ID));
        boolean hasWriteAccess = canAcquireLock(permission) && acquireProjectLockWithUI(project, "project opening", true);

        if (hasWriteAccess) {
            if (!sameProject) {
                pendingOpenLock = project;
            }
            Platform.runLater(() -> showSuccessAnimation("Opening (write-mode)"));
        } else {
            if (sameProject) {
                // This permission/lock result supersedes the old write context even if the download fails.
                currentProject = null;
            }
            Platform.runLater(() -> {
                if (sameProject) {
                    showProjectActions(project, false);
                }
                if (canAcquireLock(permission)) {
                    showErrorAnimation("Lock not available - opening read-only");
                    showLockFailurePopup(project);
                } else {
                    showSuccessAnimation("Opening (read-only)");
                    showReadOnlyPermissionPopup(project);
                }
            });
        }
        logger.info("Opening project: " + projectName + " (Permission: " + permission + ")");
        downloadAndLoadProject(project, hasWriteAccess);
    }

    /**
     * Checks if a project access level allows locking (ADMIN or READ_AND_WRITE).
     *
     * @param accessLevel the access level to check
     * @return true if the access level allows locking, false otherwise
     */
    private boolean canAcquireLock(AccessLevel accessLevel) {
        return (accessLevel == AccessLevel.ADMIN) || (accessLevel == AccessLevel.READ_AND_WRITE);
    }

    /**
     * Shows a popup informing the user that the project was opened in read-only mode
     * due to insufficient permissions, and how to get write access.
     *
     * @param project the project that was opened in read-only mode
     */
    private void showReadOnlyPermissionPopup(JsonObject project) {
        String projectName = project.getString("name");
        String title = "Read-Only Access";
        String message = "Project \"" + projectName + "\" was opened in READ-ONLY mode.\n\n" +
                       "You do not have permission to modify this project.\n\n" +
                       "To get write access, please contact the project administrator.";

        // Use optimized lock failure modal - handles Platform.runLater internally and has wider layout
        SpeleoDBModals.showLockFailure(title, message);
    }

    /**
     * Shows a popup informing the user that the project was opened in read-only mode
     * because the lock is owned by someone else, and how to get write access.
     *
     * @param project the project that was opened in read-only mode
     */
    private void showLockFailurePopup(JsonObject project) {
        String projectName = project.getString("name");
        String title = "Read-Only Access";
        String message;

        // Check if the project has lock information
        JsonValue mutex = project.get("active_mutex");

        if (mutex != null && mutex.getValueType() != JsonValue.ValueType.NULL) {
            JsonObject mutexObj = mutex.asJsonObject();
            String lockOwner = mutexObj.getString("user", "unknown user");
            String lockDate = mutexObj.getString("creation_date", "unknown time");

            message = "Project \"" + projectName + "\" was opened in READ-ONLY mode.\n\n" +
                     "The project is currently locked by: " + lockOwner + "\n" +
                     "Lock acquired: " + formatLockDate(lockDate) + "\n\n" +
                     "To modify this project, please contact `" + lockOwner + "` to release the lock.";
        } else {
            // Generic lock failure message
            message = "Project \"" + projectName + "\" was opened in READ-ONLY mode.\n\n" +
                     "Unable to acquire project lock at this time.\n\n" +
                     "Please try again later or contact the project administrator.";
        }

        // Use optimized lock failure modal - handles Platform.runLater internally and has wider layout
        SpeleoDBModals.showLockFailure(title, message);
    }

    /**
     * Formats a lock date string for display in user messages.
     *
     * @param lockDate the raw lock date string from the server
     * @return a formatted date string for display
     */
    private String formatLockDate(String lockDate) {
        try {
            // Parse and format the lock date for better readability
            String dateStr = lockDate.substring(0, lockDate.lastIndexOf('.'));
            LocalDateTime lockDateTime = LocalDateTime.parse(dateStr);
            return lockDateTime.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM));
        } catch (Exception e) {
            // Return original string if parsing fails
            return lockDate;
        }
    }

    private void loadProject(JsonObject project, Path tmlFilepath, String projectName, boolean hasWriteAccess) {
        loadProject(project, tmlFilepath, projectName, hasWriteAccess, () -> {
            // The host editor can still receive edits while the download is in flight.
            if (!ensureCurrentSurveySaved()) {
                throw new IllegalStateException(MESSAGES.UNSAVED_PROJECT_CHANGES);
            }
            return true;
        }, () -> {
            if (hasWriteAccess) {
                speleoDBService.beginProjectEditing(project);
            }
            showProjectActions(project, hasWriteAccess);
            pendingOpenLock = null;
            replacementInProgress.set(false);
        }, () -> finishFailedOpen(project));
    }

    private void loadProject(JsonObject project, Path tmlFilepath, String projectName, boolean hasWriteAccess,
            BooleanSupplier contextValid, Runnable onLoaded, Runnable onFailure) {
        if (Files.exists(tmlFilepath)) {
            // Load the project asynchronously to keep UI responsive
            String loadingMessage = hasWriteAccess ? "Loading project file ..." : "Loading read-only project file...";
            logger.info(loadingMessage);

            // Load survey asynchronously in background without blocking UI
            loadSurveyAsync(tmlFilepath.toFile(),
                // Success callback
                () -> {
                    Platform.runLater(() -> {
                        String successMessage = hasWriteAccess ?
                            "Project loaded successfully: " + projectName :
                            "Read-only project loaded successfully: " + projectName;
                        logger.info(successMessage);
                        onLoaded.run();

                        // Update UI first, then do background tasks
                        setUILoadingState(LoadingState.IDLE);

                        checkAndUpdateSpeleoDBId(project);
                        listProjects();

                        scheduleRedrawAfterMillis(SpeleoDBConstants.TIMINGS.REDRAW_DELAY_MILLIS, true);
                    });
                },
                // Error callback
                (Exception e) -> {
                    onFailure.run();
                    String errorMessage = hasWriteAccess ?
                        "Failed to load project: " + getSafeErrorMessage(e) :
                        "Failed to load read-only project: " + getSafeErrorMessage(e);
                    logger.error(errorMessage);
                    Platform.runLater(() -> {
                        showSurveyFailure(e, DIALOGS.TITLE_PROJECT_OPEN_ERROR, false);
                        setUILoadingState(LoadingState.IDLE);
                    });
                }, contextValid);
        } else {
            logger.info("Downloaded file not found: " + tmlFilepath);
            parentPlugin.executorService.execute(() -> {
                onFailure.run();
                Platform.runLater(() -> {
                    SpeleoDBModals.showSurveyError(DIALOGS.TITLE_PROJECT_OPEN_ERROR, MESSAGES.DOWNLOAD_FAILED);
                    setUILoadingState(LoadingState.IDLE);
                });
            });
        }
    }

    private void showSurveyFailure(Exception error, String operationTitle, boolean downloaded) {
        String detail = getSafeErrorMessage(error);
        String title;
        if (error instanceof TmlSurveyFile.InvalidSurvey) {
            title = DIALOGS.TITLE_ARIANE_SURVEY_ERROR;
            if (downloaded) {
                detail = DIALOGS.DOWNLOAD_COMPLETED + "\n\n" + detail;
            }
        } else if (error instanceof ArianeSurveyLoader.HostFailure) {
            title = DIALOGS.TITLE_ARIANE_LOAD_ERROR;
        } else {
            // The unsaved-changes guard already displayed its own modal.
            if (!MESSAGES.UNSAVED_PROJECT_CHANGES.equals(detail)) {
                SpeleoDBModals.showSurveyError(operationTitle, detail);
            }
            return;
        }
        SpeleoDBModals.showSurveyError(title, detail + "\n\n" + DIALOGS.ARIANE_SURVEY_SUPPORT);
    }

    private void loadSurveyAsync(File surveyFile, Runnable onSuccess, java.util.function.Consumer<Exception> onError,
            BooleanSupplier contextValid) {
        parentPlugin.executorService.execute(() -> {
            try {
                surveyLoader.load(parentPlugin, surveyFile, contextValid);
            } catch (Exception e) {
                logger.error("Survey load failed for " + surveyFile.getName(), e);
                onError.accept(e);
                return;
            }
            onSuccess.run();
        });
    }

    /** Selects the loaded project while keeping lock ownership separate from read-only display. */
    private void showProjectActions(JsonObject project, boolean hasWriteAccess) {
        currentProject = hasWriteAccess ? project : null;
        uploadMessageArea.clear();
        surveyAvailable = true;
        surveyName.setText(project.getString(JSON_FIELDS.NAME));
        surveyTab.setDisable(serverProgressIndicator.isVisible());
        navigation.getSelectionModel().select(surveyTab);
        setProjectActionsDisabled(!hasWriteAccess);
        setupProjectStatusMessage(hasWriteAccess);
    }

    private void setProjectActionsDisabled(boolean disabled) {
        uploadButton.setDisable(disabled);
        uploadMessageArea.setDisable(disabled);
        if (importFromDiskButton != null) {
            importFromDiskButton.setDisable(disabled);
        }
        if (reloadProjectButton != null) {
            reloadProjectButton.setDisable(disabled);
        }
    }

    private void finishReplacement() {
        replacementInProgress.set(false);
        setUILoadingState(LoadingState.IDLE);
    }

    private void finishFailedOpen(JsonObject project) {
        try {
            if (Objects.equals(pendingOpenLock, project)) {
                releasePendingOpenLock();
            }
        } finally {
            replacementInProgress.set(false);
        }
    }

    private synchronized boolean releasePendingOpenLock() {
        if (pendingOpenLock == null) {
            return true;
        }
        LockReleaseResult release = releaseProjectLock(pendingOpenLock, "incomplete project open");
        if (release.isReleased()) {
            pendingOpenLock = null;
            return true;
        }
        logger.error(release.getMessage());
        Platform.runLater(() -> showErrorAnimation(release.getMessage()));
        return false;
    }

    /**
     * Downloads and loads a project with unified logic for both read-only and writable projects.
     *
     * @param project the project to download and load
     * @param hasWriteAccess whether the user has write access (lock acquired) or read-only access
     */
    private void downloadAndLoadProject(JsonObject project, boolean hasWriteAccess) {
        String projectName = project.getString("name");

        try {
            // Download project
            logger.info("Downloading project: " + projectName);
            Path tmlFilepath = speleoDBService.downloadProject(project, parentPlugin.getSurveyFile(),
                    !surveyLoader.canEdit(parentPlugin));

            Platform.runLater(() -> {
                try {
                    loadProject(project, tmlFilepath, projectName, hasWriteAccess);
                } catch (RuntimeException failure) {
                    logger.error("Could not schedule project load", failure);
                    // Keep any acquired mutex tracked for release on the next switch or shutdown.
                    showSurveyFailure(failure, DIALOGS.TITLE_PROJECT_OPEN_ERROR, false);
                    finishReplacement();
                }
            });

        } catch (IOException | InterruptedException | URISyntaxException | RuntimeException e) {
            finishFailedOpen(project);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            Platform.runLater(() -> {
                String errorMessage = e instanceof TmlSurveyFile.InvalidSurvey ? getSafeErrorMessage(e)
                        : "Failed to download project: " + getSafeErrorMessage(e);
                logger.error(errorMessage);
                showSurveyFailure(e, DIALOGS.TITLE_DOWNLOAD_ERROR, true);
                setUILoadingState(LoadingState.IDLE);
            });
        }
    }

    /**
     * Selects an existing or newly created project through the shared switch path.
     * Must run on the FX thread so unsaved changes are checked before releasing a lock.
     *
     * @param projectItem The JsonObject containing project metadata.
     */
    private void selectProject(JsonObject projectItem) {
        if (surveyLoader.awaitingHost()) {
            showErrorAnimation(SpeleoDBConstants.TML.BUSY);
            return;
        }
        if (!ensureCurrentSurveySaved()) {
            setUILoadingState(LoadingState.IDLE);
            return;
        }
        if (uploadInProgress.get() || !replacementInProgress.compareAndSet(false, true)) {
            return;
        }
        setUILoadingState(LoadingState.LOADING);

        parentPlugin.executorService.execute(() -> {

            try {
                if (!releasePendingOpenLock()) {
                    finishReplacement();
                    return;
                }
                final String selectedProjectName = projectItem.getString("name");
                final String selectedProjectId = projectItem.getString("id");

                logger.info("Selected project: " + selectedProjectName);

                // Check if user is trying to switch to a different project while having an active lock
                if (hasActiveProjectLock()) {
                    String currentProjectId = currentProject.getString("id");

                    // If clicking on the same project, proceed normally
                    if (!currentProjectId.equals(selectedProjectId)) {
                        // Different project selected - always release current lock first (no modal)
                        logger.debug("Switching project. Releasing lock on: " + getCurrentProjectName());

                        // Use centralized lock release with UI integration
                        LockReleaseResult result = releaseProjectLockWithUI(currentProject, "project switch");

                        if (result.isReleased()) {
                            logger.debug("Lock released successfully. Proceeding with new project selection: " + selectedProjectName);
                        } else {
                            logger.error("Failed to release current lock: " + result.getError());
                            finishReplacement();
                            return;
                        }
                    }
                }

                logger.debug("Proceeding with project selection: " + selectedProjectName);
                openProject(projectItem);

            } catch (InterruptedException | RuntimeException e) {
                finishReplacement();
                logger.error("Could not select project", e);
                Platform.runLater(() -> showSurveyFailure(e, DIALOGS.TITLE_PROJECT_OPEN_ERROR, false));
            }
        });
    }

    // --------------------- Project Saving and Upload --------------------- //

    /**
     * Shared method to upload a project with a given commit message.
     *
     * @param commitMessage the commit message for the upload
     */
    private void uploadProjectWithMessage(String commitMessage) {
        JsonObject project = currentProject;
        if (project == null || replacementInProgress.get() || !surveyLoader.canEdit(parentPlugin)) {
            return;
        }
        if (!uploadInProgress.compareAndSet(false, true)) {
            logger.info(UPLOAD.ALREADY_RUNNING);
            return;
        }
        String instance;
        try {
            instance = speleoDBService.getSDBInstance();
            setUILoadingState(LoadingState.UPLOADING);
            long generation = speleoDBService.sessionGeneration();
            CaveSurveyInterface survey = parentPlugin.getSurvey();
            File originalSource = parentPlugin.getSurveyFile();
            parentPlugin.executorService.execute(() ->
                    runUpload(commitMessage, project, instance, generation, survey, originalSource));
        } catch (Exception e) {
            finishUpload();
            logger.warn(UPLOAD.SAVE_FAILED + e.getClass().getSimpleName());
            Platform.runLater(() -> SpeleoDBModals.showError(DIALOGS.TITLE_PROJECT_NOT_SAVED,
                    getSafeErrorMessage(e)));
        }
    }

    private void finishUpload() {
        uploadInProgress.set(false);
        Platform.runLater(() -> setUILoadingState(LoadingState.IDLE));
    }

    // A replacement survey must invalidate the upload even if it compares equal.
    @SuppressWarnings("ReferenceEquality")
    private boolean projectContextValid(JsonObject project, long generation, CaveSurveyInterface survey) {
        return surveyLoader.canEdit(parentPlugin) && !shutdownInProgress && generation == speleoDBService.sessionGeneration()
                && Objects.equals(currentProject, project) && parentPlugin.getSurvey() == survey;
    }

    private void runUpload(String commitMessage, JsonObject project, String instance, long generation,
            CaveSurveyInterface survey, File originalSource) {
        CompletableFuture<Void> saveRequest = null;
        try {
            if (!projectContextValid(project, generation, survey)
                    || !Objects.equals(parentPlugin.getSurveyFile(), originalSource)
                    || !instance.equals(speleoDBService.getSDBInstance())) {
                throw new IllegalStateException(UPLOAD.SESSION_CHANGED);
            }
            saveRequest = parentPlugin.requestSurveySave(() -> projectContextValid(project, generation, survey)
                    && Objects.equals(parentPlugin.getSurveyFile(), originalSource));
            saveRequest.get(TIMINGS.FILE_STABILITY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
            if (!projectContextValid(project, generation, survey)) {
                throw new IllegalStateException(UPLOAD.SESSION_CHANGED);
            }
            // A Save As dispatched for the same survey may have supplied a new path.
            File source = parentPlugin.getSurveyFile();
            speleoDBService.uploadProject(commitMessage, project, source == null ? null : source.toPath(),
                    () -> projectContextValid(project, generation, survey)
                            && Objects.equals(parentPlugin.getSurveyFile(), source));
            logger.info("Upload successful.");
            Platform.runLater(() -> {
                if (Objects.equals(currentProject, project)) {
                    uploadMessageArea.clear();
                    showSuccessCelebrationDialog(() -> {});
                }
            });
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            String errorMessage = getNetworkErrorMessage(e, "Upload");
            String guidance = buildUploadFailureGuidance();
            String uploadUrl = buildUploadUrl(instance, project.getString(JSON_FIELDS.ID));
            logger.info("Upload failed: " + getSafeErrorMessage(e));

            Platform.runLater(() -> {
                if (e instanceof NotModifiedException) {
                    showErrorAnimation("Not saved");
                    SpeleoDBModals.showError(
                        DIALOGS.TITLE_PROJECT_NOT_SAVED,
                        MESSAGES.PROJECT_NOT_MODIFIED_WITH_HINT
                    );
                    SpeleoDBTooltips.showError(MESSAGES.PROJECT_UPLOAD_NOT_MODIFIED);
                } else if (e instanceof SpeleoDBService.UploadAccessException) {
                    showErrorAnimation("Upload Failed");
                    SpeleoDBModals.showError("Upload Failed", getSafeErrorMessage(e));
                } else if (uploadUrl != null) {
                    String msg;
                    String animText;
                    if (isServerOfflineError(e)) {
                        msg = errorMessage;
                        animText = "Can't reach server";
                    } else if (isTimeoutError(e)) {
                        msg = errorMessage;
                        animText = "Upload timed out";
                    } else {
                        msg = "Upload failed: " + getSafeErrorMessage(e) + "\n\n" +
                              MESSAGES.UPLOAD_FAILED_RETRY;
                        animText = "Upload Failed";
                    }
                    showErrorAnimation(animText);
                    SpeleoDBModals.showErrorWithLink(
                        "Upload Failed", msg + "\n\n" + guidance, uploadUrl);
                } else {
                    showErrorAnimation("Upload Failed");
                    SpeleoDBModals.showError("Upload Failed",
                        "Upload failed: " + getSafeErrorMessage(e) + "\n\n" +
                        MESSAGES.UPLOAD_FAILED_RETRY + "\n\n" + MESSAGES.CONTACT_ADMIN_HINT);
                }
            });
        } finally {
            if (saveRequest != null) {
                saveRequest.cancel(false);
            }
            finishUpload();
        }
    }

    /**
     * Handles the "Save Project" button click event for SpeleoDB.
     */
    @FXML
    public void onUploadSpeleoDB(ActionEvent actionEvent) throws IOException, URISyntaxException, InterruptedException {
        String message = CommitMessage.normalize(uploadMessageArea.getText());
        if (message.isEmpty()) {
            logger.info(MESSAGES.UPLOAD_MESSAGE_EMPTY);
            SpeleoDBModals.showError(DIALOGS.TITLE_UPLOAD_MESSAGE_REQUIRED, MESSAGES.UPLOAD_MESSAGE_EMPTY);
            return;
        }

        uploadProjectWithMessage(message);
    }

    /**
     * Handles the "Reload Project" button click event for SpeleoDB.
     * Reloads the current project from disk after confirming with the user.
     */
    @FXML
    public void onReloadProject(ActionEvent actionEvent) {
        // Ensure we have a current project
        JsonObject project = currentProject;
        if (project == null || replacementInProgress.get() || !surveyLoader.canEdit(parentPlugin)) {
            logger.info("No project is currently loaded to reload");
            showErrorAnimation("No project to reload");
            return;
        }

        String projectName = project.getString("name");
        CaveSurveyInterface survey = parentPlugin.getSurvey();
        File activeSource = parentPlugin.getSurveyFile();
        long generation = speleoDBService.sessionGeneration();

        // Show confirmation dialog following material design
        String message = "Are you sure you want to reload the project \"" + projectName + "\"?\n\n" +
                        "⚠️ WARNING: Any unsaved modifications will be lost!\n\n" +
                        "• All changes since last save will be discarded\n" +
                        "• The project will be reloaded from disk\n" +
                        "• This action cannot be undone";

        boolean shouldReload = SpeleoDBModals.showConfirmation("Reload Project", message, "Reload", "Cancel");

        if (!shouldReload) {
            logger.info("User cancelled reload operation for project: " + projectName);
            return;
        }

        String projectId = project.getString(JSON_FIELDS.ID);
        Path tmlFilePath = activeSource != null ? activeSource.toPath()
                : TmlSurveyFile.canonicalPath(projectId);

        if (!Files.exists(tmlFilePath)) {
            Platform.runLater(() -> {
                logger.error("Project file not found on disk: " + tmlFilePath);
                SpeleoDBModals.showSurveyError(DIALOGS.TITLE_PROJECT_OPEN_ERROR,
                        "The project file could not be found on disk.\n\n" + tmlFilePath);
            });
            return;
        }

        if (uploadInProgress.get() || !replacementInProgress.compareAndSet(false, true)) {
            return;
        }
        setUILoadingState(LoadingState.RELOADING);

        try {
            parentPlugin.executorService.execute(() -> {
                try {
                    if (!projectContextValid(project, generation, survey)
                            || !Objects.equals(parentPlugin.getSurveyFile(), activeSource)) {
                        finishReplacement();
                        return;
                    }
                    logger.info("Reloading project from disk: " + projectName);

                    // After handoff, loadProject's completion callbacks own loading cleanup.
                    loadProject(project, tmlFilePath, projectName, true,
                            () -> projectContextValid(project, generation, survey)
                                    && Objects.equals(parentPlugin.getSurveyFile(), activeSource),
                            () -> {
                                replacementInProgress.set(false);
                                if (!shutdownInProgress && generation == speleoDBService.sessionGeneration()
                                        && Objects.equals(currentProject, project)
                                        && Objects.equals(parentPlugin.getSurveyFile(), tmlFilePath.toFile())) {
                                    uploadMessageArea.clear();
                                }
                            }, () -> replacementInProgress.set(false));
                } catch (Exception e) {
                    handleReloadFailure(e);
                }
            });
        } catch (Exception e) {
            handleReloadFailure(e);
        }
    }

    private void handleReloadFailure(Exception error) {
        logger.error("Error during project reload: " + getSafeErrorMessage(error));
        Platform.runLater(() -> showSurveyFailure(error, DIALOGS.TITLE_PROJECT_OPEN_ERROR, false));
        finishReplacement();
    }

    /**
     * Handles the "Import from Local Disk" button click event.
     * This is initially a stub that will orchestrate the full import flow.
     */
    @FXML
    public void onImportProjectFromDisk(ActionEvent actionEvent) {
        if (uploadInProgress.get() || !replacementInProgress.compareAndSet(false, true)) {
            return;
        }
        setUILoadingState(LoadingState.IMPORTING);

        parentPlugin.executorService.execute(() -> {

            // Step 1: Acquire the lock on the current project; if fails, show error and abort
            JsonObject project = currentProject;
            if (project == null || !surveyLoader.canEdit(parentPlugin)) {
                showErrorAnimation("No project selected");
                SpeleoDBModals.showError("Import Unavailable", "No active project. Please open a project first.");
                finishReplacement();
                return;
            }

            boolean lockResult = acquireProjectLockWithUI(project, "local import", true);

            Platform.runLater(() -> {

                if (!Objects.equals(project, currentProject)) {
                    finishReplacement();
                    return;
                }
                if (lockResult) {
                    // Success: proceed to dangerous confirmation and file chooser on FX thread
                    String projectName = project.getString(JSON_FIELDS.NAME, "Selected Project");
                    String warningMessage = "You are about to import a local .tml file into the current project: \"" + projectName + "\".\n\n" +
                            "⚠️ WARNING: This may overwrite existing project data.\n\n" +
                            "• Existing unsaved changes may be lost\n" +
                            "• The imported file will become the current project content\n" +
                            "• This action cannot be undone\n\n" +
                            "Do you want to proceed?";

                    boolean proceed = SpeleoDBModals.showConfirmation(
                        "Import Local File",
                        warningMessage,
                        "Proceed",
                        "Cancel"
                    );

                    if (!proceed) {
                        logger.info("User cancelled local import warning");
                        finishReplacement();
                        return;
                    }

                    // File chooser for .tml
                    javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
                    chooser.setTitle("Select .tml file to import");
                    chooser.getExtensionFilters().add(
                        new javafx.stage.FileChooser.ExtensionFilter("Ariane Project (*.tml)", "*.tml")
                    );
                    javafx.stage.Window owner = (speleoDBAnchorPane != null && speleoDBAnchorPane.getScene() != null)
                            ? speleoDBAnchorPane.getScene().getWindow() : null;
                    java.io.File selectedFile = chooser.showOpenDialog(owner);

                    if (selectedFile == null) {
                        logger.info("User cancelled file selection for local import");
                        finishReplacement();
                        return;
                    }

                    // Prompt for save message (reuse save UX)
                    SpeleoDBModals.showCommitMessageDialog(projectName, DIALOGS.PROMPT_LOAD_FROM_DISK_MESSAGE,
                        message -> {
                            if (message.isEmpty()) {
                                logger.info(SpeleoDBConstants.MESSAGES.UPLOAD_MESSAGE_EMPTY);
                                SpeleoDBModals.showError(SpeleoDBConstants.DIALOGS.TITLE_UPLOAD_MESSAGE_REQUIRED, SpeleoDBConstants.MESSAGES.UPLOAD_MESSAGE_EMPTY);
                                finishReplacement();
                                return;
                            }

                            // Show info banner BEFORE toggling heavy UI updates
                            SpeleoDBTooltips.showSuccess("Uploading project… This may take ~10-15 seconds. Please wait.");

                            parentPlugin.executorService.execute(() -> {
                                // Run copy, then upload, and only after success load & adjust ID
                                try {
                                    performImportUploadAndLoad(selectedFile, message);
                                } catch (Exception ex) {
                                    logger.info("Import failed: " + getSafeErrorMessage(ex));

                                    Platform.runLater(() -> {
                                        showSurveyFailure(ex, DIALOGS.TITLE_IMPORT_ERROR, false);
                                        finishReplacement();
                                    });
                                }
                            });
                        },
                        () -> {
                            logger.debug("User cancelled save message for local import");
                            finishReplacement();
                        }
                    );
                } else {
                    showProjectActions(project, false);
                    finishReplacement();
                }

            });
        });
    }

    public void onSignupSpeleoDB(ActionEvent actionEvent) {
        try {
            String signupInstance = instanceTextField.getText().trim().toLowerCase(Locale.ROOT);
            if (signupInstance.isEmpty()) {
                signupInstance = PREFERENCES.DEFAULT_INSTANCE;
            }

            String protocol = isDebugMode() ? "http" : "https";
            String signupUrl = protocol + "://" + signupInstance + "/signup/";

            java.awt.Desktop.getDesktop().browse(new java.net.URI(signupUrl));
            logger.info("Opening signup page: " + signupUrl);
        } catch (IOException | URISyntaxException e) {
            logger.info("Failed to open signup page: " + getSafeErrorMessage(e));
            showErrorAnimation();
        }
    }

    /**
     * Handles the "Learn About" button click event to open the SpeleoDB website.
     */
    @FXML
    public void onLearnAbout(ActionEvent actionEvent) {
        try {
            String speleoBDUrl = "https://" + PREFERENCES.DEFAULT_INSTANCE;

            // Open URL in default browser
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
                if (desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                    desktop.browse(new java.net.URI(speleoBDUrl));
                    logger.info("Opened SpeleoDB website in browser: " + speleoBDUrl);
                } else {
                    logger.info("Browser not supported on this system");
                }
            } else {
                logger.info("Desktop operations not supported on this system");
            }
        } catch (IOException | URISyntaxException e) {
            logger.info("Failed to open SpeleoDB website: " + getSafeErrorMessage(e));
        }
    }

    // ===================== SHUTDOWN SUPPORT METHODS ===================== //

    /**
     * Checks if there is currently an active project with a lock.
     *
     * @return true if there is an active project, false otherwise
     */
    public boolean hasActiveProjectLock() {
        return currentProject != null;
    }

    /**
     * Gets the name of the currently active project.
     *
     * @return the project name, or null if no project is active
     */
    public String getCurrentProjectName() {
        return currentProject != null ? currentProject.getString("name") : null;
    }

    /**
     * Releases the lock on the currently active project.
     * This method is called during application shutdown.
     *
     * @throws IOException if there's an error releasing the lock
     * @throws InterruptedException if the operation is interrupted
     * @throws URISyntaxException if there's a URI syntax error
     */
    public void releaseCurrentProjectLock() throws IOException, InterruptedException, URISyntaxException {
        if (currentProject != null) {
            // Use centralized lock release for shutdown - simple version without UI updates
            LockReleaseResult result = releaseProjectLock(currentProject, "application shutdown");

            if (result.hasError()) {
                // Re-throw exception for shutdown handling
                throw new IOException("Failed to release lock during shutdown: " + result.getMessage(), result.getError());
            }
        }
    }

    // ====================== CENTRALIZED LOCK MANAGEMENT ====================== //

    /**
     * Result of a lock acquisition attempt with detailed information
     */
    public static class LockResult {
        private final boolean acquired;
        private final String message;
        private final JsonObject project;
        private final Exception error;

        private LockResult(boolean acquired, String message, JsonObject project, Exception error) {
            this.acquired = acquired;
            this.message = message;
            this.project = project;
            this.error = error;
        }

        public static LockResult success(JsonObject project, String message) {
            return new LockResult(true, message, project, null);
        }

        public static LockResult failure(JsonObject project, String message) {
            return new LockResult(false, message, project, null);
        }

        public static LockResult error(JsonObject project, String message, Exception error) {
            return new LockResult(false, message, project, error);
        }

        public boolean isAcquired() { return acquired; }
        public String getMessage() { return message; }
        public JsonObject getProject() { return project; }
        public Exception getError() { return error; }
        public boolean hasError() { return error != null; }
    }

    /**
     * Result of a lock release attempt with detailed information
     */
    public static class LockReleaseResult {
        private final boolean released;
        private final String message;
        private final JsonObject project;
        private final Exception error;

        private LockReleaseResult(boolean released, String message, JsonObject project, Exception error) {
            this.released = released;
            this.message = message;
            this.project = project;
            this.error = error;
        }

        public static LockReleaseResult success(JsonObject project, String message) {
            return new LockReleaseResult(true, message, project, null);
        }

        public static LockReleaseResult failure(JsonObject project, String message) {
            return new LockReleaseResult(false, message, project, null);
        }

        public static LockReleaseResult error(JsonObject project, String message, Exception error) {
            return new LockReleaseResult(false, message, project, error);
        }

        public boolean isReleased() { return released; }
        public String getMessage() { return message; }
        public JsonObject getProject() { return project; }
        public Exception getError() { return error; }
        public boolean hasError() { return error != null; }
    }

    /**
     * Centralized lock release with comprehensive error handling and logging.
     * This method consolidates all lock release logic to eliminate duplication.
     *
     * @param project the project to release lock for
     * @param context description of the operation context (e.g., "project switch", "unlock", "post-upload")
     * @return LockReleaseResult with detailed information about the operation
     */
    private LockReleaseResult releaseProjectLock(JsonObject project, String context) {
        if (project == null) {
            return LockReleaseResult.failure(null, "No project provided for lock release");
        }

        String projectName = project.getString("name");
        logger.info("Releasing lock for project '" + projectName + "' (context: " + context + ")");

        try {
            boolean success = speleoDBService.releaseProjectMutex(project);

            if (success) {
                String successMessage = "Successfully released lock on: " + projectName;
                logger.info(successMessage);
                return LockReleaseResult.success(project, successMessage);
            } else {
                String failureMessage = "Failed to release lock for " + projectName;
                logger.info(failureMessage);
                return LockReleaseResult.failure(project, failureMessage);
            }

        } catch (IOException | InterruptedException | URISyntaxException | RuntimeException e) {
            String errorMessage = "Error releasing lock for " + projectName + ": " + getSafeErrorMessage(e);
            logger.info(errorMessage);
            return LockReleaseResult.error(project, errorMessage, e);
        }
    }

    /**
     * Centralized lock release with UI integration and comprehensive error handling.
     * Handles all UI updates, animations, and modal displays based on the release result.
     *
     * @param project the project to release lock for
     * @param context description of the operation context
     */
    private LockReleaseResult releaseProjectLockWithUI(JsonObject project, String context) throws InterruptedException {

        LockReleaseResult result = releaseProjectLock(project, context);

        if (result.isReleased()) {
            // Success: Clear current project and update UI
            currentProject = null;

            Platform.runLater(() -> {
                showProjectActions(project, false);
                navigation.getSelectionModel().select(projectsTab);
                showSuccessAnimation("Lock Released");
            });

            return LockReleaseResult.success(project, "Lock Released");

        } else if (result.hasError()) {
            // Network/Exception error: Handle with appropriate animations and modals
            Exception error = result.getError();

            Platform.runLater(() -> {
                if (isServerOfflineError(error)) {
                    showErrorAnimation("Can't reach server");
                } else if (isTimeoutError(error)) {
                    showErrorAnimation("Lock release timed out");
                } else {
                    showErrorAnimation("Failed to Release Lock");
                }
            });

            logger.error("Failed to release current lock");

            return LockReleaseResult.failure(project, "Failure to release lock. Error: " + error);

        } else {
            logger.error("Failed to release current lock");
            // Service-level failure (returned false)
            Platform.runLater(() -> {
                showErrorAnimation("Failed to Release Lock");
            });

            return LockReleaseResult.failure(project, "Failed to Release Lock");
        }
    }

    /**
     * Centralized lock acquisition with comprehensive error handling and logging.
     * This method consolidates all lock acquisition logic to eliminate duplication.
     *
     * @param project the project to acquire lock for
     * @param context description of the operation context (e.g., "project creation", "project opening")
     * @return LockResult with detailed information about the operation
     */
    private LockResult acquireProjectLock(JsonObject project, String context) {
        String projectName = project.getString("name");

        try {
            // Check if project allows editing
            String permission = project.getString("permission", "");
            if (AccessLevel.READ_ONLY.name().equals(permission)) {
                String message = "Project '" + projectName + "' is read-only - no lock needed";
                logger.info("🔒 " + message);
                return LockResult.failure(project, message);
            }

            logger.debug("🔄 Acquiring lock for " + context + ": " + projectName);

            boolean lockAcquired = speleoDBService.acquireOrRefreshProjectMutex(project);

            if (lockAcquired) {
                String successMessage = "✓ Lock acquired successfully for " + context + ": " + projectName;
                logger.info(successMessage);
                return LockResult.success(project, successMessage);
            } else {
                String failureMessage = "⚠️ Failed to acquire lock for " + context + ": " + projectName;
                logger.error(failureMessage);
                return LockResult.failure(project, failureMessage);
            }

        } catch (IOException | InterruptedException | URISyntaxException | RuntimeException e) {
            String errorMessage = "❌ Error acquiring lock for " + context + ": " + projectName + " - " + getSafeErrorMessage(e);
            logger.info(errorMessage);
            return LockResult.error(project, errorMessage, e);
        }
    }

    /**
     * Centralized lock acquisition with UI integration and comprehensive error handling.
     * Handles all UI updates, animations, and modal displays based on the acquisition result.
     *
     * @param project the project to acquire lock for
     * @param context description of the operation context
     * @param showModals whether to show error modals for network issues
     */
    private Boolean acquireProjectLockWithUI(JsonObject project, String context, boolean showModals) {
        LockResult result = acquireProjectLock(project, context);

        if (result.isAcquired()) {
            // The target becomes writable only after Ariane confirms the load.

            // Show success animation
            Platform.runLater(() -> {
                showSuccessAnimation("Lock Acquired");
            });
            return true;

        } else {
            if (result.hasError()) {
                // Network/Exception error: Handle with appropriate animations and modals
                Exception error = result.getError();
                String networkErrorMessage = getNetworkErrorMessage(error, "Lock acquisition");

                Platform.runLater(() -> {
                    if (isServerOfflineError(error)) {
                        showErrorAnimation("Can't reach server");
                        if (showModals) {
                            SpeleoDBModals.showError("Server Offline", networkErrorMessage);
                        }
                    } else if (isTimeoutError(error)) {
                        showErrorAnimation("Lock acquisition timed out");
                        if (showModals) {
                            SpeleoDBModals.showError("Lock Acquisition Timeout", networkErrorMessage);
                        }
                    } else {
                        showErrorAnimation("Failed to Acquire Lock");
                        if (showModals) {
                            SpeleoDBModals.showError("Lock Acquisition Error", result.getMessage());
                        }
                    }
                });
            } else {
                // Service-level failure (returned false) - e.g., read-only project, already locked
                String failureReason = result.getMessage();

                Platform.runLater(() -> {
                    if (failureReason.contains("read-only")) {
                        showSuccessAnimation("Project opened (read-only)");
                    } else {
                        showErrorAnimation("Lock not available");
                    }
                });
            }

            return false;

        }
    }

    /**
     * Cleanup method to properly close resources and prevent shutdown hangs.
     * Should be called before the controller is destroyed.
     *
     * NOTE: The JVM shutdown hook is NOT removed here - it should always execute
     * to guarantee project lock release regardless of shutdown method.
     */
    public void cleanup() {
        logger.debug("Starting SpeleoDBController cleanup");

        // Mark that normal cleanup is happening
        synchronized (shutdownLock) {
            if (!shutdownInProgress) {
                logger.debug("Normal cleanup proceeding - shutdown hook will still execute for lock release");
            }
        }

        // Stop all running animations to prevent memory leaks
        synchronized (runningAnimations) {
            for (Timeline timeline : runningAnimations) {
                try {
                    timeline.stop();
                } catch (Exception e) {
                    logger.error("Error stopping animation during cleanup", e);
                }
            }
            runningAnimations.clear();
        }

        // Clear field references - but keep currentProject for shutdown hook
        cachedProjectList = null;

        // Cleanup tooltips
        SpeleoDBTooltips.cleanup();

        logger.info("Controller cleanup completed - shutdown hook will handle project lock release");

        // Disconnect UI controller from logger to prevent null pointer exceptions during shutdown
        logger.disconnectUIController();

        // Delegate logging shutdown to the plugin's centralized system
        // No need to shutdown file logger here since it's managed by the plugin
    }

    /**
     * Creates or gets a dedicated overlay pane for animations that's guaranteed to be on top.
     * This pane is mouse-transparent and positioned to cover the entire scene.
     */
    private javafx.scene.layout.Pane getOrCreateAnimationOverlay() {
        try {
            // Try to get the scene root
            if (speleoDBAnchorPane.getScene() != null) {
                javafx.scene.Parent root = speleoDBAnchorPane.getScene().getRoot();

                // Look for existing overlay
                if (root instanceof javafx.scene.layout.Pane rootPane) {
                    for (javafx.scene.Node child : rootPane.getChildren()) {
                        if (child.getId() != null && child.getId().equals("animationOverlay")) {
                            return (javafx.scene.layout.Pane) child;
                        }
                    }

                    // Create new overlay pane
                    javafx.scene.layout.Pane overlay = new javafx.scene.layout.Pane();
                    overlay.setId("animationOverlay");
                    overlay.setMouseTransparent(true);
                    overlay.setStyle("-fx-background-color: transparent;");

                    // Size to match scene
                    overlay.prefWidthProperty().bind(speleoDBAnchorPane.getScene().widthProperty());
                    overlay.prefHeightProperty().bind(speleoDBAnchorPane.getScene().heightProperty());

                    // Add to root and bring to front
                    rootPane.getChildren().add(overlay);
                    overlay.toFront();
                    return overlay;
                }
            }
        } catch (Exception e) {
            logger.error("Error creating animation overlay", e);
        }

        // Fallback to main pane
        return speleoDBAnchorPane;
    }

    /**
     * Creates a highly visible debug animation for testing visibility issues.
     * This uses bright orange styling and larger dimensions.
     */
    public void showDebugAnimation() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::showDebugAnimation);
            return;
        }

        if (speleoDBAnchorPane == null) {
            logger.warn("Cannot show debug animation - speleoDBAnchorPane is null");
            return;
        }

        try {
            // Create highly visible debug label
            Label debugLabel = new Label("🔥 DEBUG ANIMATION TEST 🔥");
            debugLabel.setStyle(STYLES.DEBUG_ANIMATION_STYLE);
            debugLabel.setWrapText(false);
            debugLabel.setAlignment(javafx.geometry.Pos.CENTER);
            debugLabel.setMinWidth(300);
            debugLabel.setMaxWidth(600);

            // Get overlay and position
            javafx.scene.layout.Pane animationPane = getOrCreateAnimationOverlay();

            // Center positioning
            Platform.runLater(() -> {
                try {
                    double paneWidth = animationPane.getWidth();
                    if (paneWidth <= 0 && speleoDBAnchorPane.getScene() != null) {
                        paneWidth = speleoDBAnchorPane.getScene().getWidth();
                    }
                    double labelWidth = debugLabel.getBoundsInLocal().getWidth();
                    double leftPosition = Math.max(10, (paneWidth - labelWidth) / 2);
                    debugLabel.setLayoutX(leftPosition);
                    debugLabel.setLayoutY(50); // Slightly lower than normal animations
                } catch (Exception e) {
                    logger.error("Error positioning debug animation", e);
                    debugLabel.setLayoutX(50);
                    debugLabel.setLayoutY(50);
                }
            });

            // Add to overlay with maximum visibility
            animationPane.getChildren().add(debugLabel);
            debugLabel.toFront();
            animationPane.toFront();

            // Pulsing animation for visibility
            debugLabel.setOpacity(0.0);
            FadeTransition fadeIn = new FadeTransition(Duration.millis(300), debugLabel);
            fadeIn.setFromValue(0.0);
            fadeIn.setToValue(1.0);
            fadeIn.play();

            // Auto-hide after 8 seconds (longer for debugging)
            Timeline hideTimeline = createTrackedTimeline(
                new KeyFrame(Duration.seconds(8), e -> {
                    try {
                        FadeTransition fadeOut = new FadeTransition(Duration.millis(500), debugLabel);
                        fadeOut.setFromValue(1.0);
                        fadeOut.setToValue(0.0);
                        fadeOut.setOnFinished(event -> {
                            try {
                                animationPane.getChildren().remove(debugLabel);
                            } catch (Exception ex) {
                                logger.error("Error removing debug animation", ex);
                            }
                        });
                        fadeOut.play();
                    } catch (Exception ex) {
                        logger.error("Error during debug animation fadeout", ex);
                    }
                })
            );
            hideTimeline.play();

        } catch (Exception e) {
            logger.error("Failed to show debug animation", e);
        }
    }

    /**
     * Shows a success celebration dialog with a random GIF animation.
     * The dialog auto-closes after 5 seconds and includes a manual close button.
     *
     * @param onCloseCallback callback to execute when the dialog closes (optional, can be null)
     */
    private void showSuccessCelebrationDialog(Runnable onCloseCallback) {
        try {
            Preferences prefs = getPreferencesNode();
            boolean suppress = prefs.getBoolean(PREFERENCES.PREF_SUPPRESS_SUCCESS_GIF, false);
            if (suppress) {
                // Respect user choice: show a simple success tooltip and return
                SpeleoDBTooltips.showSuccess("Upload successful");
                if (onCloseCallback != null) {
                    onCloseCallback.run();
                }
                return;
            }
        } catch (Exception e) {
            logger.debug("Preferences read failed, falling back to dialog: " + e.getMessage());
        }

        String randomGifPath = getRandomSuccessGif();
        Window owner = speleoDBAnchorPane.getScene() != null ?
                      speleoDBAnchorPane.getScene().getWindow() : null;
        SpeleoDBModals.showSuccessCelebration(randomGifPath, onCloseCallback, owner);
    }

    /**
     * Gets the next success GIF using a rotating index to ensure all GIFs are shown
     * without repetition until all have been displayed.
     *
     * @return a GIF resource path, or null if no GIFs are available
     */
    private String getRandomSuccessGif() {
        try {
            java.util.List<String> availableGifs = getAvailableSuccessGifs();

            if (availableGifs.isEmpty()) {
                logger.debug("No success GIFs found in resources");
                return null;
            }

            // Get current index from preferences
            Preferences prefs = getPreferencesNode();
            int currentIndex = prefs.getInt(PREFERENCES.PREF_SUCCESS_GIF_INDEX, 0);

            // Ensure index is within bounds
            if (currentIndex >= availableGifs.size()) {
                currentIndex = 0;
            }

            String selectedGif = availableGifs.get(currentIndex);

            // Update index for next time (rotate through all GIFs)
            int nextIndex = (currentIndex + 1) % availableGifs.size();
            prefs.putInt(PREFERENCES.PREF_SUCCESS_GIF_INDEX, nextIndex);

            logger.debug("Selected success GIF: " + selectedGif + " (index " + currentIndex + " of " + availableGifs.size() + ")");
            return selectedGif;

        } catch (Exception e) {
            logger.error("Error selecting random success GIF", e);
            return null;
        }
    }

    /**
     * Scans the success GIFs directory and returns a sorted list of available GIF file paths.
     *
     * @return sorted list of GIF resource paths (ensures consistent ordering for rotation)
     */
    private java.util.List<String> getAvailableSuccessGifs() {
        java.util.List<String> gifPaths = new java.util.ArrayList<>();

        try {
            // Get the resource URL for the GIFs directory
            java.net.URL resourceUrl = getClass().getResource(PATHS.SUCCESS_GIFS_DIR);
            if (resourceUrl != null) {
                // Handle different resource loading scenarios (JAR vs file system)
                if (resourceUrl.getProtocol().equals("jar")) {
                    // Running from JAR - scan JAR entries
                    scanGifsFromJar(gifPaths);
                } else {
                    // Running from file system - scan directory
                    scanGifsFromFileSystem(resourceUrl, gifPaths);
                }
            } else {
                logger.warn("Success GIFs directory not found: " + PATHS.SUCCESS_GIFS_DIR);
            }

            // Sort the paths to ensure consistent ordering for rotation
            java.util.Collections.sort(gifPaths);

            logger.debug("Found " + gifPaths.size() + " success GIFs in directory (sorted for consistent rotation)");

        } catch (Exception e) {
            logger.error("Error scanning for success GIFs", e);
        }

        return gifPaths;
    }

    /**
     * Scans for GIF files when running from a JAR file.
     */
    private void scanGifsFromJar(java.util.List<String> gifPaths) {
        try {
            // Get the JAR file containing this class
            java.net.URL jarUrl = getClass().getProtectionDomain().getCodeSource().getLocation();
            try (java.util.jar.JarFile jarFile = new java.util.jar.JarFile(new java.io.File(jarUrl.toURI()))) {
                java.util.Enumeration<java.util.jar.JarEntry> entries = jarFile.entries();

                String dirPath = PATHS.SUCCESS_GIFS_DIR.substring(1); // Remove leading slash

                while (entries.hasMoreElements()) {
                    java.util.jar.JarEntry entry = entries.nextElement();
                    String entryName = entry.getName();

                    // Check if entry is in our GIFs directory and is a .gif file
                    if (entryName.startsWith(dirPath) && entryName.toLowerCase(Locale.ROOT).endsWith(".gif") && !entry.isDirectory()) {
                        String resourcePath = "/" + entryName;
                        gifPaths.add(resourcePath);
                        logger.debug("Found success GIF in JAR: " + resourcePath);
                    }
                }
            }
        } catch (IOException | URISyntaxException e) {
            logger.error("Error scanning GIFs from JAR", e);
        }
    }

    /**
     * Scans for GIF files when running from file system.
     */
    private void scanGifsFromFileSystem(java.net.URL resourceUrl, java.util.List<String> gifPaths) {
        try {
            java.io.File directory = new java.io.File(resourceUrl.toURI());
            java.io.File[] files = directory.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".gif"));

            if (files != null) {
                for (java.io.File file : files) {
                    String resourcePath = PATHS.SUCCESS_GIFS_DIR + file.getName();
                    gifPaths.add(resourcePath);
                    logger.debug("Found success GIF in filesystem: " + resourcePath);
                }
            }
        } catch (URISyntaxException e) {
            logger.error("Error scanning GIFs from filesystem", e);
        }
    }

    /**
     * Shows a Material Design style information popup with welcome message.
     * This popup appears 3 seconds after the application starts to provide
     * helpful information to new users without being intrusive.
     * First checks for plugin updates, then fetches the latest announcement from the SpeleoDB API.
     */
    private void showInformationPopup() {
        // Fetch data asynchronously to avoid blocking UI
        parentPlugin.executorService.execute(() -> {
            try {
                // Get instance URL
                String instanceUrl = instanceTextField.getText();
                if (instanceUrl == null || instanceUrl.trim().isEmpty()) {
                    instanceUrl = PREFERENCES.DEFAULT_INSTANCE;
                }

                // First check for plugin updates
                checkForPluginUpdates(instanceUrl);

                // Then check for announcements
                checkForAnnouncements(instanceUrl);

            } catch (Exception e) {
                logger.warn("Failed to fetch updates and announcements, error: " + e.getMessage());
            }
        });
    }

    /**
     * Processes markdown-style formatting in text for JavaFX display.
     * Converts **bold** text to remove the asterisks (JavaFX doesn't support markdown natively).
     * This is a simple processor for basic formatting.
     *
     * @param text the text with markdown-style formatting
     * @return processed text suitable for JavaFX Label
     */
    private String processMarkdownForJavaFX(String text) {
        if (text == null) return "";

        // Remove markdown bold markers (**text** -> text)
        // Note: JavaFX Label doesn't support rich text, so we just remove the markers
        String processed = text.replaceAll("\\*\\*(.*?)\\*\\*", "$1");

        return processed;
    }

    /**
     * Extracts the UUID from the announcement JSON data.
     *
     * @param announcementJson the JsonObject containing the announcement data
     * @return UUID string, or null if not present
     */
    private String getAnnouncementUUID(JsonObject announcementJson) {
        return announcementJson.getString(JSON_FIELDS.UUID, null);
    }

    /**
     * Checks if an announcement has already been displayed.
     *
     * @param announcementJson the JsonObject containing the announcement data
     * @return true if the announcement has been displayed before, false otherwise
     */
    private boolean hasAnnouncementBeenDisplayed(JsonObject announcementJson) {
        String uuid = getAnnouncementUUID(announcementJson);
        if (uuid == null) {
            logger.warn("Announcement missing UUID field, treating as not displayed");
            return false;
        }

        Preferences prefs = getPreferencesNode();
        String displayedUUIDs = prefs.get(PREFERENCES.PREF_DISPLAYED_ANNOUNCEMENTS, "");

        boolean wasDisplayed = displayedUUIDs.contains(uuid);
        if (wasDisplayed) {
            logger.debug("Announcement already displayed (UUID: " + uuid + ")");
        }
        return wasDisplayed;
    }

    /**
     * Marks an announcement as displayed by storing its UUID in preferences.
     *
     * @param announcementJson the JsonObject containing the announcement data
     */
    private void markAnnouncementAsDisplayed(JsonObject announcementJson) {
        String uuid = getAnnouncementUUID(announcementJson);
        if (uuid == null) {
            logger.warn("Cannot mark announcement as displayed - missing UUID field");
            return;
        }

        Preferences prefs = getPreferencesNode();
        String displayedUUIDs = prefs.get(PREFERENCES.PREF_DISPLAYED_ANNOUNCEMENTS, "");

        if (!displayedUUIDs.contains(uuid)) {
            String updatedUUIDs = displayedUUIDs.isEmpty() ? uuid : displayedUUIDs + "," + uuid;
            prefs.put(PREFERENCES.PREF_DISPLAYED_ANNOUNCEMENTS, updatedUUIDs);
            logger.debug("Marked announcement as displayed (UUID: " + uuid + ")");
        }
    }

    /**
     * Schedules the information popup to appear after a delay.
     * Called during initialization to show helpful information to users.
     */
    private void scheduleInformationPopup() {
        // Create timeline to show popup after delay
        Timeline delayTimeline = createTrackedTimeline(
            new KeyFrame(Duration.seconds(TIMINGS.INFO_POPUP_DELAY_SECONDS),
                        e -> showInformationPopup())
        );
        delayTimeline.play();

        logger.debug("Information popup scheduled to appear in " + TIMINGS.INFO_POPUP_DELAY_SECONDS + " seconds");
    }

    /**
     * Shows announcements sequentially, one after another.
     * Each dialog waits for the previous one to be closed before showing the next.
     *
     * @param announcements list of announcements to show
     * @param currentIndex index of the current announcement to show
     */
    private void showAnnouncementsSequentially(List<JsonObject> announcements, int currentIndex) {
        if (currentIndex >= announcements.size()) {
            // All announcements have been shown
            logger.debug("Finished showing " + announcements.size() + " announcements");
            return;
        }

        JsonObject announcement = announcements.get(currentIndex);

        String title = announcement.getString(JSON_FIELDS.TITLE, DIALOGS.DEFAULT_ANNOUNCEMENT_TITLE);
        String header = announcement.getString(JSON_FIELDS.HEADER, DIALOGS.DEFAULT_ANNOUNCEMENT_HEADER);

        String message = announcement.getString(JSON_FIELDS.MESSAGE, "");

        if (message.isEmpty()) {
            logger.debug(
                "Skipping announcement " + (currentIndex + 1) + " of " +
                announcements.size() + ": " + title + " because it has no message"
            );
            return;
        }

        logger.debug("Showing announcement " + (currentIndex + 1) + " of " + announcements.size() + ": " + title);

        // Create the dialog
        Dialog<Void> infoDialog = createInformationDialog(title, header, message);

        // Mark this announcement as displayed
        markAnnouncementAsDisplayed(announcement);

        // Set up callback to show next announcement when this one is closed
        infoDialog.setOnHidden(e -> {
            // Show next announcement after a brief delay
            Timeline nextAnnouncementDelay = createTrackedTimeline(
                new KeyFrame(Duration.millis(500), event ->
                    showAnnouncementsSequentially(announcements, currentIndex + 1))
            );
            nextAnnouncementDelay.play();
        });

        // Show the dialog
        infoDialog.show();
    }

    /**
     * Creates an information dialog with the provided title, header, and message.
     * This is extracted from showInformationDialog to allow reuse.
     *
     * @param title the dialog title
     * @param header the header text to display in bold
     * @param message the message content
     * @return the created dialog
     */
    private Dialog<Void> createInformationDialog(String title, String header, String message) {
        try {
            // Create the dialog with Material Design styling
            Dialog<Void> infoDialog = new Dialog<>();
            infoDialog.setTitle(title);
            infoDialog.setHeaderText(null); // No header for cleaner Material Design look
            infoDialog.setResizable(false);

            // Set dialog properties to ensure all content is visible
            DialogPane dialogPane = infoDialog.getDialogPane();
            dialogPane.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH);
            dialogPane.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH);
            dialogPane.setMinHeight(DIMENSIONS.INFO_DIALOG_MIN_HEIGHT);
            dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
            dialogPane.setMaxWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH + 100); // Allow some expansion

            // Apply Material Design dialog styling
            SpeleoDBModals.applyDialogTheme(dialogPane);

            // Create content layout with Material Design principles
            VBox content = new VBox();
            content.getStyleClass().add("dialog-content");
            content.setMinHeight(Region.USE_PREF_SIZE);
            content.setPrefHeight(Region.USE_COMPUTED_SIZE);

            // Create title label with header from API
            Label titleLabel = new Label(header);
            titleLabel.getStyleClass().add("dialog-title");

            // Create message label for plain text content
            Label messageLabel = new Label();
            messageLabel.getStyleClass().add("dialog-message");
            messageLabel.setWrapText(true);
            messageLabel.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH - 48); // Account for padding
            messageLabel.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48); // Account for padding
            messageLabel.setMaxWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48); // Account for padding
            messageLabel.setPrefHeight(Region.USE_COMPUTED_SIZE);
            messageLabel.setMinHeight(Region.USE_PREF_SIZE);

            // Process the message to convert markdown-style formatting to JavaFX
            String processedMessage = processMarkdownForJavaFX(message);
            messageLabel.setText(processedMessage);

            // Add components to content
            content.getChildren().addAll(titleLabel, messageLabel);

            // Set content
            dialogPane.setContent(content);

            // Add Material Design button
            ButtonType gotItButton = BUTTON_TYPES.FAST_GOT_IT;
            dialogPane.getButtonTypes().add(gotItButton);

            // Set owner for proper modal behavior
            if (speleoDBAnchorPane.getScene() != null && speleoDBAnchorPane.getScene().getWindow() != null) {
                infoDialog.initOwner(speleoDBAnchorPane.getScene().getWindow());
                infoDialog.initModality(Modality.WINDOW_MODAL);
            }

            // Add fade-in animation for smooth appearance
            dialogPane.setOpacity(0.0);
            FadeTransition fadeIn = new FadeTransition(Duration.millis(TIMINGS.FADE_IN_DURATION_MILLIS), dialogPane);
            fadeIn.setFromValue(0.0);
            fadeIn.setToValue(1.0);

            // After showing, ensure proper sizing
            Platform.runLater(() -> {
                dialogPane.autosize();
            });

            fadeIn.play();

            logger.debug("Information popup displayed with Material Design styling and content-based sizing");

            return infoDialog;

        } catch (Exception e) {
            logger.error("Error creating information popup", e);
            // Return a simple fallback dialog
            Dialog<Void> fallbackDialog = new Dialog<>();
            SpeleoDBModals.applyDialogTheme(fallbackDialog.getDialogPane());
            fallbackDialog.setTitle(title);
            fallbackDialog.setContentText(message);
            fallbackDialog.getDialogPane().getButtonTypes().add(BUTTON_TYPES.FAST_GOT_IT);
            return fallbackDialog;
        }
    }

    /**
     * Checks for plugin updates and handles the update process if available.
     *
     * @param instanceUrl the SpeleoDB instance URL to check for updates
     */
    private void checkForPluginUpdates(String instanceUrl) {
        try {
            logger.debug(MESSAGES.UPDATE_CHECK_STARTING);

            JsonArray releases = speleoDBService.fetchPluginReleases(instanceUrl);

            if (releases.isEmpty()) {
                logger.info(String.format(MESSAGES.UPDATE_NOT_AVAILABLE, SpeleoDBConstants.VERSION));
                return;
            }

            // Find the latest version
            JsonObject latestPluginJson = null;
            String latestPluginVersion = null;

            for (JsonValue releaseJsonValue : releases) {
                JsonObject releaseJson = releaseJsonValue.asJsonObject();
                String pluginVersion = releaseJson.getString(JSON_FIELDS.PLUGIN_VERSION, null);

                if (pluginVersion != null) {
                    if (latestPluginVersion == null || compareVersions(pluginVersion, latestPluginVersion) > 0) {
                        latestPluginVersion = pluginVersion;
                        latestPluginJson = releaseJson;
                    }
                }
            }

            if (latestPluginJson == null || latestPluginVersion == null) {
                // No candidate for update found
                logger.info(String.format(MESSAGES.UPDATE_NOT_AVAILABLE, SpeleoDBConstants.VERSION));
                return;
            }

            // Compare with current version
            if (SpeleoDBConstants.VERSION != null && compareVersions(latestPluginVersion, SpeleoDBConstants.VERSION) > 0) {
                logger.info(String.format(MESSAGES.UPDATE_AVAILABLE, latestPluginVersion));

                // Download and install the update
                downloadAndInstallUpdate(latestPluginJson, latestPluginVersion);

            } else {
                logger.info(String.format(MESSAGES.UPDATE_NOT_AVAILABLE, SpeleoDBConstants.VERSION));
            }

        } catch (Exception e) {
            logger.warn(String.format(MESSAGES.UPDATE_CHECK_FAILED, e.getMessage()));
        }
    }

    /**
     * Downloads and installs a plugin update.
     *
     * @param release the JsonObject containing release information
     * @param version the version string of the update
     */
    private void downloadAndInstallUpdate(JsonObject release, String version) {
        try {
            String downloadUrl = release.getString(JSON_FIELDS.DOWNLOAD_URL, null);
            String expectedHash = release.getString(JSON_FIELDS.SHA256_HASH, null);
            String changelog = release.getString(JSON_FIELDS.CHANGELOG, "");

            if (downloadUrl == null || expectedHash == null) {
                logger.error("Invalid release data: missing download URL or hash");
                return;
            }

            logger.info(String.format(MESSAGES.UPDATE_DOWNLOAD_STARTING, version));

            // Download the file via the service so all HTTP I/O lives in SpeleoDBService.
            byte[] fileData = speleoDBService.downloadPluginUpdate(downloadUrl);

            // Verify SHA256 hash
            if (!verifyFileHash(fileData, expectedHash)) {
                logger.error(MESSAGES.UPDATE_HASH_VERIFICATION_FAILED);
                return;
            }

            // Create plugins directory if it doesn't exist
            Path pluginsDir = Paths.get(PATHS.ARIANE_PLUGINS_DIR);
            Files.createDirectories(pluginsDir);

            // Extract filename from download URL to preserve the exact filename
            String fileName;
            URI downloadUri = new URI(downloadUrl);
            String urlPath = downloadUri.getPath();
            fileName = urlPath.substring(urlPath.lastIndexOf('/') + 1);

            // Validate extracted filename
            if (fileName.isEmpty() || !fileName.endsWith(PATHS.JAR_FILE_EXTENSION)) {
                throw new IllegalArgumentException("Invalid filename extracted from download URL: " + fileName);
            }

            // Save the file to plugins directory with .new extension
            Path targetFile = pluginsDir.resolve(fileName + ".new");
            Files.write(targetFile, fileData, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            logger.info(String.format(MESSAGES.UPDATE_INSTALL_SUCCESS, version));

            // Show success dialog on UI thread
            Platform.runLater(() -> showUpdateSuccessDialog(version, changelog));

        } catch (Exception e) {
            logger.error(String.format(MESSAGES.UPDATE_DOWNLOAD_FAILED, e.getMessage()), e);
        }
    }

    /**
     * Verifies the SHA256 hash of file data.
     *
     * @param fileData the file data to verify
     * @param expectedHash the expected SHA256 hash (hex string)
     * @return true if hash matches, false otherwise
     */
    private boolean verifyFileHash(byte[] fileData, String expectedHash) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(fileData);

            // Convert to hex string
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }

            String actualHash = hexString.toString();
            return actualHash.equalsIgnoreCase(expectedHash);

        } catch (NoSuchAlgorithmException e) {
            logger.error("Failed to verify file hash: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Deletes plugin jar files matching the specified glob patterns from the plugins directory.
     *
     * @param patterns glob patterns to match files for deletion (e.g., "*.jar", "plugin-*.jar")
     * @return number of files successfully deleted
     */
    private int deletePluginFiles(String... patterns) {
        int deletedCount = 0;
        Path pluginsDir = Paths.get(PATHS.ARIANE_PLUGINS_DIR);

        if (!Files.exists(pluginsDir)) {
            logger.debug("Plugins directory does not exist: " + pluginsDir);
            return 0;
        }

        for (String pattern : patterns) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(pluginsDir, pattern)) {
                for (Path file : stream) {
                    try {
                        String fileName = file.getFileName().toString();
                        Files.delete(file);
                        logger.debug("Deleted old plugin file: " + fileName);
                        deletedCount++;
                    } catch (IOException e) {
                        logger.warn("Failed to delete plugin file: " + file.getFileName() + " - " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                logger.warn("Failed to scan plugins directory with pattern '" + pattern + "': " + e.getMessage());
            }
        }

        return deletedCount;
    }

    /**
     * Cleans up old plugin files during initialization.
     * Only removes the old filename pattern to prevent conflicts.
     */
    public void cleanupOldPlugins() {
        try {
            // Only delete files with the old naming convention during initialization
            int deletedCount = deletePluginFiles("com.arianesline.ariane.plugin.speleoDB-*.jar");

            if (deletedCount > 0) {
                logger.info("Cleaned up " + deletedCount + " old plugin file(s) during initialization");
            }
        } catch (Exception e) {
            logger.warn("Error during plugin cleanup: " + e.getMessage());
        }
    }

    /**
     * Compares two version strings in CalVer format (YYYY.MM.DD).
     * Made package-private to allow use by SpeleoDBService for version bounds checking.
     *
     * @param version1 first version string
     * @param version2 second version string
     * @return positive if version1 > version2, negative if version1 < version2, 0 if equal
     */
    static int compareVersions(String version1, String version2) {
        if (version1 == null && version2 == null) return 0;
        if (version1 == null) return -1;
        if (version2 == null) return 1;

        String[] parts1 = version1.split("\\.", 0);
        String[] parts2 = version2.split("\\.", 0);

        int maxLength = Math.max(parts1.length, parts2.length);

        for (int i = 0; i < maxLength; i++) {
            int num1 = i < parts1.length ? parseVersionPart(parts1[i]) : 0;
            int num2 = i < parts2.length ? parseVersionPart(parts2[i]) : 0;

            int comparison = Integer.compare(num1, num2);
            if (comparison != 0) {
                return comparison;
            }
        }

        return 0;
    }

    /**
     * Parses a version part to integer, handling non-numeric parts.
     *
     * @param part the version part string
     * @return integer value of the part, or 0 if not numeric
     */
    private static int parseVersionPart(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Shows a success dialog when an update has been installed.
     *
     * @param version the version that was installed
     * @param changelog the changelog for the update
     */
    private void showUpdateSuccessDialog(String version, String changelog) {
        try {
            Dialog<Void> updateDialog = new Dialog<>();
            updateDialog.setTitle(MESSAGES.UPDATE_DIALOG_TITLE);
            updateDialog.setHeaderText(null);
            updateDialog.setResizable(false);

            DialogPane dialogPane = updateDialog.getDialogPane();
            dialogPane.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH);
            dialogPane.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH);
            dialogPane.setMinHeight(DIMENSIONS.INFO_DIALOG_MIN_HEIGHT);
            dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);

            SpeleoDBModals.applyDialogTheme(dialogPane);

            VBox content = new VBox();
            content.getStyleClass().add("dialog-content");

            Label titleLabel = new Label(MESSAGES.UPDATE_DIALOG_HEADER);
            titleLabel.getStyleClass().add("dialog-title");

            Label messageLabel = new Label(String.format(MESSAGES.UPDATE_DOWNLOAD_SUCCESS, version));
            messageLabel.getStyleClass().add("dialog-message");
            messageLabel.setWrapText(true);

            Label changelogLabel = new Label(changelog);
            changelogLabel.getStyleClass().add("dialog-message");
            changelogLabel.setWrapText(true);

            // Add restart warning with material design warning style
            Label restartWarningLabel = new Label(MESSAGES.UPDATE_RESTART_WARNING);
            restartWarningLabel.getStyleClass().add("dialog-warning");
            restartWarningLabel.setWrapText(true);
            restartWarningLabel.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH - 48); // Account for padding
            restartWarningLabel.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48); // Account for padding
            restartWarningLabel.setMaxWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48); // Account for padding

            content.getChildren().addAll(titleLabel, messageLabel, changelogLabel, restartWarningLabel);
            dialogPane.setContent(content);

            ButtonType gotItButton = BUTTON_TYPES.FAST_GOT_IT;
            dialogPane.getButtonTypes().add(gotItButton);

            if (speleoDBAnchorPane.getScene() != null && speleoDBAnchorPane.getScene().getWindow() != null) {
                updateDialog.initOwner(speleoDBAnchorPane.getScene().getWindow());
                updateDialog.initModality(Modality.WINDOW_MODAL);
            }

            updateDialog.show();

        } catch (Exception e) {
            logger.error("Error showing update success dialog", e);
        }
    }

    /**
     * Checks for announcements and displays them.
     *
     * @param instanceUrl the SpeleoDB instance URL to check for announcements
     */
    private void checkForAnnouncements(String instanceUrl) {
        try {
            JsonArray announcements = speleoDBService.fetchAnnouncements(instanceUrl);

            // Filter out announcements that have already been displayed
            List<JsonObject> unshownAnnouncements = new ArrayList<>();
            for (JsonValue item : announcements) {
                JsonObject announcement = item.asJsonObject();
                if (!hasAnnouncementBeenDisplayed(announcement)) {
                    unshownAnnouncements.add(announcement);
                }
            }

            if (!unshownAnnouncements.isEmpty()) {
                // Show announcements sequentially
                Platform.runLater(() -> showAnnouncementsSequentially(unshownAnnouncements, 0));
            } else {
                // No new announcements to show
                logger.debug("No new announcements to display");
            }

        } catch (Exception e) {
            logger.warn("Failed to fetch announcements, error: " + e.getMessage());
        }
    }
}
