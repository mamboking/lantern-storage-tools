package tech.overtondata.lantern.plugin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Fact.Known;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Usage;

/**
 * The rows of one LVM command.
 *
 * @param rows locked if the command did not run yet, and not available if it failed
 */
record LvmReport<T>(Fact<List<T>> rows, Optional<Problem> problem) {
  static final String NOT_READ = "Not read";
  private static final ObjectMapper JSON_READER = new ObjectMapper();

  /** A row of {@code lvs}. */
  record VolumeRow(
      String groupName,
      String volumeName,
      String devicePath,
      long sizeBytes,
      String segmentType,
      String poolName,
      String originName,
      Optional<BigDecimal> dataPercent,
      Optional<BigDecimal> metadataPercent,
      long metadataBytes,
      boolean active) {

    boolean isThinPool() {
      return segmentType.equals("thin-pool");
    }

    Fact<Usage> dataUsage() {
      return usage(dataPercent, sizeBytes);
    }

    Fact<Usage> metadataUsage() {
      return usage(metadataPercent, metadataBytes);
    }

    private static Fact<Usage> usage(Optional<BigDecimal> percent, long totalBytes) {
      if (percent.isEmpty()) {
        return new Fact.NotAvailable<>("Known only while it is active");
      }
      // Rounds up, so that exactly 80.00 percent does not become 79 percent later.
      long usedBytes =
          percent
              .get()
              .multiply(BigDecimal.valueOf(totalBytes))
              .divide(BigDecimal.valueOf(100), 0, RoundingMode.CEILING)
              .longValueExact();
      return new Known<>(new Usage(usedBytes, totalBytes, totalBytes - usedBytes));
    }
  }

  /** A row of {@code vgs}. */
  record GroupRow(String groupName, long sizeBytes, long freeBytes) {}

  /** A row of {@code pvs}. */
  record MemberRow(String devicePath, String groupName) {}

  private interface RowReader<T> {
    T read(JsonNode rowJson) throws OutputNotUnderstoodException;
  }

  static LvmReport<VolumeRow> volumes(CommandOutputs outputs, Command lvs, PictureDraft draft) {
    return read(outputs, lvs, "lv", LvmReport::readVolume, draft);
  }

  static LvmReport<GroupRow> groups(CommandOutputs outputs, Command vgs, PictureDraft draft) {
    return read(
        outputs,
        vgs,
        "vg",
        rowJson ->
            new GroupRow(
                text(rowJson, "vg_name"), bytes(rowJson, "vg_size"), bytes(rowJson, "vg_free")),
        draft);
  }

  static LvmReport<MemberRow> members(CommandOutputs outputs, Command pvs, PictureDraft draft) {
    return read(
        outputs,
        pvs,
        "pv",
        rowJson -> new MemberRow(text(rowJson, "pv_name"), text(rowJson, "vg_name")),
        draft);
  }

  /** The rows, or no rows if the report is locked or failed. */
  List<T> knownRows() {
    return rows instanceof Known<List<T>>(List<T> knownRows) ? knownRows : List.of();
  }

  private static <T> LvmReport<T> read(
      CommandOutputs outputs,
      Command command,
      String listName,
      RowReader<T> rowReader,
      PictureDraft draft) {
    Optional<CommandOutput> optionalOutput = outputs.of(command);
    if (optionalOutput.isEmpty()) {
      return new LvmReport<>(new Fact.Locked<>(), Optional.empty());
    }
    CommandOutput commandOutput = optionalOutput.get();
    Optional<Problem> failure = ToolProblem.of(commandOutput);
    if (failure.isPresent()) {
      return new LvmReport<>(new Fact.NotAvailable<>(NOT_READ), failure);
    }
    try {
      List<T> rows = new ArrayList<>();
      for (JsonNode rowJson : rowList(commandOutput.output(), listName)) {
        rows.add(rowReader.read(rowJson));
      }
      return new LvmReport<>(new Known<>(List.copyOf(rows)), Optional.empty());
    } catch (OutputNotUnderstoodException e) {
      Problem problem = ToolProblem.notUnderstood(commandOutput, e);
      draft.addProblem(problem);
      return new LvmReport<>(new Fact.NotAvailable<>(NOT_READ), Optional.of(problem));
    }
  }

  private static JsonNode rowList(String reportJson, String listName)
      throws OutputNotUnderstoodException {
    try {
      JsonNode listJson =
          JSON_READER.readTree(reportJson).path("report").path(0).path(listName);
      if (!listJson.isArray()) {
        throw new OutputNotUnderstoodException("The report has no list \"" + listName + "\"");
      }
      return listJson;
    } catch (JsonProcessingException e) {
      throw new OutputNotUnderstoodException("The report is not correct JSON", e);
    }
  }

  private static VolumeRow readVolume(JsonNode rowJson) throws OutputNotUnderstoodException {
    String metadataSize = text(rowJson, "lv_metadata_size");
    return new VolumeRow(
        text(rowJson, "vg_name"),
        text(rowJson, "lv_name"),
        text(rowJson, "lv_dm_path"),
        bytes(rowJson, "lv_size"),
        text(rowJson, "segtype"),
        text(rowJson, "pool_lv"),
        text(rowJson, "origin"),
        percent(rowJson, "data_percent"),
        percent(rowJson, "metadata_percent"),
        metadataSize.isEmpty() ? 0 : bytes(rowJson, "lv_metadata_size"),
        !text(rowJson, "lv_active").isEmpty());
  }

  private static String text(JsonNode rowJson, String column) throws OutputNotUnderstoodException {
    if (!rowJson.hasNonNull(column)) {
      throw new OutputNotUnderstoodException("The report has no column \"" + column + "\"");
    }
    return rowJson.get(column).asText();
  }

  private static long bytes(JsonNode rowJson, String column) throws OutputNotUnderstoodException {
    try {
      return Long.parseLong(text(rowJson, column));
    } catch (NumberFormatException e) {
      throw new OutputNotUnderstoodException("\"" + column + "\" is not a number", e);
    }
  }

  private static Optional<BigDecimal> percent(JsonNode rowJson, String column)
      throws OutputNotUnderstoodException {
    String percentText = text(rowJson, column);
    try {
      return percentText.isEmpty()
          ? Optional.empty()
          : Optional.of(new BigDecimal(percentText));
    } catch (NumberFormatException e) {
      throw new OutputNotUnderstoodException("\"" + column + "\" is not a number", e);
    }
  }
}
