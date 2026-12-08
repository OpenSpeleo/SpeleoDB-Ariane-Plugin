package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import com.arianesline.cavelib.api.CaveSurveyInterface;
import javafx.application.Platform;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TML;

@DisplayName("Ariane project load recovery")
class ArianeSurveyLoaderTest {
    @TempDir Path directory;

    @Test
    @DisplayName("Host rejection preserves the error detail and the next LOAD reaches the host")
    void hostRejection() throws Exception {
        var loader = new ArianeSurveyLoader();
        var plugin = new SpeleoDBPlugin();
        var file = Files.write(directory.resolve("survey.tml"), TestFixtures.surveyArchive("")).toFile();
        var requests = new AtomicInteger();
        var valid = mock(CaveSurveyInterface.class);
        plugin.getCommandProperty().addListener((property, before, after) -> {
            if ("LOAD".equals(after)) {
                if (requests.incrementAndGet() == 1) {
                    plugin.getCommandProperty().set("FAILED: Invalid passage geometry");
                } else {
                    plugin.setSurvey(valid);
                    plugin.getCommandProperty().set("DONE");
                }
            }
        });
        try (var fx = mockStatic(Platform.class)) {
            fx.when(() -> Platform.runLater(any())).thenAnswer(call -> {
                ((Runnable) call.getArgument(0)).run();
                return null;
            });
            assertThatThrownBy(() -> loader.load(plugin, file, () -> true))
                    .isInstanceOf(IOException.class).hasMessageContaining("Invalid passage geometry");
            assertThat(loader.allowsWrites()).isFalse();
            loader.load(plugin, file, () -> true);
        }
        assertThat(requests.get()).isEqualTo(2);
        assertThat(plugin.getSurvey()).isSameAs(valid);
        assertThat(loader.allowsWrites()).isTrue();
    }

    @Test
    @DisplayName("A late legacy reply cannot complete the next load or authorize an upload")
    void lateReply() throws Exception {
        var loader = new ArianeSurveyLoader(50);
        var plugin = new SpeleoDBPlugin();
        var file = Files.write(directory.resolve("empty.tml"), TestFixtures.surveyArchive("")).toFile();
        try (var fx = mockStatic(Platform.class)) {
            fx.when(() -> Platform.runLater(any())).thenAnswer(call -> {
                ((Runnable) call.getArgument(0)).run();
                return null;
            });
            assertThatThrownBy(() -> loader.load(plugin, file, () -> true)).hasMessage(TML.UNCONFIRMED);
            assertThatThrownBy(() -> loader.load(plugin, file, () -> true)).hasMessage(TML.BUSY);
            plugin.setSurvey(mock(CaveSurveyInterface.class));
            assertThat(loader.allowsWrites()).isFalse();
            var next = mock(CaveSurveyInterface.class);
            plugin.getCommandProperty().addListener((property, before, after) -> {
                if ("LOAD".equals(after)) {
                    plugin.setSurvey(next);
                }
            });
            loader.load(plugin, file, () -> true);
            assertThat(plugin.getSurvey()).isSameAs(next);
            assertThat(loader.allowsWrites()).isTrue();
        }
    }

    @Test
    @DisplayName("An unrelated FX exception cannot abort LOAD, and an Ariane load exception reaches the caller")
    void uncaughtLegacyHostFailure() throws Exception {
        var loader = new ArianeSurveyLoader();
        var plugin = new SpeleoDBPlugin();
        var file = Files.write(directory.resolve("survey.tml"), TestFixtures.surveyArchive("")).toFile();
        var error = new IllegalArgumentException("Invalid survey reference");
        var mainController = "com.arianesline.ariane.controller.MainController";
        var loadFile = new StackTraceElement(mainController, "loadArianeFile", null, -1);
        var nativeOpen = new IllegalStateException("Native file open failed");
        nativeOpen.setStackTrace(new StackTraceElement[] {loadFile});
        error.setStackTrace(new StackTraceElement[] {loadFile,
                new StackTraceElement(mainController, "lambda$updateUIforPlugin$3", null, -1)});
        var attempts = new AtomicInteger();
        plugin.getCommandProperty().addListener((property, before, after) -> {
            if ("LOAD".equals(after) && attempts.incrementAndGet() == 1) {
                loader.hostLoadThrew(nativeOpen);
                loader.hostLoadThrew(error);
            } else if ("LOAD".equals(after)) {
                plugin.setSurvey(mock(CaveSurveyInterface.class));
            }
        });
        try (var fx = mockStatic(Platform.class)) {
            fx.when(Platform::isFxApplicationThread).thenReturn(true);
            fx.when(() -> Platform.runLater(any())).thenAnswer(call -> {
                ((Runnable) call.getArgument(0)).run();
                return null;
            });
            assertThatThrownBy(() -> loader.load(plugin, file, () -> true)).isInstanceOf(ArianeSurveyLoader.HostFailure.class)
                    .hasMessage(error.getMessage()).hasCause(error);
            assertThat(loader.allowsWrites()).isFalse();
            loader.load(plugin, file, () -> true);
            assertThat(loader.canEdit(plugin)).isTrue();
            plugin.setSurvey(mock(CaveSurveyInterface.class));
            assertThat(loader.canEdit(plugin)).isFalse();
        }
    }

    @Test
    @DisplayName("Recovery uses a fresh working filename when the host may have either file open")
    void recoveryDestination() throws IOException {
        Path first = TmlSurveyFile.destination("test", null, true);
        Path next = TmlSurveyFile.destination("test", first.toFile(), true);
        assertThat(next).isNotEqualTo(first);
        assertThat(next).isNotEqualTo(TmlSurveyFile.destination("test", null, false));
    }

    @Test
    @DisplayName("Project IDs must stay within the project cache on all platforms")
    void invalidWorkingFileNames() {
        for (String id : java.util.List.of("", ".", "..", "nested/project", "nested\\project", "C:project")) {
            assertThatThrownBy(() -> TmlSurveyFile.destination(id, null, true))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage(TML.INVALID_PROJECT_ID);
        }
    }

    @Test
    @DisplayName("The preflight stops when the expanded survey exceeds its byte budget")
    void boundedSurveyXml() throws IOException {
        Path survey = Files.write(directory.resolve("bounded.tml"), TestFixtures.surveyArchive(""));
        assertThatThrownBy(() -> TmlSurveyFile.validate(survey, 16))
                .isInstanceOf(IOException.class).hasMessageContaining("16-byte");
    }

    @Test
    @DisplayName("Rejecting an invalid import preserves the working file byte for byte")
    void preservesWorkingFile() throws Exception {
        String virtual = "<SurveyData><Name>START</Name><Type>VIRTUAL</Type></SurveyData>";
        var repaired = TestFixtures.surveyArchive("<SurveyData><Type>START</Type></SurveyData>" + virtual.repeat(4));
        Path target = Files.write(directory.resolve("working.tml"), repaired);
        TmlSurveyFile.validate(target);
        try (var input = new java.io.ByteArrayInputStream(TestFixtures.surveyArchive(virtual.repeat(5)))) {
            assertThatThrownBy(() -> TmlSurveyFile.stage(input, target)).hasMessage(TML.MISSING_START);
        }
        assertThat(Files.readAllBytes(target)).containsExactly(repaired);
        try (var contents = Files.list(directory)) {
            assertThat(contents.toList()).containsExactly(target);
        }
    }
}
