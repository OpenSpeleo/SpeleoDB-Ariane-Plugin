# UI Architecture

## FXML Layout

The plugin's main panel is defined in a single FXML file (dialogs are built in
Java): `src/main/resources/fxml/SpeleoDB.fxml`.

The controller (`SpeleoDBController`) is set programmatically via
`FXMLLoader.setController()` rather than declared in FXML, since the controller
is a singleton.

### Integration Modes

The plugin supports two interface modes (via `PluginInterface`):

- **`LEFT_TAB`**: embedded as a tab in Ariane's left panel (default)
- **`WINDOW`**: standalone JavaFX `Stage` with its own window

## Project Opening and Creation

The fixed tab bar contains Account, Projects, Survey, and About. Startup and
disconnect select Account. Connecting enables and selects Projects. Opening a
survey enables and selects Survey, including for a read-only project. Refreshing
the listing preserves the selected tab. The About tab displays the hosted HTML
page with its own stylesheet and offers a retry if loading fails.

Project search filters cached names as you type. It accepts substrings across
separators, words in any order, and a single typo in a word of four or more
characters. Press Down from the search box to select the first match, then use
the arrow keys and Enter to open a project. Escape clears the search box.

Activity stays visible below the tabs. Drag the divider to resize it. Copy log
copies the full history, or the selected text when a selection is active.

- **Writable project:** the change description, Save Project, Import local file,
  and Reload Project controls are enabled. The status panel shows the editing
  lock icon and the existing unlock guidance.
- **Read-only project:** the same pane stays visible, with all four controls
  disabled. The status panel shows an amber forbidden symbol and “Read-only
  project. You are not allowed to modify this project.” The status remains
  readable and the project listing remains accessible. This applies both to
  read-only permissions and to an unsuccessful lock acquisition.
- **New project:** the description is optional. Creation acquires the lock and
  loads the empty template before selecting the editable project pane and
  showing the creation success message. The change description starts empty.

`currentProject` continues to represent a project with an acquired editing lock;
showing a read-only project does not grant a lock or enable upload shortcuts.
Loading-state updates keep every project action disabled without an active lock.

Before sending each delayed REDRAW command or firing Ariane's Center View
action, the controller checks the current survey for data. Empty surveys skip
both actions, including when a survey becomes empty during either redraw delay.
Surveys with data retain the two redraws and automatic centering.

Ariane 26.4.1 routes the plugin's REDRAW command to
`DisplayToolController.onRedrawMap()`, which shows “No Data to display” when its
survey data is empty. Guarding only Center View does not prevent this warning;
each REDRAW dispatch must also be guarded. Loading the empty template and
selecting the new project's editable pane still proceed normally.

## Modal Dialog System (`SpeleoDBModals`)

Alerts, project forms, announcements, and update dialogs share the plugin
stylesheet through `SpeleoDBModals.applyDialogTheme()`.

### Dialog Types

| Method                     | Purpose                           | Button Colors                |
| -------------------------- | --------------------------------- | ---------------------------- |
| `showConfirmation()`       | Yes/No decisions                  | Lavender / Neutral           |
| `showError()`              | Error display                     | Red                          |
| `showWarning()`            | Warning display                   | Orange                       |
| `showInfo()`               | Information display               | Lavender                     |
| `showLockFailure()`        | Wide info for lock conflicts      | Lavender                     |
| `showInputDialog()`        | Text input (e.g., commit message) | Lavender / Neutral           |
| `showSuccessCelebration()` | Upload success with GIF animation | Green / Neutral              |
| `showCustomDialog()`       | Fully custom content and buttons  | Configurable                 |
| `showSaveModal()`          | Ctrl+S save shortcut              | Delegates to showInputDialog |

### Internal Helpers

- `createBaseAlert(type, title)` sets the owner, modality, and heading.
- `applySimpleDialogStyle(pane)` applies the shared dialog theme to alerts.
- `applyMaterialButton(button, color, colorDark, width)` supplies colors and
  width for custom actions. The stylesheet handles focus and hover.

## Tooltip System (`SpeleoDBTooltips`)

Popup-based notifications displayed at the top center of the main window.

### Tooltip Types

| Type    | Icon    | Duration | Fade     |
| ------- | ------- | -------- | -------- |
| SUCCESS | check   | 4s       | Out only |
| ERROR   | X       | 5s       | Out only |
| INFO    | i       | 4s       | In + Out |
| WARNING | warning | 4s       | In + Out |

The controller passes the panel’s scene to `SpeleoDBTooltips.initialize(scene)`
when JavaFX attaches it. Each notification uses the scene’s current window,
including when Ariane assigns the window after loading the panel.

## CSS Architecture

### Stylesheets

- `src/main/resources/css/fxmlmain.css` defines the shared palette, Lato
  typography, field and button states, project rows, dialogs, and notifications.
- `src/main/resources/css/slider.css` contains the slider-specific styling.

### Fonts

Bundled Lato font variants in `src/main/resources/fonts/` (`Lato-*.ttf`).

### Other resources

Paths below are relative to `src/main/resources/`:

| Resource                                             | Purpose                                                          |
| ---------------------------------------------------- | ---------------------------------------------------------------- |
| `images/logo.png`                                    | Window icon and plugin branding                                  |
| `images/icons/`                                      | Project and lock icons                                           |
| `images/success_gifs/`                               | Upload success animations                                        |
| `org/speleodb/ariane/plugin/speleodb/countries.json` | Country choices; loaded relative to `NewProjectDialog`'s package |
| `tml/empty_project.tml`                              | Template for projects without uploaded survey content            |

## Threading Model

```
┌─────────────────────┐     ┌──────────────────────────┐
│  FX Application     │     │  SpeleoDB Worker Pool     │
│  Thread             │     │  (Cached, Daemon)         │
│                     │     │                            │
│  - UI rendering     │     │  - HTTP requests           │
│  - FXML injection   │◄────│  - File I/O                │
│  - Dialog display   │     │  - Plugin updates          │
│  - Tooltip animation│     │  - Announcement fetching   │
│                     │     │                            │
│  Platform.runLater()│     │  executorService.submit()  │
└─────────────────────┘     └──────────────────────────┘
```

Background tasks post results back to FX thread via `Platform.runLater()`. The
controller's `fxmlInitializedLatch` prevents background threads from accessing
`@FXML` fields before `initialize()` completes.

UI implementation conventions are in
[AGENTS.md](../../AGENTS.md#javafx-ui-conventions).
