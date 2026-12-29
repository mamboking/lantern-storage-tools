# Results of the text size, theme and jump work

Date: 2026-12-29. This file compares the work with the section "Ready when" of the
[design](superpowers/specs/2026-12-29-reading-comfort-design.md).

## The owner reads the opening screen comfortably

The owner looked at the installed app on 2026-12-29 and said that it all looks good.

The text that was too small now has the normal size. We looked at the opening screen, an open map, a
details page and the preferences at 80%, 100% and 200%, in both themes. No text overlaps, and only
names that end with "…" are cut off.

## The theme and the zoom apply immediately and stay after a restart

The program `ZoomCheck` tests this in the real window, on an invisible display. All 24 points pass:

- At 200%, the text is twice as high. With the text of the desktop at 200% too, it is four times as
  high.
- A window of 500 pixels keeps its width at 200%, with the opening page and with a details page.
- The focus stays after a change of the zoom, and what the person looks at stays in the view.
- In a narrow window, the header shows icons, so the zoom cuts off no button text.
- The open preferences dialog grows with the zoom.
- A new start reads the last choices from the file.
- If the app cannot save the file, the choice still applies and the app reports the failure.
- The actions of the shortcuts, the preferences dialog and the window always show the same zoom.

The Flatpak keeps the file in `~/.var/app/tech.overtondata.LanternStorage/config`.

## The jump button shows the correct box for every place

The program `JumpCheck` jumped to all 20 places of the two samples: at 100%, at 200%, and without
animations. Each time, the line was open, and the box was visible, highlighted and had the focus. The
other cases also pass: an open line, a wide map in a narrow window, a refresh during a jump, a line
that closes during a jump, a details page that opens during a jump, the Tab key, the jump from
details pages, and a change of the zoom during and after a jump.

The owner accepted the installed app on their own computer on 2026-12-29. They did not report on each
place separately.

## All tests pass

`mvn -B test` runs 161 tests. All pass.

## The start time

The installed Flatpak showed its first picture after 1.5 seconds. It uses 195 MB of memory.

## The review

A separate review of the whole branch found five mistakes. Each one is corrected and has a check that
failed before:

- The highlight made the text of an almost full pool unreadable in the dark theme.
- A larger zoom hid the row "Zoom" in the open preferences.
- A change of the zoom moved the focused box out of the view.
- The highlight went away when the pointer crossed the box, although the focus stayed.
- In a narrow window, a large zoom cut off the text of two header buttons and made the window wider.

## What nobody tested

- The keys themselves, for example Ctrl and + on the number pad. We started their actions directly.
- A screen reader
- The size of the text in tooltips
- A change of the text size in the settings of the desktop while the installed app is open. We
  changed the same value inside the test program.

## Small defects that stay

- The window cannot become narrower than 440 pixels.
- While the preferences are open, the message about a failed save appears behind the dialog.
- If a read fails during a jump, the jump continues after the error page goes away.
- On a details page, a change of the zoom keeps the scroll position in pixels. The text that the
  person reads can move.
- If the storage changes while a map is scrolled sideways, the map goes back to its left edge. This was
  so before this work.
- At 200%, a window of the normal width shows one place in each row, with empty space beside it.
