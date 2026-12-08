package org.speleodb.ariane.plugin.speleodb;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.cavelib.api.CaveSurveyInterface;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TIMINGS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TML;

/** Serializes host LOAD commands. Only the FX thread installs and finishes a request. */
final class ArianeSurveyLoader {
    static final class HostFailure extends IOException {
        private static final long serialVersionUID = 1L;

        HostFailure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private volatile Request pending;
    private volatile boolean uncertain;
    private boolean legacyCompletion;
    private volatile CaveSurveyInterface confirmedSurvey;
    private final long timeoutMillis;

    ArianeSurveyLoader() {
        this(TimeUnit.SECONDS.toMillis(TIMINGS.SURVEY_LOAD_TIMEOUT_SECONDS));
    }

    ArianeSurveyLoader(long timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    boolean awaitingHost() {
        return pending != null;
    }

    boolean allowsWrites() {
        return pending == null && !uncertain;
    }

    @SuppressWarnings("ReferenceEquality")
    boolean canEdit(SpeleoDBPlugin plugin) {
        CaveSurveyInterface survey = confirmedSurvey;
        return allowsWrites() && (survey == null || survey == plugin.getSurvey());
    }

    CaveSurveyInterface confirmedSurvey() {
        return confirmedSurvey;
    }

    void load(SpeleoDBPlugin plugin, File file, BooleanSupplier contextValid) throws Exception {
        if (file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(SpeleoDBConstants.PATHS.TML_FILE_EXTENSION)) {
            TmlSurveyFile.validate(file.toPath());
        }
        var result = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            if (result.isDone()) {
                return;
            }
            try {
                if (pending != null) {
                    throw new IllegalStateException(TML.BUSY);
                }
                if (!contextValid.getAsBoolean()) {
                    throw new IllegalStateException(SpeleoDBConstants.MESSAGES.RELOAD_CONTEXT_CHANGED);
                }
                // A context check may have opened a dialog while the worker timed out.
                if (!result.isDone()) {
                    new Request(plugin, result).start(file);
                }
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        try {
            result.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            var failure = new HostFailure(TML.UNCONFIRMED, e);
            if (result.completeExceptionally(failure)) {
                throw failure;
            }
            // The host completed between the timed wait and timeout notification.
            result.get();
        } catch (InterruptedException e) {
            result.completeExceptionally(e);
            Thread.currentThread().interrupt();
            throw e;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
    }

    /** An older host may unwind its FX load handler without sending a reply. */
    void hostLoadThrew(Throwable error) {
        Request request = pending;
        if (request == null || !Platform.isFxApplicationThread()) {
            return;
        }
        boolean knownLoadCallback = false;
        boolean pluginCallback = false;
        boolean fileLoad = false;
        for (StackTraceElement frame : error.getStackTrace()) {
            if ("com.arianesline.ariane.controller.MainController".equals(frame.getClassName())) {
                knownLoadCallback |= "lambda$updateUIforPlugin$3".equals(frame.getMethodName());
                fileLoad |= "loadArianeFile".equals(frame.getMethodName());
                pluginCallback |= frame.getMethodName().startsWith("lambda$updateUIforPlugin$");
            }
        }
        if (knownLoadCallback || (pluginCallback && fileLoad)) {
            String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            request.abort(new HostFailure(detail, error));
        }
    }

    private final class Request {
        private final SpeleoDBPlugin plugin;
        private final CompletableFuture<Void> result;
        private final File previousFile;
        private final CaveSurveyInterface previousSurvey;
        private final ChangeListener<String> reply = (property, before, after) -> onReply(after);

        Request(SpeleoDBPlugin plugin, CompletableFuture<Void> result) {
            this.plugin = plugin;
            this.result = result;
            previousFile = plugin.getSurveyFile();
            previousSurvey = plugin.getSurvey();
        }

        void start(File file) throws HostFailure {
            var command = plugin.getCommandProperty();
            if (DataServerCommands.LOAD.name().equals(command.get()) && !legacyCompletion) {
                throw new HostFailure(TML.UNCONFIRMED, null);
            }
            pending = this;
            try {
                if (DataServerCommands.LOAD.name().equals(command.get())) {
                    // Re-arm the change listener after a confirmed survey-only completion.
                    command.set(DataServerCommands.DONE.name());
                }
                legacyCompletion = false;
                plugin.setSurvey(null);
                plugin.setSurveyFile(file);
                command.addListener(reply);
                plugin.onLoadSurveyAvailable(() -> Platform.runLater(this::surveyAvailable));
                command.set(DataServerCommands.LOAD.name());
                surveyAvailable(); // Includes hosts that complete synchronously.
            } catch (RuntimeException e) {
                abort(e);
            }
        }

        void surveyAvailable() {
            if (pending == this && plugin.getSurvey() != null) {
                confirmedSurvey = plugin.getSurvey();
                legacyCompletion = DataServerCommands.LOAD.name().equals(plugin.getCommandProperty().get());
                uncertain = result.isDone();
                detach();
                if (!result.complete(null)) {
                    uncertain = true;
                }
            }
        }

        private void onReply(String value) {
            if (pending != this) {
                return;
            }
            if (DataServerCommands.DONE.name().equals(value)) {
                surveyAvailable();
            } else if (TML.FAILED.equals(value) || (value != null && value.startsWith(TML.FAILED + ":"))) {
                uncertain = true; // The command alone cannot attest to editor rollback.
                detach();
                plugin.setSurveyFile(previousFile);
                plugin.setSurvey(previousSurvey);
                String detail = value.substring(TML.FAILED.length()).strip();
                result.completeExceptionally(new HostFailure(detail.isEmpty() ? TML.HOST_FAILURE
                        : TML.HOST_FAILURE + " " + detail.substring(1).strip(), null));
            }
        }

        private void abort(Throwable cause) {
            if (pending == this) {
                uncertain = true;
                detach();
                if (DataServerCommands.LOAD.name().equals(plugin.getCommandProperty().get())) {
                    // The host handler has unwound. Mark this known failure as terminal.
                    plugin.getCommandProperty().set(TML.FAILED);
                }
                result.completeExceptionally(cause);
            }
        }

        private void detach() {
            plugin.getCommandProperty().removeListener(reply);
            plugin.onLoadSurveyAvailable(null);
            pending = null;
        }
    }
}
