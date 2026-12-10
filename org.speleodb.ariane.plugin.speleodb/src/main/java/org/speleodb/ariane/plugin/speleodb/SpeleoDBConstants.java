package org.speleodb.ariane.plugin.speleodb;

import java.util.Locale;
import java.util.regex.Pattern;

import com.arianesline.ariane.plugin.api.Plugin;

import javafx.scene.control.ButtonType;

/**
 * Constants for the SpeleoDB plugin to eliminate hard-coded strings and magic numbers.
 * All string literals, numeric values, and configuration parameters are centralized here.
 */
public final class SpeleoDBConstants {

    // ==================== VERSION INFORMATION ====================
    /**
     * SpeleoDB Plugin Version (CalVer format: YYYY.MM.DD)
     */
    public static final String VERSION = null;
    public static final String VERSION_DISPLAY = VERSION != null ? "v" + VERSION : "Development";

    /**
     * ARIANE Software Version (loaded from Plugin API containerVersion)
     */
    public static final String ARIANE_VERSION = Plugin.containerVersion.toString();
    public static final String ARIANE_SOFTWARE_NAME = "ARIANE";

    // ==================== TEST MODE ====================
    /**
     * Test Mode Flag
     * When set to true, the plugin uses isolated test preferences to avoid affecting user data.
     * This is automatically set by the build system during test execution.
     */
    public static final boolean TEST_MODE = false;

    // ==================== PREVENT INSTANTIATION ====================
    private SpeleoDBConstants() {
        throw new AssertionError("Constants class should not be instantiated");
    }

    // ==================== ENUMS ====================
    /**
     * Sorting modes for project lists
     */
    public static enum SortMode {
        BY_NAME,
        BY_DATE
    }

    public enum LoadingState {
        IDLE(""),
        CONNECTING("Connecting"),
        DISCONNECTING("Disconnecting"),
        REFRESHING("Refreshing projects"),
        CREATING("Creating project"),
        LOADING("Loading project"),
        RELOADING("Reloading project"),
        IMPORTING("Importing survey"),
        UPLOADING("Uploading survey");

        final String label;

        LoadingState(String label) {
            this.label = label;
        }
    }

    public static enum ProjectType {
        ARIANE,
    }

    /**
     * Access levels for SpeleoDB projects
     */
    public static enum AccessLevel {
        ADMIN,
        READ_AND_WRITE,
        READ_ONLY;

        public static AccessLevel fromString(String value) {
            if (value == null) {
                return READ_ONLY;
            }
            try {
                return AccessLevel.valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return READ_ONLY;
            }
        }
    }
    // ==================== ARIANE JAVAFX CONSTANTS ====================

    public static final class ARIANE_JAVAFX {
        public static final String CENTER_VIEW_TOOLTIP = "CENTER VIEW";
    }
    // ==================== URL CONSTANTS ====================
    public static final class URLS {
        // public static final String WEBVIEW = "http://localhost:8000/webview/ariane/";
        public static final String WEBVIEW = "https://" + PREFERENCES.DEFAULT_INSTANCE + "/webview/ariane/";
    }

    // ==================== API ENDPOINTS ====================
    public static final class API {
        public static final String BASE_PATH = "/api/v2";
        public static final String AUTH_TOKEN_ENDPOINT = BASE_PATH + "/user/auth-token/";
        public static final String PROJECTS_ENDPOINT = BASE_PATH + "/projects/";
        public static final String ANNOUNCEMENTS_ENDPOINT = BASE_PATH + "/announcements/";
        public static final String PLUGIN_RELEASES_ENDPOINT = BASE_PATH + "/plugin_releases/";
        public static final String UPLOAD_ARIANE_TML_PATH = "/upload/ariane_tml/";
        public static final String ACQUIRE_LOCK_PATH = "/acquire/";
        public static final String RELEASE_LOCK_PATH = "/release/";
        public static final String DOWNLOAD_ARIANE_TML_PATH = "/download/ariane_tml/";
        public static final String WEB_UPLOAD_PATH = "/private/project/%s/upload/";
    }

    // ==================== HTTP STATUS CODES ====================
    public static final class HTTP_STATUS {
        public static final int OK = 200;
        public static final int CREATED = 201;
        public static final int NOT_MODIFIED = 304;
        public static final int FORBIDDEN = 403;
        public static final int UNPROCESSABLE_ENTITY = 422;
    }

    // ==================== NETWORK & CONNECTION ====================
    public static final class NETWORK {
        public static final String HTTP_PROTOCOL = "http://";
        public static final String HTTPS_PROTOCOL = "https://";
        public static final String LOCAL_PATTERN = "(^localhost(:[0-9]+)?$)|(^127\\.[0-9]+\\.[0-9]+\\.[0-9]+(:[0-9]+)?$)|(^10\\.[0-9]+\\.[0-9]+\\.[0-9]+(:[0-9]+)?$)|(^172\\.(1[6-9]|2[0-9]|3[0-1])\\.[0-9]+\\.[0-9]+(:[0-9]+)?$)|(^192\\.168\\.[0-9]+\\.[0-9]+(:[0-9]+)?$)";
        public static final int CONNECT_TIMEOUT_SECONDS = 30;
        public static final int REQUEST_TIMEOUT_SECONDS = 60;
        public static final int DOWNLOAD_TIMEOUT_SECONDS = 120;
        public static final int DEFAULT_TIMEOUT_MILLIS = 10000;
        public static final int EXECUTOR_SHUTDOWN_TIMEOUT_MILLIS = 500;
    }

    // ==================== HTTP HEADERS ====================
    public static final class HEADERS {
        public static final String CONTENT_TYPE = "Content-Type";
        public static final String AUTHORIZATION = "Authorization";
        public static final String APPLICATION_JSON = "application/json";
        public static final String APPLICATION_JSON_UTF8 = "application/json; charset=utf-8";
        public static final String TOKEN_PREFIX = "Token ";
        public static final String MULTIPART_FORM_DATA = "multipart/form-data";
        public static final String TEXT_PLAIN = "text/plain";
        public static final String APPLICATION_OCTET_STREAM = "application/octet-stream";
    }

    // ==================== MULTIPART CONSTANTS ====================
    public static final class MULTIPART {
        public static final String CRLF = "\r\n";
        public static final String QUOTE_CRLF = "\"\r\n";
        public static final String CONTENT_TYPE_PREFIX = "multipart/form-data; boundary=";
        public static final String CONTENT_TYPE_HEADER = "Content-Type: ";
        public static final String DOUBLE_CRLF = "\r\n\r\n";
        public static final String OCTET_STREAM_HEADER = "Content-Type: application/octet-stream\r\n\r\n";
        public static final String BOUNDARY_PREFIX = "Boundary";
        public static final String BOUNDARY_START = "--";
        public static final String BOUNDARY_END = "--";
        public static final String DASH = "-";
        public static final String CONTENT_DISPOSITION_FORM_DATA = "Content-Disposition: form-data; name=\"";
        public static final String FILENAME_PARAM = "\"; filename=\"";
        public static final String DEFAULT_MIMETYPE = "text/plain";
    }

    // ==================== USER PREFERENCES ====================
    public static final class PREFERENCES {
        public static final String PREF_EMAIL = "SDB_EMAIL";
        public static final String PREF_PASSWORD = "SDB_PASSWORD";
        public static final String PREF_OAUTH_TOKEN = "SDB_OAUTH_TOKEN";
        public static final String PREF_INSTANCE = "SDB_INSTANCE";
        public static final String PREF_SUCCESS_GIF_INDEX = "SDB_SUCCESS_GIF_INDEX";
        public static final String PREF_SUPPRESS_SUCCESS_GIF = "SDB_SUPPRESS_SUCCESS_GIF";
        public static final String PREF_DISPLAYED_ANNOUNCEMENTS = "SDB_DISPLAYED_ANNOUNCEMENTS";
        public static final String DEFAULT_INSTANCE = "www.speleodb.org";

        // Test preferences node path (without leading slash for Preferences.userRoot().node())
        public static final String TEST_PREFERENCES_NODE = "org/speleodb/ariane/plugin/speleodb/test";
        // Test preferences absolute path (with leading slash for path comparisons)
        public static final String TEST_PREFERENCES_PATH = "/" + TEST_PREFERENCES_NODE;
    }

    // ==================== FILE PATHS & DIRECTORIES ====================
    public static final class PATHS {
        public static final String ARIANE_ROOT_DIR = System.getProperty("user.home") + System.getProperty("file.separator") + ".ariane";
        public static final String ARIANE_SDB_DIR = ARIANE_ROOT_DIR + System.getProperty("file.separator") + "speleodb";
        public static final String ARIANE_PLUGINS_DIR = ARIANE_ROOT_DIR + System.getProperty("file.separator") + "Plugins";
        public static final String SDB_PROJECT_DIR = ARIANE_SDB_DIR + System.getProperty("file.separator") + "projects";
        public static final String COUNTRIES_RESOURCE = "countries.json";
        public static final String DEBUG_PROPERTIES = "/debug.properties";
        public static final String TML_FILE_EXTENSION = ".tml";
        public static final String JAR_FILE_EXTENSION = ".jar";
        public static final String SPELEODB_FXML = "/fxml/SpeleoDB.fxml";
        public static final String PROJECT_LOCKED_ICON = "/images/icons/survey_locked.png";
        public static final String LOGO_IMAGE = "/images/logo.png";
        public static final String EMPTY_TML = "/tml/empty_project.tml";
        public static final String SUCCESS_GIFS_DIR = "/images/success_gifs/";
        public static final String SUCCESS_GIFS_PATTERN = "*.gif";
    }

    /** Upload preparation limits and diagnostics, independent of HTTP timeouts. */
    public static final class UPLOAD {
        public static final long MAX_COMPRESSED_BYTES = 150L * 1024 * 1024;
        public static final long QUIET_PERIOD_MILLIS = 250;
        public static final int BUFFER_BYTES = 8192;
        public static final String TEMP_PREFIX = "speleodb-upload-";
        public static final String SNAPSHOT_NAME = "snapshot.tml";
        public static final String SAVE_BUTTON_SELECTOR = "#saveButton";
        public static final String OS_NAME_PROPERTY = "os.name";
        public static final String MAC_OS = "mac";
        public static final int MAX_MESSAGE_LENGTH = 1024;
        public static final String MESSAGE_TOO_LONG = "Commit messages can contain up to " + MAX_MESSAGE_LENGTH + " characters.";
        public static final String MESSAGE_COUNT = "%d / " + MAX_MESSAGE_LENGTH;
        public static final String MESSAGE_REQUIRED = "Upload message cannot be empty";
        public static final String SOURCE_MISSING = "Survey file not found. Save your project locally and try again.";
        public static final String SOURCE_CHANGED = "Survey changed while preparing the upload.";
        public static final String TOO_LARGE = "The TML exceeds the 150 MiB upload limit.";
        public static final String INVALID_ZIP = "The TML is not a complete, supported ZIP archive.";
        public static final String INVALID_ENTRY = "The TML contains an invalid ZIP entry, size, or CRC32 checksum.";
        public static final String DUPLICATE_ENTRY = "The TML contains duplicate ZIP entry names.";
        public static final String NOT_READY = "Could not prepare a valid TML within 10 seconds. Save your project locally, wait for saving to finish, and try again.";
        public static final String SESSION_CHANGED = "Upload cancelled because the project or connection changed.";
        public static final String TEMPLATE_MISSING = "Cannot verify the empty project template.";
        public static final String ALREADY_RUNNING = "An upload is already in progress.";
        public static final String PREPARATION_LOG = "Upload %s: preparation attempt %d rejected (%s)";
        public static final String SNAPSHOT_LOG = "Upload %s: validated bytes=%d sha256=%s entries=%d attempts=%d elapsedMs=%d";
        public static final String REQUEST_LOG = "Upload %s: project=%s plugin=%s JVM=%s";
        public static final String RESPONSE_LOG = "Upload %s: HTTP %d";
        public static final String REVISION_RESPONSE_UNAVAILABLE = "SpeleoDB response did not contain readable revision metadata.";
        public static final String SAVE_LOG = "Host save dispatched via %s (disk completion not acknowledged)";
        public static final String SAVE_ACCELERATOR = "accelerator";
        public static final String SAVE_BUTTON = "button";
        public static final String SAVE_COMMAND = "command";
        public static final String SAVE_FAILED = "Host save dispatch failed: ";
    }

    // ==================== LOGGING CONFIGURATION ====================
    public static final class LOGGING {
        public static final String LOG_DIR = PATHS.ARIANE_SDB_DIR + System.getProperty("file.separator") + "logs";
        public static final String LOG_FILE_NAME = "speleodb-plugin.log";
        public static final String LOG_FILE_PATH = LOG_DIR + System.getProperty("file.separator") + LOG_FILE_NAME;
        public static final String LOG_ARCHIVE_PATTERN = "speleodb-plugin-%d{yyyy-MM-dd}.log";
        public static final String LOG_DATE_FORMAT = "yyyy-MM-dd HH:mm:ss.SSS";
        public static final String LOG_LEVEL_DEBUG = "DEBUG";
        public static final String LOG_LEVEL_INFO = "INFO";
        public static final String LOG_LEVEL_WARN = "WARN";
        public static final String LOG_LEVEL_ERROR = "ERROR";
        public static final long LOG_FILE_MAX_SIZE_MB = 10;
        public static final long LOG_FILE_MAX_SIZE_BYTES = LOG_FILE_MAX_SIZE_MB * 1024 * 1024;
        public static final int LOG_FILE_MAX_BACKUP_COUNT = 5;
        public static final String LOG_FORMAT = "[%s] %s - %s%n";
        public static final String LOG_STARTUP_MESSAGE = "SpeleoDB Plugin logging initialized - Log file: ";
        public static final String LOG_SHUTDOWN_MESSAGE = "SpeleoDB Plugin logging shutdown";
        public static final String LOG_FILE_ROTATION_MESSAGE = "Log file rotated due to size limit";
        public static final String LOG_ERROR_WRITING = "Error writing to log file: ";
        public static final String LOG_ERROR_CREATING_DIR = "Error creating log directory: ";
        public static final String LOG_ERROR_ROTATING = "Error rotating log file: ";
    }

    // ==================== VALIDATION PATTERNS ====================
    public static final class VALIDATION {
        public static final String OAUTH_TOKEN_PATTERN = "^[a-f0-9]{40}$";
        public static final int OAUTH_TOKEN_LENGTH = 40;
    }

    static final class SEARCH {
        static final Pattern APOSTROPHES = Pattern.compile("['`‘’ʻʼʹ]");
        static final Pattern SEPARATORS = Pattern.compile("[\\p{P}\\p{Z}\\p{Sm}\\s\\u00AD\\u200B\\u2060\\uFEFF]+");
        static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
        static final int MIN_TYPO_LENGTH = 4;
    }

    // ==================== UI MESSAGES ====================
    public static final class MESSAGES {
        public static final String PROJECT_CHEVRON = "›";
        public static final String PROJECT_COUNT = "%d projects";
        public static final String SINGLE_PROJECT = "1 project";
        public static final String PROJECT_ACCESS_STATUS = "%s  ·  %s";
        public static final String UNLOCKED = "Unlocked";
        public static final String LOCK_CREATED = "Locked ";
        public static final String LOCK_UPDATED = "Updated ";
        public static final String LOCKED_BY = "Locked by ";
        public static final String NO_PROJECTS = "No projects";
        public static final String NO_MATCHING_PROJECTS = "No matching projects";
        public static final String UNSAVED_PROJECT_CHANGES = "Save your current survey before creating or opening another project.";
        public static final String PROJECT_PANE_TITLE = "Project · %s";
        public static final String PROJECT_EDITING_STATUS = "You are currently editing this project.\nClose Ariane to unlock the project.";
        public static final String PROJECT_READ_ONLY_STATUS = "Read-only project.\nYou are not allowed to modify this project.";
        public static final String EDITING_LOCK_DESCRIPTION = "Editing lock held";
        public static final String PROJECT_READ_ONLY_ICON_DESCRIPTION = "Modification forbidden";
        public static final String RELOAD_CONTEXT_CHANGED = "Reload cancelled because the active project, survey, or connection changed.";
        // Error Messages
        public static final String UPLOAD_MESSAGE_EMPTY = "Upload message cannot be empty.";
        public static final String USER_NOT_AUTHENTICATED = "User is not authenticated. Please log in.";
        public static final String USER_NOT_AUTHENTICATED_SHORT = "User is not authenticated.";
        public static final String ERROR_LOADING_COUNTRIES = "Error loading countries: ";
        public static final String ERROR_PRE_LOADING_COUNTRIES = "Error pre-loading countries data: ";
        public static final String COUNTRIES_NOT_FOUND = "countries.json not found in resources at: ";

        // Success Messages
        public static final String SUCCESS_DEFAULT = "Success";
        public static final String ERROR_DEFAULT = "Error";
        public static final String COUNTRIES_CACHED_SUCCESS = "Successfully cached %d countries from JSON";
        public static final String OAUTH_TOKEN_SAVED = "OAuth token saved to preferences (format validated)";
        public static final String PASSWORD_SAVED = "Password saved to preferences";

        // Update Messages
        public static final String UPDATE_CHECK_STARTING = "Checking for SpeleoDB plugin updates ...";
        public static final String UPDATE_AVAILABLE = "SpeleoDB update available: v%s";
        public static final String UPDATE_NOT_AVAILABLE = "SpeleoDB plugin is up to date (v%s)";
        public static final String UPDATE_DOWNLOAD_STARTING = "Downloading SpeleoDB update v%s ...";
        public static final String UPDATE_DOWNLOAD_SUCCESS = "SpeleoDB updated to version %s";
        public static final String UPDATE_HASH_VERIFICATION_FAILED = "Update download failed: SHA256 hash verification failed";
        public static final String UPDATE_DOWNLOAD_FAILED = "Failed to download SpeleoDB update: %s";
        public static final String UPDATE_CHECK_FAILED = "Failed to check for updates: %s";
        public static final String UPDATE_INSTALL_SUCCESS = "SpeleoDB plugin updated successfully to v%s";
        public static final String UPDATE_DIALOG_TITLE = "SpeleoDB Updated";
        public static final String UPDATE_DIALOG_HEADER = "Plugin Update Successful";
        public static final String UPDATE_RESTART_WARNING = "Please restart Ariane now for the new plugin to take effect";

        // Validation Messages
        public static final String OAUTH_TOKEN_INVALID_NOT_SAVED = "Warning: Invalid OAuth token format not saved to preferences";

        // Connection Error Messages

        // Auth Error Messages
        public static final String AUTH_FAILED_STATUS = "Authentication failed with status code: ";
        public static final String PROJECT_CREATE_FAILED_STATUS = "Failed to create project with status code: ";
        public static final String PROJECT_CREATE_INVALID_RESPONSE = "Project creation response must be an unwrapped project object";
        public static final String PROJECT_LIST_FAILED_STATUS = "Failed to list projects with status code: ";
        public static final String PROJECT_DOWNLOAD_FAILED_STATUS = "Failed to download project with status code: ";
        public static final String PROJECT_UPLOAD_FAILED_STATUS = "Failed to upload project with status code: ";
        public static final String PROJECT_UPLOAD_NOT_MODIFIED = "Project not saved: no changes detected.";
        public static final String PROJECT_UPLOAD_REJECTED_EMPTY = "Cannot upload an empty project. Please add some survey data before uploading.";
        public static final String PROJECT_DOWNLOAD_UNEXPECTED_STATUS = ". Expected: 200 (success), or 422 (project empty)";
        public static final String PROJECT_DOWNLOAD_404_EMPTY = "Project exists but is empty - create empty TML file.";
        public static final String DOWNLOAD_FAILED = "Failed to download project file";
        public static final String MUTEX_ACQUIRE_FAILED_STATUS = "Failed to acquire project mutex with status code: ";
        public static final String MUTEX_RELEASE_FAILED_STATUS = "Failed to release project mutex with status code: ";
        public static final String ANNOUNCEMENTS_FETCH_FAILED_STATUS = "Failed to fetch announcements with status code: ";
        public static final String PLUGIN_RELEASES_FETCH_FAILED_STATUS = "Failed to fetch plugin releases with status code: ";
        public static final String PLUGIN_UPDATE_DOWNLOAD_FAILED_STATUS = "HTTP error when downloading plugin update: ";

        // Upload failure guidance
        public static final String UPLOAD_FAILED_RETRY = "Please try again.";
        public static final String UPLOAD_LOCK_FAILED = "SpeleoDB could not acquire the project lock. Your changes were saved locally.";
        public static final String UPLOAD_LOCK_CHECK_HINT = "Check the project lock and your write access on the SpeleoDB website, then try again.";
        public static final String UPLOAD_PROJECT_CHANGED = "The project on SpeleoDB changed after you opened it.";
        public static final String UPLOAD_REVISION_UNVERIFIED = "Ariane could not verify the current project revision on SpeleoDB.";
        public static final String UPLOAD_REOPEN_HINT = "Keep a copy of your local changes, then reopen the project from SpeleoDB before uploading.";
        public static final String CONTACT_ADMIN_HINT = "If the problem persists, contact the SpeleoDB team at contact@speleodb.org";
        public static final String UPLOAD_FALLBACK_HINT = "You can also save your project locally and upload via the website:";

        // Multipart body building errors
        public static final String ERROR_BUILDING_MULTIPART_BODY = "Error building HTTP request multipart body";
        public static final String ERROR_WRITING_MULTIPART_PART = "Error writing multipart part: ";
        public static final String ERROR_COPYING_FILE_CONTENT = "Error copying file content: ";

        // Informational Messages
        public static final String INFO_UPLOAD_IN_PROGRESS = "Uploading project… This may take ~10–15 seconds. Please wait.";
        public static final String PROJECT_NOT_MODIFIED_WITH_HINT = """
                The project was not saved because no changes were detected.

                If you did modify the project, press the save icon in Ariane
                to save your local changes, then try uploading again.""";
    }

    // ==================== UI DIALOG CONSTANTS ====================
    public static final class DIALOGS {
        // Button Text
        public static final String BUTTON_COPIED = "Copied!";
        public static final String BUTTON_COPY_FAILED = "Copy failed";
        public static final String BUTTON_COPY_LOG = "Copy log";
        public static final String BUTTON_COPY_SELECTION = "Copy selection";
        public static final String BUTTON_YES = "Yes";
        public static final String BUTTON_NO = "No";
        public static final String BUTTON_SAVE_PROJECT = "Save Project";
        public static final String BUTTON_CREATE_PROJECT = "Create project";
        public static final String BUTTON_SAVE_CHANGES = "Save Changes";
        public static final String BUTTON_CANCEL = "Cancel";
        public static final String BUTTON_CONNECT = "Connect";
        public static final String BUTTON_DISCONNECT = "Disconnect";
        public static final String BUTTON_CLOSE = "Close";
        public static final String BUTTON_GOT_IT = "Got it!";

        // Dialog Titles
        public static final String TITLE_CREATE_NEW_PROJECT = "Create New Project";
        public static final String TITLE_UPLOAD_MESSAGE_REQUIRED = "Upload Message Required";
        public static final String TITLE_SUCCESS_CELEBRATION = "Upload Successful!";
        public static final String TITLE_PROJECT_NOT_SAVED = "Project Not Saved";
        public static final String TITLE_ARIANE_SURVEY_ERROR = "Ariane cannot open this survey";
        public static final String TITLE_ARIANE_LOAD_ERROR = "Ariane editor load error";
        public static final String TITLE_PROJECT_OPEN_ERROR = "Project could not be opened";
        public static final String TITLE_DOWNLOAD_ERROR = "Project download failed";
        public static final String TITLE_IMPORT_ERROR = "Local import failed";
        public static final String ARIANE_SURVEY_SUPPORT = "Contact contact@speleodb.org for help to fix the problem and unblock Ariane.";
        public static final String DOWNLOAD_COMPLETED = "SpeleoDB downloaded the project successfully.";
        public static final String BUTTON_DISMISS = "Dismiss";
        public static final String TITLE_UNSAVED_CHANGES = "Unsaved Changes";

        // Announcement DefaultValues
        public static final String DEFAULT_ANNOUNCEMENT_TITLE = "SpeleoDB";
        public static final String DEFAULT_ANNOUNCEMENT_HEADER = "";

        // Input Labels and Prompts
        public static final String LABEL_PROJECT_NAME = "Project Name:";
        public static final String LABEL_DESCRIPTION = "Description:";
        public static final String LABEL_COUNTRY = "Country:";
        public static final String LABEL_LATITUDE = "Latitude:";
        public static final String LABEL_LONGITUDE = "Longitude:";
        public static final String ASTERISK_REQUIRED = " *";

        // Prompt Text
        public static final String PROMPT_PROJECT_NAME = "Enter project name";
        public static final String PROMPT_DESCRIPTION = "Enter project description";
        public static final String PROMPT_COUNTRY = "Select a country ...";
        public static final String PROMPT_LATITUDE = "[Optional]";
        public static final String PROMPT_LONGITUDE = "[Optional]";
        public static final String SAVE_ON_SPELEODB = "Save Project on SpeleoDB";
        public static final String SAVE_PROJECT_HEADER = "Save Current Project: `%s`";
        public static final String PROMPT_SAVE_CHANGES = "What did you change?";
        public static final String PROMPT_UPLOAD_MESSAGE = "What changed, and who worked on it?";
        public static final String PROMPT_LOAD_FROM_DISK_MESSAGE = "Describe your changes - who was involved ?";
    }

    // ==================== UI STYLING ====================
    public static final class STYLES {
        // CSS File Path
        public static final String PROJECT_STATUS_TEXT = "-fx-font-size: 13px; -fx-font-weight: bold; -fx-fill: #ff0000;";
        public static final String PROJECT_STATUS_COLOR = "#ff0000";
        public static final String MAIN_CSS_PATH = "/css/fxmlmain.css";

        public static final String BUTTON_PALETTE = "-sdb-action: %s; -sdb-action-hover: %s; -sdb-action-outline: %s;";

        // Dialog action and feedback colors
        public static final class MATERIAL_COLORS {
            public static final String PRIMARY = "#ddd6fe";
            public static final String PRIMARY_DARK = "#f5f3ff";
            public static final String SECONDARY = "#303d52";
            public static final String SECONDARY_DARK = "#42506a";
            public static final String SUCCESS = "#28634e";
            public static final String SUCCESS_DARK = "#174c3a";
            public static final String ERROR = "#943b38";
            public static final String ERROR_DARK = "#702d2b";
            public static final String WARNING = "#805315";
            public static final String WARNING_DARK = "#62400f";
            public static final String INFO = PRIMARY;
            public static final String INFO_DARK = PRIMARY_DARK;
        }

        // Colors
        public static final String COLOR_SUCCESS_BG = "#9CCC65";  // Green 400
        public static final String COLOR_ERROR_BG = "#EF5350";  // Red 400
        public static final String COLOR_MATERIAL_PRIMARY = MATERIAL_COLORS.PRIMARY;
        public static final String COLOR_MATERIAL_SURFACE = "#FFFFFF";
        public static final String COLOR_MATERIAL_ON_SURFACE = "#173f4b";
        public static final String COLOR_MATERIAL_SHADOW = "rgba(0,0,0,0.2)";

        // Debug Animation Style (highly visible for testing)
        public static final String DEBUG_ANIMATION_STYLE = "-fx-background-color: #FF6600; -fx-text-fill: white; " +
                "-fx-padding: 20 30; -fx-background-radius: 15; -fx-font-size: 20px; " +
                "-fx-font-weight: bold; -fx-border-radius: 15; " +
                "-fx-border-color: #FF4400; -fx-border-width: 3; " +
                "-fx-effect: dropshadow(three-pass-box, rgba(255,102,0,0.8), 20, 0, 0, 5); " +
                "-fx-opacity: 1.0; -fx-mouse-transparent: true;";

        // Material Design Information Dialog Style
        public static final String MATERIAL_INFO_DIALOG_STYLE =
                "-fx-background-color: " + COLOR_MATERIAL_SURFACE + "; " +
                "-fx-background-radius: 8; " +
                "-fx-effect: dropshadow(three-pass-box, " + COLOR_MATERIAL_SHADOW + ", 16, 0, 0, 8); " +
                "-fx-padding: 0;";

        public static final String MATERIAL_INFO_CONTENT_STYLE =
                "-fx-background-color: " + COLOR_MATERIAL_SURFACE + "; " +
                "-fx-background-radius: 8; " +
                "-fx-padding: 24; " +
                "-fx-spacing: 16; " +
                "-fx-pref-width: -1; " +
                "-fx-pref-height: -1;";

        public static final String SURVEY_ERROR_DETAILS = "-fx-background: white; -fx-background-color: white; -fx-padding: 0;";
        public static final String MATERIAL_INFO_TITLE_STYLE =
                "-fx-font-size: 20px; " +
                "-fx-font-weight: bold; " +
                "-fx-text-fill: " + COLOR_MATERIAL_ON_SURFACE + "; " +
                "-fx-padding: 0 0 8 0;";

        public static final String MATERIAL_INFO_TEXT_STYLE =
                "-fx-font-size: 14px; " +
                "-fx-text-fill: " + COLOR_MATERIAL_ON_SURFACE + "; " +
                "-fx-line-spacing: 6; " +
                "-fx-wrap-text: true; " +
                "-fx-padding: 8 0 8 0;";

        public static final String MATERIAL_WARNING_TEXT_STYLE =
                "-fx-font-size: 14px; " +
                "-fx-font-weight: bold; " +
                "-fx-text-fill: #F57C00; " +
                "-fx-background-color: #FFF3E0; " +
                "-fx-background-radius: 4; " +
                "-fx-padding: 12 16; " +
                "-fx-border-color: #FFB74D; " +
                "-fx-border-width: 1; " +
                "-fx-border-radius: 4; " +
                "-fx-line-spacing: 4; " +
                "-fx-wrap-text: true; " +
                "-fx-margin: 8 0 8 0;";

        public static final String MATERIAL_BUTTON_STYLE =
                "-fx-background-color: " + COLOR_MATERIAL_PRIMARY + "; " +
                "-fx-text-fill: white; " +
                "-fx-font-size: 14px; " +
                "-fx-font-weight: bold; " +
                "-fx-padding: 12 24; " +
                "-fx-background-radius: 4; " +
                "-fx-cursor: hand; " +
                "-fx-min-width: 100px; " +
                "-fx-pref-width: 100px; " +
                "-fx-effect: dropshadow(three-pass-box, rgba(25,118,210,0.3), 4, 0, 0, 2);";

        public static final String MATERIAL_BUTTON_HOVER_STYLE =
                "-fx-background-color: #1565C0; " +
                "-fx-text-fill: white; " +
                "-fx-font-size: 14px; " +
                "-fx-font-weight: bold; " +
                "-fx-padding: 12 24; " +
                "-fx-background-radius: 4; " +
                "-fx-cursor: hand; " +
                "-fx-min-width: 100px; " +
                "-fx-pref-width: 100px; " +
                "-fx-effect: dropshadow(three-pass-box, rgba(25,118,210,0.4), 6, 0, 0, 3);";

        // Required Field Style
        public static final String REQUIRED_FIELD_STYLE = "-fx-text-fill: #ff9d91;";
    }

    // ==================== UI DIMENSIONS ====================
    public static final class DIMENSIONS {
        public static final int PROJECT_STATUS_ICON_SIZE = 28;
        public static final int PROJECT_STATUS_ICON_MARGIN = 2;
        public static final int PROJECT_STATUS_TEXT_PADDING = 32;

        // Dialog Dimensions
        public static final int DIALOG_MIN_WIDTH = 500;
        public static final int DIALOG_PREF_WIDTH = 500;
        public static final int NEW_PROJECT_DIALOG_PREF_WIDTH = 400;
        public static final int INFO_DIALOG_MIN_WIDTH = 520;
        public static final int INFO_DIALOG_PREF_WIDTH = 520;
        public static final int INFO_DIALOG_MIN_HEIGHT = 140;

        // Field Dimensions
        public static final int FIELD_PREF_WIDTH = 350;
        public static final int DESCRIPTION_FIELD_ROWS = 4;

        // Layout Spacing
        public static final int DIALOG_CONTENT_SPACING = 15;
        public static final int SECTION_SPACING = 5;
        public static final int COORDINATES_SECTION_SPACING = 10;

        // Padding
        public static final int DIALOG_PADDING = 20;

        // Animation Label Dimensions
        public static final int SUCCESS_LABEL_MIN_WIDTH = 150;
        public static final int SUCCESS_LABEL_MAX_WIDTH = 800;
        public static final int ERROR_LABEL_MIN_WIDTH = 200;
        public static final int ERROR_LABEL_MAX_WIDTH = 900;

        // Font Sizes
        public static final int LABEL_FONT_SIZE = 12;
    }

    // ==================== ANIMATION TIMING ====================
    public static final class TML {
        private TML() {}
        public static final long MAX_XML_BYTES = 1024L * 1024 * 1024;
        public static final String SIZE_LIMIT = "The survey exceeds the plugin's %d-byte processing limit.";
        public static final String INVALID_PROJECT_ID = "The project ID is not a valid working filename.";
        public static final String LEGACY_ROOT = "DataSetTopo";
        public static final String ROOT = "CaveFile";
        public static final String DATA = "Data";
        public static final String RECORD = "SurveyData";
        public static final String TYPE = "Type";
        public static final String START = "START";
        public static final String INVALID = "Ariane cannot read the survey data in this TML.";
        public static final String MISSING_START = "Ariane needs a start station to draw the survey map. This file has no station with Type=START.";
        public static final String FAILED = "FAILED";
        public static final String HOST_FAILURE = "Ariane reported that the survey could not be opened.";
        public static final String UNCONFIRMED = "Ariane has not confirmed the load. The active survey is uncertain.";
        public static final String BUSY = "Ariane is still processing the previous load.";
        public static final String ALTERNATE_SUFFIX = "-alternate.tml";
    }

    public static final class TIMINGS {
        public static final int SURVEY_LOAD_TIMEOUT_SECONDS = 10;
        public static final int FADE_IN_DURATION_MILLIS = 400;
        public static final int SUCCESS_CELEBRATION_AUTO_CLOSE_SECONDS = 5;
        public static final int COPY_FEEDBACK_SECONDS = 2;
        public static final int INFO_POPUP_DELAY_SECONDS = 3;
        public static final int REDRAW_DELAY_MILLIS = 1000;
        public static final int REDRAW_DELAY_MILLIS_2 = 1500;
        public static final int CENTER_VIEW_DELAY_MILLIS = 1000;

        // File stability detection with exponential backoff (for waiting on async file writes).
        // Poll sequence: 50, 100, 200, 400, 800, 1000, 1000… ms (doubles until capped).
        public static final int FILE_STABILITY_INITIAL_BACKOFF_MILLIS = 50;
        public static final int FILE_STABILITY_MAX_BACKOFF_MILLIS = 1000;
        public static final int FILE_STABILITY_TIMEOUT_MILLIS = 10000;
    }

    // ==================== DEBUG & SYSTEM PROPERTIES ====================
    public static final class DEBUG {
        public static final String COUNTRIES_LOADER_THREAD_NAME = "CountriesLoader";
        public static final String SPELEODB_WORKER_THREAD_NAME = "SpeleoDB-Worker";
        // Toggle for verbose JavaFX event logging across scenes (disabled by default)
        public static final boolean ENABLE_FX_EVENT_LOGGER = false;
    }

    // ==================== JSON FIELD NAMES ====================
    public static final class JSON_FIELDS {
        public static final String COMMIT_COUNT = "commit_count";
        public static final String COUNTRY = "country";
        public static final String DESCRIPTION = "description";
        public static final String DETAIL = "detail";
        public static final String EMAIL = "email";
        public static final String ERROR = "error";
        public static final String ERRORS = "errors";
        public static final String EXPIRES_AT = "expiracy_date";
        public static final String FILE_KEY = "artifact";
        public static final String HEADER = "header";
        public static final String HEXSHA = "hexsha";
        public static final String ID = "id";
        public static final String IS_ACTIVE = "is_active";
        public static final String LATEST_COMMIT = "latest_commit";
        public static final String LATITUDE = "latitude";
        public static final String LONGITUDE = "longitude";
        public static final String MESSAGE = "message";
        public static final String NAME = "name";
        public static final String ACTIVE_MUTEX = "active_mutex";
        public static final String USER = "user";
        public static final String CREATION_DATE = "creation_date";
        public static final String MODIFIED_DATE = "modified_date";
        public static final String NON_FIELD_ERRORS = "non_field_errors";
        public static final String PASSWORD = "password";
        public static final String PERMISSION = "permission";
        public static final String PERMISSION_WEB_VIEWER = "WEB_VIEWER";
        public static final String PROJECT = "project";
        public static final String PROJECT_TYPE = "type";
        public static final String SOFTWARE = "software";
        public static final String TITLE = "title";
        public static final String TOKEN = "token";
        public static final String UUID = "uuid";
        public static final String VERSION = "version";
        // Plugin release fields
        public static final String CHANGELOG = "changelog";
        public static final String DOWNLOAD_URL = "download_url";
        public static final String MAX_SOFTWARE_VERSION = "max_software_version";
        public static final String MIN_SOFTWARE_VERSION = "min_software_version";
        public static final String OPERATING_SYSTEM = "operating_system";
        public static final String PLUGIN_VERSION = "plugin_version";
        public static final String SHA256_HASH = "sha256_hash";
    }

    // ==================== UI ICONS & SYMBOLS ====================
    public static final class ICONS {
        // A 60px circle with a diagonal slash, rendered as a vector for consistent platform support.
        public static final String EDITING_LOCK_PATH = "M5 12 H7 V8 A7 7 0 0 1 21 8 V12 H23 V27 H5 Z "
                + "M10 12 H18 V8 A4 4 0 0 0 10 8 Z M13 18 V23 H15 V18 Z";
        public static final String FORBIDDEN_PATH = "M14 0 A14 14 0 1 0 14 28 A14 14 0 1 0 14 0 Z "
            + "M14 3 A11 11 0 1 1 14 25 A11 11 0 1 1 14 3 Z "
            + "M5 3 L25 23 L23 25 L3 5 Z";
        public static final String SUCCESS_CHECKMARK = "✅ ";
        public static final String ERROR_X = "❌ ";
    }

    // ==================== DEFAULT BUTTON TYPES ====================
    public static final class BUTTON_TYPES {
        public static final ButtonType FAST_GOT_IT = new ButtonType(DIALOGS.BUTTON_GOT_IT, ButtonType.OK.getButtonData());
    }

    // ==================== MISC CONSTANTS ====================
    public static final class MISC {
        public static final String PROJECT_DATA_FORMAT = "ProjectData{name='%s', description='%s', countryCode='%s', latitude='%s', longitude='%s'}";
    }
}
