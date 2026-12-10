package org.speleodb.ariane.plugin.speleodb;

import java.util.Optional;
import java.util.function.Consumer;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DIALOGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.DIMENSIONS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.MESSAGES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.STYLES;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.STYLES.MATERIAL_COLORS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TIMINGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.UPLOAD;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TextFormatter;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Centralized modal management for SpeleoDB plugin with Material Design styling.
 * Provides consistent modal dialogs throughout the application.
 */
public class SpeleoDBModals {

    // Pre-warmed modal instances for performance
    // Removed dialog instance reuse to avoid carrying window state between shows

    private static final SpeleoDBLogger logger = SpeleoDBLogger.getInstance();

    /**
     * Pre-warms modal system for instant display performance.
     * Should be called during application initialization.
     */
    private static volatile boolean cssPreWarmed = false;
    public static void preWarmModalSystem() {
        if (cssPreWarmed) return;
        Platform.runLater(() -> {
            try {
                // Preload CSS once so subsequent dialogs don't pay parsing cost
                Dialog<Void> d = new Dialog<>();
                DialogPane pane = d.getDialogPane();
                applyMaterialDesignStyling(pane);
                cssPreWarmed = true;
                logger.debug("Modal CSS pre-warmed");
            } catch (Exception e) {
                logger.warn("Failed to pre-warm modal CSS: " + e.getMessage());
            }
        });
    }

    /**
     * Shows a Material Design styled confirmation dialog.
     *
     * @param title the dialog title
     * @param message the confirmation message
     * @param positiveText text for the positive button (e.g., "Yes", "OK")
     * @param negativeText text for the negative button (e.g., "No", "Cancel")
     * @return true if positive button clicked, false otherwise
     */
    public static boolean showConfirmation(String title, String message, String positiveText, String negativeText) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Must be called on JavaFX Application Thread");
        }

        Alert alert = createBaseAlert(Alert.AlertType.CONFIRMATION, title);

        VBox content = new VBox(16);
        content.setPadding(new Insets(24));
        content.getStyleClass().add("material-dialog-content-simple");

        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("material-dialog-message");
        messageLabel.setWrapText(true);
        messageLabel.setPrefWidth(Region.USE_COMPUTED_SIZE);
        messageLabel.setMaxWidth(450);
        messageLabel.setMinHeight(Region.USE_PREF_SIZE);

        content.getChildren().add(messageLabel);
        alert.getDialogPane().setContent(content);

        DialogPane dialogPane = alert.getDialogPane();
        dialogPane.setMinWidth(550);
        dialogPane.setPrefWidth(600);
        dialogPane.setMaxWidth(750);
        dialogPane.setMinHeight(160);
        dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
        applySimpleDialogStyle(dialogPane);

        // Set button types - using JavaFX's built-in system for reliability
        ButtonType positiveButton = new ButtonType(positiveText, ButtonBar.ButtonData.OK_DONE);
        ButtonType negativeButton = new ButtonType(negativeText, ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(positiveButton, negativeButton);

        // Apply proper button centering and styling
        Platform.runLater(() -> {
            // Style the buttons with identical sizes
            Button posBtn = (Button) alert.getDialogPane().lookupButton(positiveButton);
            Button negBtn = (Button) alert.getDialogPane().lookupButton(negativeButton);

            if (posBtn != null && negBtn != null) {
                // Make buttons identical size - use the larger text width
                String longerText = positiveText.length() > negativeText.length() ? positiveText : negativeText;
                double maxTextWidth = calculateTextWidth(longerText, true);
                int buttonWidth = Math.max(180, (int)(maxTextWidth + 80)); // Increased minimum to 180px and padding to 80px

                // Apply identical styling to both buttons
                applyIdenticalButton(posBtn, MATERIAL_COLORS.INFO, MATERIAL_COLORS.INFO_DARK, buttonWidth);
                applyIdenticalButton(negBtn, MATERIAL_COLORS.SECONDARY, MATERIAL_COLORS.SECONDARY_DARK, buttonWidth);
            }

            // Fix button centering across full modal width

        });

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == positiveButton;
    }

    /**
     * Shows a Material Design styled information dialog.
     *
     * @param title the dialog title
     * @param message the information message
     */
    public static void showInfo(String title, String message) {
        showStyledAlert(Alert.AlertType.INFORMATION, title, message, MATERIAL_COLORS.INFO, MATERIAL_COLORS.INFO_DARK);
    }

    /**
     * Shows an optimized lock failure dialog with wider layout for long content.
     * Uses the same styling as showInfo but with performance optimizations and wider layout.
     *
     * @param title the dialog title
     * @param message the lock failure message (can contain long user emails)
     */
    public static void showLockFailure(String title, String message) {
        showWideStyledAlert(Alert.AlertType.INFORMATION, title, message, MATERIAL_COLORS.INFO, MATERIAL_COLORS.INFO_DARK);
    }

    /**
     * Shows a Material Design styled error dialog.
     *
     * @param title the dialog title
     * @param message the error message
     */
    public static void showError(String title, String message) {
        showSimpleAlert(Alert.AlertType.ERROR, title, message, MATERIAL_COLORS.ERROR, MATERIAL_COLORS.ERROR_DARK);
    }

    /** A survey failure stays on the editor's display until the user dismisses it. */
    public static void showSurveyError(String title, String message) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showSurveyError(title, message));
            return;
        }
        Alert alert = createBaseAlert(Alert.AlertType.ERROR, title);
        DialogPane pane = alert.getDialogPane();
        applySimpleDialogStyle(pane);
        pane.setGraphic(null);
        pane.setPrefWidth(DIMENSIONS.DIALOG_PREF_WIDTH);

        Label detail = new Label(message);
        detail.getStyleClass().add("dialog-message");
        detail.setWrapText(true);
        detail.setMinHeight(Region.USE_PREF_SIZE);
        Window owner = alert.getOwner();
        Screen display = owner == null ? Screen.getPrimary() : Screen.getScreensForRectangle(
                owner.getX() + owner.getWidth() / 2, owner.getY() + owner.getHeight() / 2, 1, 1)
                .stream().findFirst().orElse(Screen.getPrimary());
        var bounds = display.getVisualBounds();
        ScrollPane details = new ScrollPane(detail);
        details.setFitToWidth(true);
        details.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        details.setMaxHeight(bounds.getHeight() / 2);
        VBox content = new VBox(details);
        content.getStyleClass().add("dialog-content");
        pane.setContent(content);

        ButtonType dismiss = new ButtonType(DIALOGS.BUTTON_DISMISS, ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(dismiss);
        applyPerfectMaterialButton((Button) pane.lookupButton(dismiss), MATERIAL_COLORS.ERROR, MATERIAL_COLORS.ERROR_DARK);

        alert.setOnShown(event -> Platform.runLater(() -> {
            if (!alert.isShowing()) {
                return;
            }
            pane.applyCss();
            pane.layout();
            double textHeight = detail.prefHeight(details.getViewportBounds().getWidth());
            details.setPrefViewportHeight(Math.min(Math.ceil(textHeight), details.getMaxHeight()));
            pane.getScene().getWindow().sizeToScene();
            alert.setX(bounds.getMinX() + (bounds.getWidth() - alert.getWidth()) / 2);
            alert.setY(bounds.getMinY() + (bounds.getHeight() - alert.getHeight()) / 2);
        }));
        alert.showAndWait();
    }

    /**
     * Shows a Material Design styled error dialog with a clickable hyperlink.
     * The link opens in the user's default browser.
     *
     * @param title the dialog title
     * @param message the error message (displayed above the link)
     * @param linkUrl the URL to display as a clickable hyperlink
     */
    public static void showErrorWithLink(String title, String message, String linkUrl) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showErrorWithLink(title, message, linkUrl));
            return;
        }

        Alert alert = createBaseAlert(Alert.AlertType.ERROR, title);

        VBox content = new VBox(12);
        content.setPadding(new Insets(24));
        content.getStyleClass().add("material-dialog-content-simple");

        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("material-dialog-message");
        messageLabel.setWrapText(true);
        messageLabel.setPrefWidth(Region.USE_COMPUTED_SIZE);
        messageLabel.setMaxWidth(550);
        messageLabel.setMinHeight(Region.USE_PREF_SIZE);

        Hyperlink link = new Hyperlink(linkUrl);
        link.setStyle("-fx-font-size: 13px; -fx-text-fill: " + MATERIAL_COLORS.PRIMARY + ";");
        link.setWrapText(true);
        link.setMaxWidth(550);
        link.setOnAction(e -> {
            try {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(linkUrl));
            } catch (Exception ex) {
                logger.warn("Failed to open URL: " + ex.getMessage());
            }
        });

        content.getChildren().addAll(messageLabel, link);
        alert.getDialogPane().setContent(content);

        DialogPane dialogPane = alert.getDialogPane();
        dialogPane.setMinWidth(400);
        dialogPane.setPrefWidth(Region.USE_COMPUTED_SIZE);
        dialogPane.setMaxWidth(650);
        dialogPane.setMinHeight(200);
        dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
        applySimpleDialogStyle(dialogPane);

        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(okButton);

        Platform.runLater(() -> {
            Button btn = (Button) alert.getDialogPane().lookupButton(okButton);
            if (btn != null) {
                applyIdenticalButton(btn, MATERIAL_COLORS.ERROR, MATERIAL_COLORS.ERROR_DARK, 140);
            }

        });

        alert.showAndWait();
    }

    /**
     * Shows a Material Design styled warning dialog.
     *
     * @param title the dialog title
     * @param message the warning message
     */
    public static void showWarning(String title, String message) {
        showSimpleAlert(Alert.AlertType.WARNING, title, message, MATERIAL_COLORS.WARNING, MATERIAL_COLORS.WARNING_DARK);
    }

    /**
     * Shared implementation for simple single-button alert dialogs (error, warning).
     */
    private static void showSimpleAlert(Alert.AlertType type, String title, String message,
                                        String color, String colorDark) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showSimpleAlert(type, title, message, color, colorDark));
            return;
        }

        Alert alert = createBaseAlert(type, title);

        VBox content = new VBox(16);
        content.setPadding(new Insets(24));
        content.getStyleClass().add("material-dialog-content-simple");

        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("material-dialog-message");
        messageLabel.setWrapText(true);
        messageLabel.setPrefWidth(Region.USE_COMPUTED_SIZE);
        messageLabel.setMaxWidth(500);
        messageLabel.setMinHeight(Region.USE_PREF_SIZE);

        content.getChildren().add(messageLabel);
        alert.getDialogPane().setContent(content);

        DialogPane dialogPane = alert.getDialogPane();
        dialogPane.setMinWidth(280);
        dialogPane.setPrefWidth(Region.USE_COMPUTED_SIZE);
        dialogPane.setMaxWidth(550);
        dialogPane.setMinHeight(160);
        dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
        applySimpleDialogStyle(dialogPane);

        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(okButton);

        Platform.runLater(() -> {
            Button btn = (Button) alert.getDialogPane().lookupButton(okButton);
            if (btn != null) {
                applyIdenticalButton(btn, color, colorDark, 140);
            }

        });

        alert.showAndWait();
    }

    /**
     * Shows a Material Design styled input dialog for entering text.
     *
     * @param title the dialog title
     * @param header the header text
     * @param prompt the input field prompt text
     * @param defaultValue the default value (can be null)
     * @param onSave callback when save is clicked with the entered text
     * @param onCancel callback when cancel is clicked
     */
    public static void showInputDialog(String title, String header, String prompt, String defaultValue,
                                     Consumer<String> onSave, Runnable onCancel) {
        showInputDialog(title, header, prompt, defaultValue, onSave, onCancel, false);
    }

    static void showCommitMessageDialog(String projectName, String prompt, Consumer<String> onSave, Runnable onCancel) {
        showInputDialog(DIALOGS.SAVE_ON_SPELEODB, DIALOGS.SAVE_PROJECT_HEADER.formatted(projectName),
                prompt, "", onSave, onCancel, true);
    }

    private static void showInputDialog(String title, String header, String prompt, String defaultValue,
            Consumer<String> onSave, Runnable onCancel, boolean commitMessage) {
        // Always create a fresh Dialog instance to avoid carrying over window state
        Dialog<String> dialog = new Dialog<>();
        dialog.setResizable(false);
        Window owner = findOwnerWindow();
        if (owner != null) {
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
        }

        // CRITICAL: Clear any existing button types to prevent duplication
        dialog.getDialogPane().getButtonTypes().clear();

        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setResizable(true);

        // Create content
        VBox content = new VBox(DIMENSIONS.DIALOG_CONTENT_SPACING);
        content.setPadding(new Insets(DIMENSIONS.DIALOG_PADDING));
        content.getStyleClass().add("dialog-content");

        // Header label
        Label headerLabel = new Label(header);
        headerLabel.getStyleClass().add("dialog-title");

        // Input field
        TextInputControl inputField;
        if (commitMessage) {
            TextArea message = new TextArea(defaultValue);
            message.setPrefRowCount(2);
            message.setWrapText(true);
            Label counter = new Label();
            configureCommitMessageInput(message, counter);
            content.getChildren().addAll(headerLabel, message, counter);
            inputField = message;
        } else {
            TextField field = new TextField(defaultValue);
            field.setPrefColumnCount(50);
            content.getChildren().addAll(headerLabel, field);
            inputField = field;
        }
        inputField.setPromptText(prompt);
        inputField.setMaxWidth(Double.MAX_VALUE);

        // Set content
        dialog.getDialogPane().setContent(content);

        DialogPane dialogPane = dialog.getDialogPane();

        // Apply size constraints to match other modals but wider for text input
        dialogPane.setMinWidth(500); // Wider minimum for text field
        dialogPane.setPrefWidth(550); // Preferred width
        dialogPane.setMaxWidth(600); // Allow slightly wider for long text
        dialogPane.setMinHeight(180); // Reasonable height for input dialog
        dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);

        applySimpleDialogStyle(dialogPane);

        // Add buttons using JavaFX's built-in system
        ButtonType saveButton = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButton, cancelButton);

        // Handle result
        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == saveButton) {
                return commitMessage ? CommitMessage.normalize(inputField.getText()) : inputField.getText();
            }
            return null;
        });

        // Apply proper button styling and centering
        Platform.runLater(() -> {
            Button saveBtn = (Button) dialog.getDialogPane().lookupButton(saveButton);
            Button cancelBtn = (Button) dialog.getDialogPane().lookupButton(cancelButton);

            if (saveBtn != null && cancelBtn != null) {
                String saveText = saveBtn.getText();
                String cancelText = cancelBtn.getText();
                String longerText = saveText.length() >= cancelText.length() ? saveText : cancelText;
                double maxTextWidth = calculateTextWidth(longerText, true);
                int buttonWidth = Math.max(140, (int)(maxTextWidth + 50));

                // Apply identical styling
                applyIdenticalButton(saveBtn, MATERIAL_COLORS.PRIMARY, MATERIAL_COLORS.PRIMARY_DARK, buttonWidth);
                applyIdenticalButton(cancelBtn, MATERIAL_COLORS.SECONDARY, MATERIAL_COLORS.SECONDARY_DARK, buttonWidth);

                // Allow Enter key to trigger Save
                inputField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                    if (event.getCode() == KeyCode.ENTER && !event.isShiftDown()) {
                        event.consume();
                        saveBtn.fire();
                    }
                });
            }

        });

        // Focus input field
        Platform.runLater(inputField::requestFocus);

        Optional<String> result = dialog.showAndWait();

        if (result.isPresent()) {
            if (onSave != null) {
                onSave.accept(result.get());
            }
        } else {
            if (onCancel != null) {
                onCancel.run();
            }
        }
    }

    static void configureCommitMessageInput(TextArea input, Label counter) {
        counter.setWrapText(true);
        input.textProperty().subscribe(current ->
                counter.setText(UPLOAD.MESSAGE_COUNT.formatted(CommitMessage.length(current))));
        input.setTextFormatter(new TextFormatter<>(change -> {
            if (change.isContentChange() && CommitMessage.length(change.getControlNewText()) > UPLOAD.MAX_MESSAGE_LENGTH) {
                counter.setText(UPLOAD.MESSAGE_TOO_LONG);
                return null;
            }
            return change;
        }));
    }

    /**
     * Shows a save modal dialog when Ctrl+S / Cmd+S is pressed.
     */
    public static void showSaveModal(String projectName, Consumer<String> uploadCallback, AnchorPane speleoDBAnchorPane) {

        showCommitMessageDialog(projectName, DIALOGS.PROMPT_SAVE_CHANGES,
            message -> {
                if (message.isEmpty()) {
                    logger.info(MESSAGES.UPLOAD_MESSAGE_EMPTY);
                    SpeleoDBModals.showError(DIALOGS.TITLE_UPLOAD_MESSAGE_REQUIRED, MESSAGES.UPLOAD_MESSAGE_EMPTY);
                    SpeleoDBTooltips.showError();
                } else {
                    uploadCallback.accept(message);
                }
            },
            () -> {
                // User cancelled
                logger.debug("User cancelled save dialog");
            }
        );
    }

    /**
     * Shows a Material Design styled success celebration dialog with animation.
     *
     * @param gifPath path to the success GIF (optional)
     * @param onClose callback when dialog closes
     * @param owner the owner window
     */
    public static void showSuccessCelebration(String gifPath, Runnable onClose, Window owner) {
        try {
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle(DIALOGS.TITLE_SUCCESS_CELEBRATION);
            dialog.setHeaderText(null);
            dialog.setResizable(false);

            DialogPane dialogPane = dialog.getDialogPane();

            // Create content first to determine size based on GIF
            VBox content = new VBox(10);
            content.setAlignment(Pos.CENTER);
            content.getStyleClass().add("dialog-content");

            // Calculate dialog dimensions with guaranteed button space
            final int GUARANTEED_BUTTON_AREA_HEIGHT = 80; // Reserve 80px for buttons

            if (gifPath != null) {
                try {
                    Image gifImage = new Image(SpeleoDBModals.class.getResourceAsStream(gifPath));
                    ImageView gifView = new ImageView(gifImage);
                    gifView.setPreserveRatio(true);

                    // Calculate appropriate size based on actual image dimensions
                    double imageWidth = gifImage.getWidth();
                    double imageHeight = gifImage.getHeight();
                    double maxWidth = 700; // Reasonable max width for success dialogs
                    double maxHeight = 400; // Reduced to leave space for buttons

                    // Scale to fit within max bounds while preserving ratio
                    double scale = Math.min(maxWidth / imageWidth, maxHeight / imageHeight);
                    if (scale > 1.0) scale = 1.0; // Don't upscale

                    double fitWidth = imageWidth * scale;
                    double fitHeight = imageHeight * scale;

                    gifView.setFitWidth(fitWidth);
                    gifView.setFitHeight(fitHeight);
                    content.getChildren().add(gifView);

                    // Set dialog size with guaranteed button space
                    dialogPane.setMinWidth(Math.max(560, fitWidth + 120)); // Wider baseline and extra side margin
                    dialogPane.setPrefWidth(Region.USE_COMPUTED_SIZE);
                    dialogPane.setMaxWidth(fitWidth + 120); // Max based on content with padding
                    dialogPane.setMinHeight(Math.max(200, fitHeight + GUARANTEED_BUTTON_AREA_HEIGHT + 60)); // Guaranteed space
                    dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
                    dialogPane.setMaxHeight(fitHeight + GUARANTEED_BUTTON_AREA_HEIGHT + 100); // Extra space for safety

                } catch (Exception e) {
                    logger.error("Failed to load celebration GIF", e);
                    addFallbackSuccessContent(content);
                    // Use dynamic sizing for fallback content with guaranteed button space
                    dialogPane.setMinWidth(560);
                    dialogPane.setPrefWidth(Region.USE_COMPUTED_SIZE);
                    dialogPane.setMaxWidth(680); // More generous max for text-only success
                    dialogPane.setMinHeight(200 + GUARANTEED_BUTTON_AREA_HEIGHT);
                    dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
                    dialogPane.setMaxHeight(300 + GUARANTEED_BUTTON_AREA_HEIGHT);
                }
            } else {
                addFallbackSuccessContent(content);
                // Use dynamic sizing for fallback content with guaranteed button space
                dialogPane.setMinWidth(560);
                dialogPane.setPrefWidth(Region.USE_COMPUTED_SIZE);
                dialogPane.setMaxWidth(680); // More generous max for text-only success
                dialogPane.setMinHeight(200 + GUARANTEED_BUTTON_AREA_HEIGHT);
                dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
                dialogPane.setMaxHeight(300 + GUARANTEED_BUTTON_AREA_HEIGHT);
            }

            // Apply Material Design styling
            applyDialogTheme(dialogPane);
            dialogPane.setContent(content);

            // Add buttons using JavaFX's built-in system
            ButtonType closeButton = new ButtonType(DIALOGS.BUTTON_CLOSE, ButtonBar.ButtonData.OK_DONE);
            ButtonType dontShowAgainButton = new ButtonType("Do not show again", ButtonBar.ButtonData.LEFT);
            dialog.getDialogPane().getButtonTypes().addAll(closeButton, dontShowAgainButton);

            // Apply proper button styling and centering
            Platform.runLater(() -> {
                Button btn = (Button) dialog.getDialogPane().lookupButton(closeButton);
                if (btn != null) {
                    // styled below after we compute a shared width
                }
                Button suppressBtn = (Button) dialog.getDialogPane().lookupButton(dontShowAgainButton);
                if (suppressBtn != null) {
                    // styled below after we compute a shared width
                }
                // Compute a shared width based on the longer label text
                String longerText = "Do not show again".length() > DIALOGS.BUTTON_CLOSE.length() ?
                        "Do not show again" : DIALOGS.BUTTON_CLOSE;
                int sharedWidth = Math.max(140, (int)(calculateTextWidth(longerText, true) + 40));

                if (btn != null) {
                    applyIdenticalButton(btn, MATERIAL_COLORS.SUCCESS, MATERIAL_COLORS.SUCCESS_DARK, sharedWidth);
                }
                if (suppressBtn != null) {
                    applyIdenticalButton(suppressBtn, MATERIAL_COLORS.SECONDARY, MATERIAL_COLORS.SECONDARY_DARK, sharedWidth);
                }


            });

            // Auto-close timer
            Timeline autoClose = new Timeline(
                new KeyFrame(
                    Duration.seconds(TIMINGS.SUCCESS_CELEBRATION_AUTO_CLOSE_SECONDS),
                    e -> dialog.close()
                )
            );
            autoClose.play();

            // Set owner
            if (owner != null) {
                dialog.initOwner(owner);
            }

            // Handle close and suppression
            dialog.setResultConverter(buttonType -> buttonType);
            dialog.setOnHidden(e -> {
                autoClose.stop();
                ButtonType resultType = dialog.getResult();
                if (resultType == dontShowAgainButton) {
                    try {
                        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(SpeleoDBController.class);
                        prefs.putBoolean(SpeleoDBConstants.PREFERENCES.PREF_SUPPRESS_SUCCESS_GIF, true);
                    } catch (Exception ex) {
                        logger.debug("Failed to save GIF suppression preference: " + ex.getMessage());
                    }
                }
                if (onClose != null) {
                    onClose.run();
                }
            });

            // Fade in animation
            dialogPane.setOpacity(0);
            dialog.show();

            FadeTransition fadeIn = new FadeTransition(Duration.millis(300), dialogPane);
            fadeIn.setFromValue(0);
            fadeIn.setToValue(1);
            fadeIn.play();

        } catch (Exception e) {
            logger.error("Error showing success celebration", e);
            if (onClose != null) {
                onClose.run();
            }
        }
    }

    /**
     * Shows a custom Material Design dialog with full control over content.
     *
     * @param title dialog title
     * @param content custom content node
     * @param buttons array of button configurations (text, callback, style)
     * @param owner owner window
     */
    public static void showCustomDialog(String title, Node content, ButtonConfig[] buttons, Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setResizable(false);
        Window ownerWin = owner != null ? owner : findOwnerWindow();
        if (ownerWin != null) {
            dialog.initOwner(ownerWin);
            dialog.initModality(Modality.WINDOW_MODAL);
        }

        DialogPane dialogPane = dialog.getDialogPane();
        applyMaterialDesignStyling(dialogPane);

        // Set content
        dialogPane.setContent(content);

        // Add buttons
        for (ButtonConfig config : buttons) {
            ButtonType buttonType = new ButtonType(config.text, config.isDefault ?
                ButtonBar.ButtonData.OK_DONE : ButtonBar.ButtonData.LEFT);
            dialogPane.getButtonTypes().add(buttonType);

            // Style button after adding with Perfect Material Design
            Platform.runLater(() -> {
                Button btn = (Button) dialogPane.lookupButton(buttonType);
                if (btn != null) {
                    applyPerfectMaterialButton(btn, config.color, config.colorDark);
                    if (config.callback != null) {
                        btn.setOnAction(e -> {
                            config.callback.run();
                            dialog.close();
                        });
                    }
                }
            });
        }

        dialog.showAndWait();
    }

    /**
     * Configuration for custom dialog buttons
     */
    public static class ButtonConfig {
        final String text;
        final Runnable callback;
        final String color;
        final String colorDark;
        final boolean isDefault;

        public ButtonConfig(String text, Runnable callback, String color, String colorDark, boolean isDefault) {
            this.text = text;
            this.callback = callback;
            this.color = color;
            this.colorDark = colorDark;
            this.isDefault = isDefault;
        }

        public static ButtonConfig primary(String text, Runnable callback) {
            return new ButtonConfig(text, callback, MATERIAL_COLORS.PRIMARY, MATERIAL_COLORS.PRIMARY_DARK, true);
        }

        public static ButtonConfig secondary(String text, Runnable callback) {
            return new ButtonConfig(text, callback, MATERIAL_COLORS.SECONDARY, MATERIAL_COLORS.SECONDARY_DARK, false);
        }
    }

    // ==================== Helper Methods ====================

    /**
     * Shows a wide styled alert optimized for long content like user emails.
     * Same styling as showStyledAlert but with wider dimensions and reduced Platform.runLater calls.
     */
    private static void showWideStyledAlert(Alert.AlertType type, String title, String message,
                                          String color, String colorDark) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showWideStyledAlert(type, title, message, color, colorDark));
            return;
        }

        Alert alert = createBaseAlert(type, title);

        DialogPane dialogPane = alert.getDialogPane();

        // Apply standard Material Design styling first, then override widths
        applyMaterialDesignStyling(dialogPane);

        // Then override just the width dimensions for long content
        dialogPane.setMinWidth(600);
        dialogPane.setPrefWidth(650);
        dialogPane.setMaxWidth(750); // Allow expansion for very long emails

        // Create content with Material Design styling (identical to original)
        VBox content = new VBox();
        content.getStyleClass().add("dialog-content");

        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("dialog-message");
        messageLabel.setWrapText(true);
        // Use wider dimensions to accommodate long user emails, but maintain same ratio as original
        messageLabel.setMinWidth(600 - 48); // Same padding as original (48px)
        messageLabel.setPrefWidth(650 - 48);
        messageLabel.setMaxWidth(750 - 48);

        content.getChildren().add(messageLabel);
        dialogPane.setContent(content);

        // Add default button
        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(okButton);

        // Style button with same approach as original, but slightly optimized
        Platform.runLater(() -> {
            Button btn = (Button) alert.getDialogPane().lookupButton(okButton);
            if (btn != null) {
                applyPerfectMaterialButton(btn, color, colorDark);
            }
        });

        alert.showAndWait();
    }

    private static void showStyledAlert(Alert.AlertType type, String title, String message,
                                       String color, String colorDark) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showStyledAlert(type, title, message, color, colorDark));
            return;
        }

        Alert alert = createBaseAlert(type, title);

        DialogPane dialogPane = alert.getDialogPane();
        applyMaterialDesignStyling(dialogPane);

        // Create content with Material Design styling
        VBox content = new VBox();
        content.getStyleClass().add("dialog-content");

        Label messageLabel = new Label(message);
        messageLabel.getStyleClass().add("dialog-message");
        messageLabel.setWrapText(true);
        messageLabel.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH - 48);
        messageLabel.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48);
        messageLabel.setMaxWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH - 48);

        content.getChildren().add(messageLabel);
        dialogPane.setContent(content);

        // Add default button
        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(okButton);

        // Style button with Perfect Material Design
        Platform.runLater(() -> {
            Button btn = (Button) alert.getDialogPane().lookupButton(okButton);
            if (btn != null) {
                applyPerfectMaterialButton(btn, color, colorDark);
            }
        });

        alert.showAndWait();
    }

    private static void applyMaterialDesignStyling(DialogPane dialogPane) {
        dialogPane.setMinWidth(DIMENSIONS.INFO_DIALOG_MIN_WIDTH);
        dialogPane.setPrefWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH);
        dialogPane.setMaxWidth(DIMENSIONS.INFO_DIALOG_PREF_WIDTH + 100);
        dialogPane.setMinHeight(DIMENSIONS.INFO_DIALOG_MIN_HEIGHT);
        dialogPane.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogPane.setMaxHeight(600);
        applyDialogTheme(dialogPane);

        // Note: No longer applying unified button styling since we use custom button containers
    }

    /**
     * Creates a base Alert with standard owner/modality/header setup.
     */
    private static Alert createBaseAlert(Alert.AlertType type, String title) {
        Alert alert = new Alert(type);
        alert.setResizable(false);
        Window owner = findOwnerWindow();
        if (owner != null) {
            alert.initOwner(owner);
            alert.initModality(Modality.WINDOW_MODAL);
        }
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setGraphic(null);
        alert.setContentText(null);
        return alert;
    }

    /**
     * Applies the common white/shadow/header-panel style to a DialogPane.
     */
    private static void applySimpleDialogStyle(DialogPane dialogPane) {
        applyDialogTheme(dialogPane);
    }

    static void applyDialogTheme(DialogPane pane) {
        String css = SpeleoDBModals.class.getResource(STYLES.MAIN_CSS_PATH).toExternalForm();
        if (!pane.getStylesheets().contains(css)) {
            pane.getStylesheets().add(css);
        }
        if (!pane.getStyleClass().contains("sdb-dialog")) {
            pane.getStyleClass().add("sdb-dialog");
        }
    }

    /**
     * Unified Material Design button styling.
     * All other button styling methods delegate to this one.
     *
     * @param button the button to style
     * @param color base color (hex)
     * @param colorDark hover color (hex)
     * @param width fixed width in pixels
     */
    private static void applyMaterialButton(Button button, String color, String colorDark,
                                            int width) {
        if (button == null) return;

        button.setMinWidth(width);
        button.setPrefWidth(width);
        button.setMaxWidth(width);
        button.getStyleClass().add("dialog-action");
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("primary"), MATERIAL_COLORS.PRIMARY.equals(color));
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("secondary"), MATERIAL_COLORS.SECONDARY.equals(color));
        button.setStyle(STYLES.BUTTON_PALETTE.formatted(color, colorDark, convertColorToRgba(colorDark, 0.6)));
    }

    private static void applyPerfectMaterialButton(Button button, String color, String colorDark) {
        if (button == null) return;
        double textWidth = calculateTextWidth(button.getText(), true);
        int optimalWidth = Math.max(120, (int)(textWidth + 60));
        applyMaterialButton(button, color, colorDark, optimalWidth);
    }

    private static void applyIdenticalButton(Button button, String color, String colorDark, int width) {
        applyMaterialButton(button, color, colorDark, width);
    }

    private static double calculateTextWidth(String text, boolean bold) {
        if (text == null || text.isEmpty()) return 0;
        double charWidth = bold ? 11.0 : 9.5;
        return text.length() * charWidth;
    }

    private static String convertColorToRgba(String hexColor, double alpha) {
        if (hexColor.startsWith("#")) {
            try {
                int r = Integer.parseInt(hexColor.substring(1, 3), 16);
                int g = Integer.parseInt(hexColor.substring(3, 5), 16);
                int b = Integer.parseInt(hexColor.substring(5, 7), 16);
                return String.format("rgba(%d,%d,%d,%.1f)", r, g, b, alpha);
            } catch (NumberFormatException | IndexOutOfBoundsException e) {
                return "rgba(0,0,0," + alpha + ")";
            }
        }
        return hexColor;
    }

    private static void addFallbackSuccessContent(VBox content) {
        Label successLabel = new Label("🎉 Success! 🎉");
        successLabel.getStyleClass().add("success-message");
        content.getChildren().add(successLabel);
    }

    // Finds a suitable owner window for modality
    private static Window findOwnerWindow() {
        try {
            for (Window w : Window.getWindows()) {
                if (w.isFocused()) return w;
            }
            for (Window w : Window.getWindows()) {
                if (w.isShowing()) return w;
            }
        } catch (Exception e) {
            logger.debug("Could not find owner window: " + e.getMessage());
        }
        return null;
    }
}
