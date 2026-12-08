package com.arianesline.plugincontainer;

import java.io.File;
import java.net.URL;
import java.util.Comparator;
import java.util.ResourceBundle;

import com.arianesline.ariane.plugin.api.DataServerCommands;
import com.arianesline.ariane.plugin.api.DataServerPlugin;
import com.arianesline.ariane.plugin.api.Plugin;
import com.arianesline.ariane.plugin.api.PluginInterface;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

public class PluginContainerController implements Initializable {

    private final CoreContext core = CoreContext.getInstance();

    public TabPane mainTabPane;
    public AnchorPane mainAnchor;
    public ListView<String> mainListView;
    public HBox mainHBox;

    /**
     * Default constructor for PluginContainerController.
     */
    public PluginContainerController() {
        // Default constructor
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        core.mainController = this;
    }

    public void showMessage(String message) {
        mainListView.getItems().add(message);
    }

    public void updateUIforPlugin() {

        PluginContainerApplication.pluginContainer.getDataServerPlugins().stream()
                .sorted(Comparator.comparing(Plugin::getName))
                .forEach(plugin -> {

                    if (plugin.getInterfaceType() == PluginInterface.WINDOW) {
                        ImageView imageView = new ImageView();
                        imageView.setFitHeight(32);
                        imageView.setFitWidth(32);
                        imageView.setPickOnBounds(true);
                        imageView.setPreserveRatio(true);
                        imageView.setImage(plugin.getIcon());

                        Button button = new Button();
                        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                        button.getStyleClass().add("imagebutton");
                        button.setMnemonicParsing(false);
                        button.setOnAction(actionEvent -> plugin.showUI());
                        button.setGraphic(imageView);
                        button.setTooltip(new Tooltip(plugin.getName()));

                        mainHBox.getChildren().add(button);
                    } else if (plugin.getInterfaceType() == PluginInterface.LEFT_TAB) {
                        Tab tab = new Tab(plugin.getName());
                        tab.setContent(plugin.getUINode());
                        mainTabPane.getTabs().add(tab);
                    } else {
                        return;
                    }

                    plugin.getCommandProperty().addListener((property, previous, command) -> {
                        if (DataServerCommands.LOAD.name().equals(command)) {
                            File file = plugin.getSurveyFile();
                            Platform.runLater(() -> simulateLoad(plugin, file));
                        } else if (DataServerCommands.SAVE.name().equals(command)) {
                            Platform.runLater(() -> {
                                showMessage("SAVE REQUESTED");
                                if (plugin.getInterfaceType() == PluginInterface.LEFT_TAB) {
                                    File file = plugin.getSurveyFile();
                                    showMessage(file == null ? "(no file)" : file.getName());
                                }
                            });
                        } else if (DataServerCommands.REDRAW.name().equals(command)) {
                            Platform.runLater(() -> showMessage("REDRAW REQUESTED"));
                        }
                    });
                });
    }

    private void simulateLoad(DataServerPlugin plugin, File file) {
        showMessage("LOAD REQUESTED");
        Runnable finish = () -> {
            if (file == null || !file.isFile()) {
                showMessage("Survey file unavailable");
                plugin.getCommandProperty().set(DataServerCommands.FAILED.name());
                return;
            }
            plugin.setSurvey(new CaveSurveyImpl(file));
            showMessage(file.getName());
            plugin.getCommandProperty().set(DataServerCommands.DONE.name());
        };
        if (plugin.getInterfaceType() == PluginInterface.LEFT_TAB) {
            PauseTransition pause = new PauseTransition(Duration.seconds(2));
            pause.setOnFinished(event -> finish.run());
            pause.play();
        } else {
            finish.run();
        }
    }
}
