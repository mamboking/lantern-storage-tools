package tech.overtondata.lantern.text;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.view.GroupLine;
import tech.overtondata.lantern.view.LayerRow;
import tech.overtondata.lantern.view.MapBox;
import tech.overtondata.lantern.view.PlaceTile;
import tech.overtondata.lantern.view.StorageView;

/** Writes the picture as plain text, in the words of the screens. */
public final class PicturePrinter {
  private PicturePrinter() {}

  public static String print(StorageView storageView) {
    StringBuilder text = new StringBuilder("Places\n");
    storageView.places().forEach(place -> addPlace(place, text));
    if (!storageView.morePlacesText().isEmpty()) {
      text.append("\n  ").append(storageView.morePlacesText()).append('\n');
    }
    text.append("\nHow it is put together\n");
    storageView.groups().forEach(group -> addGroup(group, text));
    if (!storageView.problems().isEmpty()) {
      text.append("\nProblems\n");
      for (Problem problem : storageView.problems()) {
        text.append("  ").append(problem.message()).append('\n');
        problem.errorText().lines().forEach(line -> text.append("    ").append(line).append('\n'));
      }
    }
    return text.toString();
  }

  private static void addPlace(PlaceTile place, StringBuilder text) {
    text.append("\n  ").append(place.name()).append('\n');
    Stream.of(
            place.mountPointsText(),
            place.usageText(),
            place.dangerText(),
            place.lockedText(),
            place.footer())
        .filter(line -> !line.isEmpty())
        .forEach(line -> text.append("    ").append(line).append('\n'));
  }

  private static void addGroup(GroupLine group, StringBuilder text) {
    List<String> facts =
        Stream.of(group.technology(), group.unusedText(), group.dangerText())
            .filter(fact -> !fact.isEmpty())
            .toList();
    text.append("\n  ").append(group.title()).append(": ");
    text.append(String.join(", ", facts)).append('\n');
    int nameWidth =
        group.rows().stream().mapToInt(row -> row.layerName().length()).max().orElse(0);
    for (LayerRow row : group.rows()) {
      text.append("    ").append(row.layerName());
      text.append(" ".repeat(nameWidth - row.layerName().length())).append("  ");
      text.append(row.boxes().stream().map(PicturePrinter::boxText).collect(Collectors.joining(" | ")));
      text.append('\n');
    }
  }

  private static String boxText(MapBox box) {
    return box.name()
        + (box.secondLine().isEmpty() ? "" : " (" + box.secondLine() + ")")
        + (box.danger() ? " ALMOST FULL" : "");
  }
}
