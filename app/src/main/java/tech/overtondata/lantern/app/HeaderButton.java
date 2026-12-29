package tech.overtondata.lantern.app;

import org.gnome.gtk.Button;

/** A button in the header. It shows its text, or only an icon if the window is narrow. */
final class HeaderButton {
  private final Button button = new Button();
  private final String iconName;
  private String text;
  private boolean narrow;

  HeaderButton(String text, String iconName, Runnable onClick) {
    this.text = text;
    this.iconName = iconName;
    button.onClicked(onClick::run);
    update();
  }

  Button button() {
    return button;
  }

  void setText(String text) {
    this.text = text;
    update();
  }

  void setNarrow(boolean narrow) {
    this.narrow = narrow;
    update();
  }

  private void update() {
    if (narrow) {
      button.setIconName(iconName);
    } else {
      button.setLabel(text);
    }
    button.setTooltipText(text);
    Screen.describe(button, text);
  }
}
