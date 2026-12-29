# Text size, theme, and the jump to the map

Date: 2026-12-29. Status: waiting for the approval of the owner.

Points marked "(call)" are choices that the writer made. This work comes before stage two, because
stage two adds screens that need the correct text size.

## Why

The owner finds the text a little too small. The owner also wants to choose the theme, and to go
from a place directly to its position in "How it is put together".

## Goals

- The text is comfortable to read without a change to any preference.
- A person can choose a zoom level and a theme, and the app remembers both.
- One click on a place shows where it is in the map.

## Non-goals

- The app does not offer a choice of fonts or colors.
- The pictures on the map keep their layout. No layer or box changes.
- A click on a place still opens its details page.

## Approaches

### How to make the text larger

| Approach | Advantage | Cost |
|---|---|---|
| Only a larger default size | Very small change | One size does not suit every person or screen. |
| Only zoom | One change for all text | Secondary text stays too small next to the other text. |
| A larger default size and zoom | Corrects the cause and gives a choice | Slightly more work |

We chose the third approach. Most text on the opening screen uses the GNOME style "caption", which is
smaller than normal text.

### How to jump to the map

| Approach | Advantage | Cost |
|---|---|---|
| A separate button on each place | Details and map are both one click away | One more button on each tile |
| The click on a place jumps | No new button | The details need two clicks. |

The owner chose the separate button.

## Text size

At 100%, the text that has the style "caption" now gets the normal text size. This applies to the
tiles, the lines, the maps and the details pages. Secondary text keeps its lighter color, and names
stay bold.

The text "Read at 14:02" at the bottom of the window stays small (call).

## Preferences

The header of each page gets a menu button (call). The menu has the entry "Preferences". The shortcut
Ctrl+comma also opens it.

Preferences is a GNOME preferences dialog with one page and these two rows:

- **Theme:** System, Light or Dark. The default is System, which follows the desktop.
- **Zoom:** 80%, 90%, 100%, 110%, 125%, 150%, 175% or 200%. The default is 100%.

Each change applies immediately, so there is no "Save" button.

### Zoom

- Ctrl+plus and Ctrl+minus go one step up or down. Ctrl+0 goes back to 100%. The shortcuts also work
  with the number pad.
- At the smallest or largest step, the shortcut does nothing.
- The zoom multiplies the text size of the desktop. If the desktop uses large text, 100% in the app is
  that large text.
- If the text size of the desktop changes while the app is open, the app follows it.
- The zoom applies to all text in the app, and to its dialogs. The password prompt belongs to the
  desktop, so it does not change.
- The tiles, the map columns and the width of the content grow with the text. A large zoom shows
  fewer tiles in each row.
- Icons and the space between items keep their size (call).
- No text is cut off because of the zoom alone, except names that already end with "…". The window
  never becomes wider because of the zoom.

### Where the app keeps the choices

The app keeps both choices in the file `lantern-storage/preferences.json` in the configuration folder
of the user. The variable `XDG_CONFIG_HOME` gives that folder:

- In the Flatpak, it is `~/.var/app/tech.overtondata.LanternStorage/config`.
- Without Flatpak, it is `~/.config`, unless the user changed the variable.

The names of the places stay in the data folder, because they are data and not preferences.

A missing or damaged file gives the default values. An unknown value, such as a zoom of 5000,
also gives the default value for that preference.

If the app cannot save the file, the choice applies until the app closes. A short message says that the
app could not save it.

## Jump to the map

Each tile has a small button in its top corner. The tooltip is "Show how it is put together". For a
screen reader, the button also says the name of the place.

The button does these things:

1. It opens the line that contains the place. Other open lines stay open.
2. It scrolls until the box of the place is visible. If the map is wider than the window, it also
   scrolls the map sideways.
3. It moves the keyboard focus to that box.
4. It highlights the box and all boxes connected to it. This is the highlight that the map already
   uses. It goes away when the focus moves.

The details page of each item has the same button in its header. There, the app first goes back to the
opening screen. The button is also on the pages of disks and pools, because they are also in the map
(call).

With the keyboard, Tab goes from a tile to its jump button, and then to the next tile. If the desktop
turns off animations, the app scrolls without an animation.

A refresh during the jump does not close the line or lose the focus.

## Tests

- **Core:** Tests cover the file with the preferences: default values, saving, a damaged file and
  unknown values. Tests also cover the zoom steps.
- **Screens:** The sample app gets an option for the zoom. We look at the opening screen, an open map,
  a details page and the preferences at 80%, 100% and 200%, in both themes.
- **Jump:** We test it with a closed line, an open line, the last place on the page, a map wider than
  the window, and the keyboard only.
- **Real use:** The owner tries the installed Flatpak, and closes and opens it again.

No part of this work runs a new storage command.

## Ready when

1. The owner reads the opening screen comfortably, at 100% or at a zoom of their choice.
2. The theme and the zoom apply immediately and stay after a restart.
3. The jump button shows the correct box for every place in the samples and on the computer of the
   owner.
4. All tests pass.

## Left to the builder

- The way to change the text size in GTK. The plan starts with a short test of it, because the rest
  of the zoom depends on it.
- The icon of the jump button
- The names of classes, within the coding rules of the owner
