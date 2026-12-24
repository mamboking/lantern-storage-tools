package tech.overtondata.lantern.text;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.plugin.PictureTesting;
import tech.overtondata.lantern.view.ViewBuilder;

class PicturePrinterTest {
  @Test
  void printsThePlacesOfThisComputer() {
    String printedText =
        PicturePrinter.print(
            ViewBuilder.build(
                PictureTesting.lockedPicture("this-computer"), Map.of(), true, "More places."));
    for (String expected :
        List.of(
            "Home", "52% of 400 GiB", "Volume group", "Unlock to see how full the pool is",
            "More places.")) {
      assertTrue(printedText.contains(expected), expected + " is missing in\n" + printedText);
    }
    assertTrue(printedText.matches("(?s).*42[89] GiB not used.*"), printedText);
  }
}
