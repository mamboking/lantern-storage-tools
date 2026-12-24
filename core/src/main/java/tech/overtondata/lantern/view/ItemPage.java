package tech.overtondata.lantern.view;

import java.util.List;
import java.util.Optional;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Problem;

/** The page of one item. The place key is empty if the item is not a place. */
public record ItemPage(
    String itemId,
    String title,
    String subtitle,
    Optional<UsageBar> usageBar,
    String usageText,
    String dangerText,
    String mountsHeading,
    List<Mount> mounts,
    String snapshotsText,
    List<String> snapshotNames,
    List<DetailLine> details,
    List<PageLink> usedBy,
    List<LayerSection> builtFrom,
    String placeKey,
    Optional<Problem> problem) {}
