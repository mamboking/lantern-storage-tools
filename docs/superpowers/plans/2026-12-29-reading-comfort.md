# Text Size, Theme and Jump to the Map Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** Approved by the owner on 2026-12-29. Execute it with superpowers:executing-plans.

**Goal:** Make the text comfortable to read, let a person choose a zoom level and a theme, and lead from a place to its box in the map.

**Architecture:** `core` keeps the preferences in a JSON file and knows the zoom steps. In `app`, one class, `Appearance`, applies the zoom with one CSS rule and the theme with the style manager. `OpeningPage` does the jump: it opens the line, waits for the final layout, scrolls, and then moves the focus.

**Tech Stack:** Java 25, Maven, Jackson 2.23.1, JUnit 6.1.3, Java-GI 1.0.0-RC3 (`org.java-gi:adw`), Flatpak on `org.gnome.Platform` 51.

**Spec:** `docs/superpowers/specs/2026-12-29-reading-comfort-design.md`. Read it together with this plan.

## Global Constraints

- Work on the branch `build/reading-comfort`, which starts at `change/apache-license`, or at `main` if the owner merged that branch. Do not push, merge or commit on `main`.
- Before each `mvn` command, run `export JAVA_HOME="$(mise where java@temurin-25.0.4+101.0.LTS)"`.
- `core` has no GNOME code. `app` contains no layer name of any technology.
- No part of this work runs a new storage command. Only `HostCommandRunner` starts processes in the product code.
- Do not run `vm/setup-storage.sh` on this computer.
- Zoom steps: 80, 90, 100, 110, 125, 150, 175, 200 percent. Default: 100. Themes: System, Light, Dark. Default: System.
- Tests and sample programs never read or write the real `preferences.json`. They use a new temporary folder.
- `Screen.loadGLib()` is the first call in each `main` method. Create widgets only after `onActivate`.
- Naming: name a thing for what it is. Do not use `out`, `result`, `found`, `node`, `value` or single letters. JSON text ends in `Json`. Maps end in `Map`.
- Methods that only tests call are package-private.
- Screen text and documents: plain English, short sentences, active voice.
- Commit messages: plain English, and end with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.

## Facts that we proved before this plan

We ran throwaway programs with Java-GI on an invisible display. The design asked for this test first.

- The CSS rule `window, popover, tooltip { font-size: 1.25rem; }` scales windows, dialogs, title styles, rows, buttons and popovers. We did not measure tooltips.
- `rem` is the text size of the desktop. When we doubled `gtk-xft-dpi` while the program ran, the text doubled too, and the zoom still multiplied it.
- Do not use `%` in this rule. GTK resets the font in popovers, so they ignore a zoom on the window alone. Do not set `gtk-xft-dpi` for the zoom.
- `Clamp` measures its maximum size in `LengthUnit.SP` by default. This unit follows the desktop text size, but not our CSS zoom.
- `Picture.forPaintable(Paintable.newEmpty(700, 1))` with `setCanShrink(true)` asks for a large width but accepts any smaller one. In a `Clamp` of 250, the tile measured 36 at least and 250 by preference. The window did not grow when the clamp changed to 700.
- The CSS rule `row label.subtitle, row.property label.title { font-size: 1em; }` gives the small text in GNOME rows the normal size.
- After a line opens, `Revealer.getChildRevealed()` becomes true before the layout is final. On the first frame after that, the box can still have the height 0. An immediate `grabFocus()` then scrolls to the wrong position or does not scroll.
- After some frames with the same position, the target was correct with and without animations. `TimedAnimation` finishes immediately if the desktop turns off animations.
- `NavigationPage.onShown` runs after the return to the opening page. Without animations, it runs before `popToPage` returns.
- The icon `find-location-symbolic` is in the runtime `org.gnome.Platform` 51.
- The invisible display draws about one frame each second. Keep each check short, and run checks in parallel.

## Decisions in this plan

- The small text inside GNOME rows also gets the normal size, because the design names the lines and the details pages.
- Tiles become 270 wide instead of 250, so that the larger text fits. The content has 844 inside its margins, and three tiles with their gaps need 834.
- A map column is at least `9em` wide. This unit grows with the zoom and with the desktop. Now it is 110 pixels.
- The jump puts the box in the middle of the view, or as near to the middle as the page permits.
- If an item has no box in the map, its details page has no jump button.
- If the preferences file is damaged, the app leaves it there until the next save. It holds two choices, so a copy has no use.

## Review Focus

1. `preferences.json` contains `null`, a list, or a text where a number belongs. The app starts with the default for each bad value. Test in Task 1.
2. The window is narrow and the zoom goes to 200%. The window keeps its width. Test in Task 2.
3. The person uses Ctrl+plus while Preferences is open. The row "Zoom" shows the new step, and nothing loops. Test in Task 3.
4. A refresh with changed data arrives while the line still opens. The jump continues on the new widgets. Test in Task 4.
5. The person closes the line or opens a details page during a jump. The jump stops and does not take the focus later. Test in Task 4.

## File Structure

| File | Responsibility |
|---|---|
| `core/.../session/Theme.java` (new) | The three themes and their names in the file |
| `core/.../session/Zoom.java` (new) | The eight zoom steps |
| `core/.../session/Preferences.java` (new) | Both choices together |
| `core/.../session/PreferenceStore.java` (new) | Reads and saves `preferences.json` |
| `core/.../view/StorageView.java` | Finds the group of an item |
| `app/.../Appearance.java` (new) | Applies, changes and saves the zoom and the theme |
| `app/.../PreferencesWindow.java` (new) | The preferences dialog |
| `app/.../Jump.java` (new) | One jump: waits for the layout, scrolls, moves the focus |
| `app/.../PlaceTileButton.java`, `OpeningPage.java`, `GroupMap.java`, `ItemPageView.java`, `HeaderControls.java`, `MessagePage.java`, `MainWindow.java`, `LanternApp.java`, `lantern.css` | Changes to the present screens |
| `app/src/test/.../SampleApp.java` | New options for zoom, preferences and jump |
| `app/src/test/.../ZoomCheck.java`, `JumpCheck.java` (new) | Programs that test the real widgets and end with code 1 after a failure |
| `app/src/test/run-hidden.sh` (new) | Runs one of these programs on an invisible display |

`core/...` means `core/src/main/java/tech/overtondata/lantern`. `app/...` means `app/src/main/java/tech/overtondata/lantern/app`.

---

### Task 1: The preferences in core

**Files:**
- Create: `Theme.java`, `Zoom.java`, `Preferences.java`, `PreferenceStore.java` in `core/.../session/`
- Test: `core/src/test/java/tech/overtondata/lantern/session/PreferenceStoreTest.java`, `ZoomTest.java`

**Interfaces:**
- Produces:
  - `enum Theme { SYSTEM, LIGHT, DARK }` with `String fileName()`, which gives `system`, `light`, `dark`
  - `enum Zoom { PERCENT_80, PERCENT_90, PERCENT_100, PERCENT_110, PERCENT_125, PERCENT_150, PERCENT_175, PERCENT_200 }` with `int percent()`, `Zoom larger()`, `Zoom smaller()`, `static Optional<Zoom> ofPercent(int percent)`
  - `record Preferences(Theme theme, Zoom zoom)` with `static final Preferences DEFAULT`, `Preferences withTheme(Theme)`, `Preferences withZoom(Zoom)`
  - `final class PreferenceStore` with `PreferenceStore(Path preferencesFile)`, `static PreferenceStore inConfigurationFolder()`, `Preferences read()`, `void save(Preferences preferences) throws IOException`
  - package-private `static Path configurationFolder(String configHome, String userHome)`

- [ ] **Step 1: Create the branch.** Run `git switch -c build/reading-comfort change/apache-license`. If the owner merged that branch, start at `main`.

- [ ] **Step 2: Write the failing tests**

`ZoomTest`:

```java
@Test void goesOneStep() {
  assertEquals(Zoom.PERCENT_125, Zoom.PERCENT_110.larger());
  assertEquals(Zoom.PERCENT_100, Zoom.PERCENT_110.smaller());
}
@Test void staysAtTheEnds() {
  assertEquals(Zoom.PERCENT_200, Zoom.PERCENT_200.larger());
  assertEquals(Zoom.PERCENT_80, Zoom.PERCENT_80.smaller());
}
@Test void knowsOnlyItsSteps() {
  assertEquals(Optional.of(Zoom.PERCENT_175), Zoom.ofPercent(175));
  assertEquals(Optional.empty(), Zoom.ofPercent(5000));
}
```

`PreferenceStoreTest`, with `@TempDir Path folder` and the helper `preferencesFrom(String fileJson)`, which writes the file and reads it with a new store:

```java
@Test void aMissingFileGivesTheDefaults()   // read() equals new Preferences(Theme.SYSTEM, Zoom.PERCENT_100)
@Test void theChoicesStayAfterARestart()    // save DARK and 125 in "lantern-storage/preferences.json", a new store reads the same
@Test void theFileIsEasyToRead()            // the saved JSON tree equals {"theme":"dark","zoomPercent":125}
@ParameterizedTest @ValueSource(strings = {"", "{broken", "null", "[1, 2]", "7"})
void aDamagedFileGivesTheDefaults(String fileJson)
@Test void anUnknownZoomKeepsTheTheme() {
  assertEquals(new Preferences(Theme.DARK, Zoom.PERCENT_100),
      preferencesFrom("{\"theme\":\"dark\",\"zoomPercent\":5000}"));
}
@Test void anUnknownThemeKeepsTheZoom() {
  assertEquals(new Preferences(Theme.SYSTEM, Zoom.PERCENT_150),
      preferencesFrom("{\"theme\":\"pink\",\"zoomPercent\":150}"));
}
@Test void aTextIsNotAZoom()                // {"theme":3,"zoomPercent":"150"} gives the defaults
@Test void aDamagedFileCanBeReplaced()      // write "{broken", save, read gives the saved choices
@Test void aFailedSaveIsReported()          // the parent "folder" is a normal file: assertThrows(IOException.class, …)
@Test void usesTheConfigurationFolder() {
  assertEquals(Path.of("/x/config"), PreferenceStore.configurationFolder("/x/config", "/home/me"));
  assertEquals(Path.of("/home/me/.config"), PreferenceStore.configurationFolder(null, "/home/me"));
  assertEquals(Path.of("/home/me/.config"), PreferenceStore.configurationFolder("", "/home/me"));
  assertEquals(Path.of("/home/me/.config"), PreferenceStore.configurationFolder("relative", "/home/me"));
}
```

- [ ] **Step 3: Run the tests.** Run `mvn -B test -pl core -Dtest='ZoomTest,PreferenceStoreTest'`. Expected: the compiler does not know `Zoom` and `PreferenceStore`.

- [ ] **Step 4: Write the four classes.** Read the file as a `JsonNode` tree, and accept `zoomPercent` only if it is an integer. `read()` never throws. Save as `NameStore` does: a temporary file in the same folder, and then an atomic move. `inConfigurationFolder()` uses `XDG_CONFIG_HOME`, the property `user.home` and the path `lantern-storage/preferences.json`.

- [ ] **Step 5: Run all core tests.** Run `mvn -B test -pl core`. Expected: `BUILD SUCCESS`, 0 failures.

- [ ] **Step 6: Commit** with the message "Keep the theme and the zoom in a preferences file".

---

### Task 2: The text size, the zoom and the theme

**Files:**
- Create: `app/.../Appearance.java`, `app/src/test/.../ZoomCheck.java`, `app/src/test/run-hidden.sh`
- Modify: `PlaceTileButton.java`, `OpeningPage.java`, `GroupMap.java`, `ItemPageView.java`, `HeaderControls.java`, `MainWindow.java`, `LanternApp.java`, `lantern.css`, `SampleApp.java`

**Interfaces:**
- Consumes: Task 1
- Produces:
  - `final class Appearance` with `Appearance(PreferenceStore preferenceStore)`, `Preferences preferences()`, `void setTheme(Theme theme)`, `void setZoom(Zoom zoom)`, `int scaled(int width)`, `void onChange(Runnable listener)`, `void onSaveFailed(Consumer<IOException> listener)`
  - `MainWindow(Application application, StorageSession storageSession, Appearance appearance)`
  - `OpeningPage(Consumer<String> openItem, Appearance appearance)` and `void applyZoom()`
  - `ItemPageView(…, HeaderControls headerControls, Appearance appearance)` and `void applyZoom()`
  - `PlaceTileButton(PlaceTile place, Consumer<String> openItem, int tileWidth)`
  - Sample option `--zoom <percent>`

- [ ] **Step 1: Write `run-hidden.sh`.** It takes a class name and its arguments. It starts `gtk4-broadwayd --address 127.0.0.1 --port <port> :<number>` with a random number from 20 to 919 and the port 18000 + number. It then runs the class with `GDK_BACKEND=broadway`, `BROADWAY_DISPLAY=:<number>`, `GSK_RENDERER=cairo`, `timeout -s KILL 55`, and the class path from `README.md`. A trap stops only the `gtk4-broadwayd` that the script started. The script returns the exit code of the class.

- [ ] **Step 2: Write the failing check `ZoomCheck`.** It opens `MainWindow` on `samples/virtual-machine`, unlocked, with a window of 500×700 and a store in a temporary folder. It prints one line `ok` or `FAILED` for each point, and ends with code 1 after a failure. Wait 1500 ms after each change. The points:

  1. At 100%, no label on the opening page has the class `caption` or `caption-heading`.
  2. At 200%, the natural height of the first tile name is 2 times its height at 100%, with a tolerance of 2 pixels.
  3. At 200%, `window.getWidth()` is the same as at 100%.
  4. At 200%, with `gtk-xft-dpi` set to `196608`, the name is 4 times as high as at the start, with a tolerance of 4 pixels. The window still has the same width.
  5. After `setTheme(Theme.DARK)`, `StyleManager.getDefault().getDark()` is true. After `setTheme(Theme.LIGHT)`, it is false.
  6. A new `PreferenceStore` on the same file reads the last choices.
  7. With a store whose parent folder is a normal file, `setZoom(Zoom.PERCENT_150)` still changes the text, and the listener of `onSaveFailed` runs once.

- [ ] **Step 3: Run the check.** Run `mvn -q -B -DskipTests package && bash app/src/test/run-hidden.sh tech.overtondata.lantern.app.ZoomCheck`. Expected: the compiler does not know `Appearance`.

- [ ] **Step 4: Write `Appearance`.** The constructor reads the preferences, adds its own `CssProvider` to the display and applies both choices.
  - Zoom: load `window, popover, tooltip { font-size: <percent / 100>rem; }`. Format the number with `Locale.ROOT`, because CSS needs a point.
  - Theme: `SYSTEM` is `ColorScheme.DEFAULT`, `LIGHT` is `FORCE_LIGHT`, `DARK` is `FORCE_DARK`.
  - A setter with the present choice does nothing. Otherwise it applies the choice, runs the change listeners, and then saves. If the save fails, it runs the save listener.
  - `scaled(width)` returns `width * percent / 100`, rounded.

- [ ] **Step 5: Correct the default text size.**
  - Remove the class `caption` from all labels in `PlaceTileButton`, `GroupMap`, `OpeningPage` and `ItemPageView`. Replace `caption-heading` with `heading`. Keep `dim-label`. Keep `caption` only on `readAtLabel` in `MainWindow`.
  - Add to `lantern.css`:

```css
row label.subtitle,
row.property label.title {
  font-size: 1em;
}

.map-column {
  min-width: 9em;
}
```

- [ ] **Step 6: Let the widths follow the zoom.**
  - `GroupMap`: remove `SMALLEST_COLUMN_WIDTH` and the size request. Give each spacer the class `map-column`.
  - `PlaceTileButton`: move `TILE_WIDTH` to `OpeningPage`, set it to 270, and give `appearance.scaled(TILE_WIDTH)` to the tile for its clamp. Replace the size request of the button with an invisible first child in the content: `Picture.forPaintable(Paintable.newEmpty(4000, 1))` with `setCanShrink(true)`. Add a comment that says why: the tile asks for its full width, but never makes the window wider.
  - `OpeningPage` and `ItemPageView`: set the content clamp to `appearance.scaled(CONTENT_WIDTH)`, both maximum and threshold on the opening page. `applyZoom()` sets it again. On the opening page it also builds the shown view again, and open lines, scroll position and focus stay.
  - `HeaderControls` and `ItemPageView`: call `setCanShrink(true)` on "Unlock details" and "Rename…", so that a large zoom does not widen the window.
  - `Screen.longLabel`: set the wrap mode to `WrapMode.WORD_CHAR`, so that a long word also breaks at a large zoom.

- [ ] **Step 7: Connect it.** `LanternApp` and `SampleApp` create `Appearance` after `Screen.loadCss()`. `MainWindow` registers one change listener that calls `applyZoom()` on the opening page and on all `openPages`. It registers one save listener that calls `showToastWithText("The app could not save the preferences.", failure.toString())`. `SampleApp` puts `--dark` (else light) and `--zoom` into a store in its temporary folder.

- [ ] **Step 8: Run the check again.** Same command as in Step 3. Expected: 7 lines `ok`, exit code 0.

- [ ] **Step 9: Look at the screens.** Save screenshots of the opening screen with `--open`, and of one details page, at 80, 100 and 200 percent, in both themes. Use `run-hidden.sh` with `SampleApp … --screenshot`, four at a time. Look at each image. Expected: no text is cut off except names with "…", no text overlaps, and secondary text is lighter.

- [ ] **Step 10: Run `mvn -B test`.** Expected: `BUILD SUCCESS`. **Commit** with the message "Use the normal text size and add the zoom and the theme".

---

### Task 3: The preferences dialog, the menu and the shortcuts

**Files:**
- Create: `app/.../PreferencesWindow.java`
- Modify: `HeaderControls.java`, `MessagePage.java`, `MainWindow.java`, `SampleApp.java`, `ZoomCheck.java`

**Interfaces:**
- Consumes: `Appearance`, `Theme`, `Zoom`
- Produces:
  - `final class PreferencesWindow` with `PreferencesWindow(Appearance appearance)`, `void open(Widget parent)`, `void showChoices()`, and package-private `ComboRow zoomRow()`, `ComboRow themeRow()`
  - `static MenuButton HeaderControls.menuButton()`
  - Window actions `win.preferences`, `win.zoom-in`, `win.zoom-out`, `win.zoom-reset`
  - Package-private `PreferencesWindow MainWindow.preferencesWindow()`
  - Sample option `--preferences`

- [ ] **Step 1: Add the failing points to `ZoomCheck`**

  8. `window.activateActionVariant("win.zoom-in", null)` at 100% gives `Zoom.PERCENT_110`. `win.zoom-out` two times then gives `PERCENT_90`. `win.zoom-reset` gives `PERCENT_100`.
  9. At 200%, `win.zoom-in` changes nothing.
  10. After `win.preferences`, `win.zoom-in` moves `zoomRow().getSelected()` to the index of 110%.
  11. `zoomRow().setSelected(7)` gives `PERCENT_200`. `themeRow().setSelected(2)` gives `Theme.DARK`.

- [ ] **Step 2: Run the check.** Expected: the compiler does not know `preferencesWindow`.

- [ ] **Step 3: Write the dialog.** Use a new `PreferencesDialog` at each opening, with one `PreferencesPage`, one `PreferencesGroup` and two `ComboRow`s with a `StringList`. Titles: "Theme" with "System", "Light", "Dark", and "Zoom" with "80%" to "200%". The subtitle of "Theme" is "System follows the desktop." The subtitle of "Zoom" is "Ctrl and + or − also change the zoom." `showChoices()` sets both rows from the preferences and does nothing if no dialog is open. The change listener in `MainWindow` calls it. A row that changes calls the setter, and the setter ignores the present choice, so nothing loops.

- [ ] **Step 4: Add the menu and the shortcuts.** `menuButton()` has the icon `open-menu-symbolic`, the tooltip and accessible label "Main menu", and a `Menu` with "Preferences" for `win.preferences`. Pack it first at the end of the header in `HeaderControls`, so that it is at the right edge. Also add it to the header in `MessagePage`. Set these accelerators:

| Action | Accelerators |
|---|---|
| `win.preferences` | `<Control>comma` |
| `win.zoom-in` | `<Control>plus`, `<Control>equal`, `<Control>KP_Add` |
| `win.zoom-out` | `<Control>minus`, `<Control>KP_Subtract` |
| `win.zoom-reset` | `<Control>0`, `<Control>KP_0` |

- [ ] **Step 5: Run the check again.** Expected: 11 lines `ok`, exit code 0.

- [ ] **Step 6: Look at the dialog** in screenshots with `--preferences` at 80, 100 and 200 percent, in both themes. Expected: both rows are readable, and the dialog fits in the window.

- [ ] **Step 7: Run `mvn -B test`.** Expected: `BUILD SUCCESS`. **Commit** with the message "Add the preferences, the menu and the zoom shortcuts".

---

### Task 4: The jump from a tile to the map

**Files:**
- Create: `app/.../Jump.java`, `app/src/test/.../JumpCheck.java`
- Modify: `StorageView.java`, `ViewBuilderTest.java`, `PlaceTileButton.java`, `OpeningPage.java`, `GroupMap.java`, `lantern.css`, `SampleApp.java`

**Interfaces:**
- Produces:
  - `Optional<GroupLine> StorageView.groupOf(String itemId)`
  - `PlaceTileButton(PlaceTile place, Consumer<String> openItem, Consumer<String> jumpToMap, int tileWidth)` and `Button jumpButton()`
  - `static Button Screen.jumpButton(String itemName, Runnable jump)`
  - `ScrolledWindow GroupMap.scrolledWindow()`
  - `void OpeningPage.jumpTo(String itemId)`, `void OpeningPage.cancelJump()`, package-private `Optional<String> focusedKey()`
  - `final class Jump` with `Jump(ScrolledWindow pageScroll, ScrolledWindow mapScroll, ExpanderRow row, Button box, Runnable onEnd)`, `void start()`, `void cancel()`
  - package-private `static double Jump.centeredOffset(double start, double length, double pageSize, double contentSize)`
  - Sample option `--jump <item ID>`

- [ ] **Step 1: Write the failing core tests** in `ViewBuilderTest`:

```java
@Test void everyPlaceHasABoxInItsGroup() {
  for (StorageView storageView : List.of(lockedComputer, unlockedComputer, virtualMachine)) {
    for (PlaceTile place : storageView.places()) {
      GroupLine group = storageView.groupOf(place.itemId()).orElseThrow();
      assertTrue(group.rows().stream().flatMap(row -> row.boxes().stream())
          .anyMatch(box -> box.itemId().equals(place.itemId())), place.name());
    }
  }
}
@Test void anUnknownItemHasNoGroup() {
  assertEquals(Optional.empty(), virtualMachine.groupOf("no such item"));
}
```

Run `mvn -B test -pl core -Dtest=ViewBuilderTest`. Expected: the compiler does not know `groupOf`. Write it, and run again. Expected: 0 failures.

- [ ] **Step 2: Write the failing check `JumpCheck`.** Arguments: a sample folder, `--zoom <percent>`, `--no-animations` and `--case <name>`. It ends with code 1 after a failure. "The jump worked" means: the line is open, the box has the focus and the class `connected`, and its whole height is inside the visible part of the page. Its left edge is inside the visible part of the map. Allow 6 seconds for each jump. The cases:

| Case | What it does |
|---|---|
| `offset` | `centeredOffset(1184, 30, 686, 1309)` is 623. Near the top, `centeredOffset(10, 30, 686, 1309)` is 0. With content that fits, `centeredOffset(10, 30, 686, 400)` is 0. |
| `every-place` | For each place, close all lines, click its jump button and make sure that the jump worked. |
| `open-line` | Open two lines and jump into one of them. Both stay open. |
| `sideways` | Window of 500×700. Jump to the box with the highest column. The map scrolls sideways. |
| `refresh` | Start a jump. 100 ms later, call `show` with a changed `StorageView`, for example a new title of one place. The jump works on the new widgets. |
| `closed-line` | Start a jump and close the line 100 ms later. The focus is not on the box after 4 seconds, and the line stays closed. |
| `details-page` | Start a jump and open a details page 100 ms later. After the return, the opening page does not scroll by itself. |
| `keyboard` | Give a tile the focus and call `window.childFocus(DirectionType.TAB_FORWARD)`. The focus is on its jump button, and after one more Tab on the next tile. |

- [ ] **Step 3: Run it.** Expected: the compiler does not know `Jump`.

- [ ] **Step 4: Write `Jump`.** `start()` opens the row and adds a tick callback to the box. The algorithm for each frame:

```
if canceled, or the row is no longer expanded: end without focus
revealer = box.getAncestor(Revealer.getType())
if the revealer is not revealed, or the box has the height 0: wait
position = box.computePoint(content of the page), upper = upper end of the page adjustment
if position or upper changed since the last frame: remember both and wait
otherwise: remove the callback and animate both adjustments for 250 ms
after the animation: box.grabFocus(), then onEnd
```

Use `TimedAnimation` with a `CallbackAnimationTarget`, which respects the animation choice of the desktop. For the map, compute the position relative to the child of its viewport. `cancel()` also stops a running animation without its focus change.

- [ ] **Step 5: Connect it in `OpeningPage`.** Keep a map `rowsMap` from group ID to `ExpanderRow`, a map from group ID to `GroupMap`, and `Optional<String> jumpItemId`. `jumpTo` cancels an older jump, finds the group and starts a `Jump`. At its end, `jumpItemId` is empty. `show()` cancels the running `Jump` object, and starts a new one for the same `jumpItemId` after it built the new content. If the box is gone, the jump ends. If a jump is active, `show()` does not restore the old focus. `MainWindow.openItem` calls `cancelJump()`.

- [ ] **Step 6: Add the button to the tile.** `Screen.jumpButton` has the icon `find-location-symbolic`, the classes `flat` and `circular`, the tooltip "Show how it is put together" and the accessible label "Show how <name> is put together". Put the tile button in an `Overlay`, and add the jump button as an overlay with `Align.END` and `Align.START` and margins of 6. Give the name label a right margin of 28, so that the button does not cover it. Register the button for the focus memory with the key `"jump " + itemId`. On a yellow tile, `lantern.css` gives the icon the color `#2b2300`.

- [ ] **Step 7: Run all cases in parallel,** four at a time, on both samples at 100 percent. Then run `every-place` with `--zoom 200`, and `every-place` with `--no-animations`. Expected: exit code 0 for each. If `every-place` needs more than 55 seconds, let `--case every-place` take a range of places and split it.

- [ ] **Step 8: Look at the tiles** in screenshots at 100 and 200 percent in both themes, with a yellow tile. Expected: the icon is visible, and it does not cover a name.

- [ ] **Step 9: Run `mvn -B test`.** Expected: `BUILD SUCCESS`. **Commit** with the message "Add a button that shows a place in the map".

---

### Task 5: The jump from a details page

**Files:**
- Modify: `ItemPageView.java`, `MainWindow.java`, `JumpCheck.java`

**Interfaces:**
- Consumes: `Screen.jumpButton`, `StorageView.groupOf`, `OpeningPage.jumpTo`
- Produces: `ItemPageView.show(ItemPage newPage, boolean inMap)`, a constructor parameter `Consumer<String> jumpToMap`, and package-private `Button ItemPageView.jumpButton()`

- [ ] **Step 1: Add the failing cases to `JumpCheck`**

| Case | What it does |
|---|---|
| `from-page` | Open the page of a place, click its jump button. The opening page is visible and the jump worked. |
| `from-deep-page` | Open a place, and from there a disk of "Used by" or a second item. Jump from the second page. `openPages` is empty and the jump worked. |
| `every-page` | For each item in `pagesMap`, the jump button is visible exactly if `groupOf` finds a group. |

- [ ] **Step 2: Run them.** Expected: the compiler does not know `jumpButton` on the page.

- [ ] **Step 3: Write it.** Pack the button at the start of the header, after "Rename…". When the page shows new data, its accessible label gets the new title. In `MainWindow`, `jumpFromPage(itemId)` stores the ID in `Optional<String> itemIdAfterReturn` first, then calls `popToPage(openingNavigationPage)` and clears `openPages`. `openingNavigationPage.onShown` takes the ID out and calls `openingPage.jumpTo`. This order also works without animations. `openItem` empties `itemIdAfterReturn`.

- [ ] **Step 4: Run the three cases,** and `from-page` with `--no-animations`, in parallel. Expected: exit code 0 for each.

- [ ] **Step 5: Run `mvn -B test`.** Expected: `BUILD SUCCESS`. **Commit** with the message "Add the jump to the details pages".

---

### Task 6: Documents and real use

**Files:**
- Modify: `README.md`, `docs/decisions.md`, `flatpak/tech.overtondata.LanternStorage.metainfo.xml` (only if it lists features)
- Create: `docs/reading-comfort-results.md`

- [ ] **Step 1: Update the documents.** `README.md` gets the shortcuts, the place of `preferences.json`, the new sample options and the two check programs. `docs/decisions.md` gets the CSS rule with `rem` and its reason, and the state of the order of work.

- [ ] **Step 2: Run everything again:** `mvn -B test`, `ZoomCheck` and all cases of `JumpCheck`, in parallel where possible. Expected: 0 failures and exit code 0 for each.

- [ ] **Step 3: Build and install the Flatpak** with `bash flatpak/build.sh`. Run `flatpak run --command=sh tech.overtondata.LanternStorage -c 'echo $XDG_CONFIG_HOME'`. Expected: a path that ends with `.var/app/tech.overtondata.LanternStorage/config`.

- [ ] **Step 4: Write `docs/reading-comfort-results.md`** with one section for each point of "Ready when". Say what you tested, what nobody tested (for example the screen reader), and the small defects that stay.

- [ ] **Step 5: Commit** with the message "Record the results of the text size, theme and jump work".

- [ ] **Step 6: Ask the owner** to do these steps in the installed app: read the opening screen at 100%, change the zoom and the theme, close and open the app, use the number pad shortcuts, and jump from each place. Points 1 and 3 of "Ready when" need these answers.
