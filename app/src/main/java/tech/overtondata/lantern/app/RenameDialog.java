package tech.overtondata.lantern.app;

import java.util.function.Consumer;
import org.gnome.adw.AlertDialog;
import org.gnome.adw.EntryRow;
import org.gnome.adw.ResponseAppearance;
import org.gnome.gtk.ListBox;
import org.gnome.gtk.SelectionMode;
import org.gnome.gtk.Widget;

/** Asks for the name of a place. An empty name means: use the automatic name. */
final class RenameDialog {
  private RenameDialog() {}

  static void open(Widget parent, String currentName, Consumer<String> rename) {
    EntryRow nameEntry = new EntryRow();
    nameEntry.setTitle("Name");
    nameEntry.setText(currentName);
    nameEntry.setActivatesDefault(true);
    ListBox entryList = new ListBox();
    entryList.addCssClass("boxed-list");
    entryList.setSelectionMode(SelectionMode.NONE);
    entryList.append(nameEntry);

    AlertDialog dialog = new AlertDialog("Rename Place", "The name changes only in this app.");
    dialog.setExtraChild(entryList);
    dialog.addResponse("cancel", "Cancel");
    dialog.addResponse("automatic", "Use automatic name");
    dialog.addResponse("rename", "Rename");
    dialog.setResponseAppearance("rename", ResponseAppearance.SUGGESTED);
    dialog.setDefaultResponse("rename");
    dialog.setCloseResponse("cancel");
    dialog.onResponse(
        "",
        response -> {
          if (response.equals("rename")) {
            rename.accept(nameEntry.getText());
          } else if (response.equals("automatic")) {
            rename.accept("");
          }
        });
    dialog.present(parent);
  }
}
