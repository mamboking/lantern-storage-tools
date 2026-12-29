# Results of the text size, theme and jump work

Date: 2026-12-29. This file compares the work with the section "Ready when" of the
[design](superpowers/specs/2026-12-29-reading-comfort-design.md).

## The owner reads the opening screen comfortably

The owner still has to answer this in the installed app.

The text that was too small now has the normal size. We looked at the opening screen, an open map, a
details page and the preferences at 80%, 100% and 200%, in both themes. No text overlaps, and only
names that end with "…" are cut off.

## The theme and the zoom apply immediately and stay after a restart

The program `ZoomCheck` tests this in the real window, on an invisible display. All 21 points pass:

- At 200%, the text is twice as high. With the text of the desktop at 200% too, it is four times as
  high.
- A window of 500 pixels keeps its width at 200%, with the opening page and with a details page.
- The scroll position and the focus stay after a change of the zoom.
- A new start reads the last choices from the file.
- If the app cannot save the file, the choice still applies and the app reports the failure.
- The actions of the shortcuts, the preferences dialog and the window always show the same zoom.

The Flatpak keeps the file in `~/.var/app/tech.overtondata.LanternStorage/config`.

## The jump button shows the correct box for every place

The program `JumpCheck` jumped to all 20 places of the two samples: at 100%, at 200%, and without
animations. Each time, the line was open, and the box was visible, highlighted and had the focus. The
other cases also pass: an open line, a wide map in a narrow window, a refresh during a jump, a line
that closes during a jump, a details page that opens during a jump, the Tab key, and the jump from
details pages.

The owner still has to try the jump on their own computer.

## All tests pass

`mvn -B test` runs 161 tests. All pass.

## The start time

The installed Flatpak showed its first picture after 1.5 seconds. It uses 195 MB of memory.

## What nobody tested

- The keys themselves, for example Ctrl and + on the number pad. We started their actions directly.
- A screen reader
- The size of the text in tooltips
- A change of the text size in the settings of the desktop while the installed app is open. We
  changed the same value inside the test program.

## Small defects that stay

- With the text of the desktop at 200% and the zoom at 200%, a details page needs a window of 528
  pixels. A narrower window grows.
- If the storage changes while a map is scrolled sideways, the map goes back to its left edge. This was
  so before this work.
- At 200%, a window of the normal width shows one place in each row, with empty space beside it.
