package tech.overtondata.lantern.view;

import java.util.List;
import java.util.Optional;
import tech.overtondata.lantern.model.Problem;

/** One layer in "How it is built". */
public record LayerSection(
    String itemId,
    String layerName,
    String name,
    String summary,
    List<DetailLine> details,
    Optional<Problem> problem) {}
