package tech.overtondata.lantern.sample;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.ReadCommands;

class SampleRecorderTest {
  private final SampleRecorder.Anonymizer anonymizer = new SampleRecorder.Anonymizer();

  @Test
  void replacesTheSameUuidInTheSameWay() {
    String uuid = "0d2f1c7e-3a5b-4c6d-8e9f-a1b2c3d4e5f6";
    assertEquals(
        "00000000-0000-4000-8000-000000000001 luks-00000000-0000-4000-8000-000000000001",
        anonymizer.anonymize(uuid + " luks-" + uuid));
    assertEquals(
        "00000000-0000-4000-8000-000000000002, 00000000-0000-4000-8000-000000000001",
        anonymizer.anonymize("11111111-2222-3333-4444-555555555555, " + uuid));
  }

  @Test
  void replacesAnLvmUuidAndAVfatId() {
    assertEquals(
        "\"uuid\": \"lvmuid-0000-0000-0000-0000-0000-000001\"",
        anonymizer.anonymize("\"uuid\": \"Abcdef-g1Qz-AMcL-6x1V-WZu7-2r5Z-Rn7Bfw\""));
    assertEquals(
        "\"uuid\": \"0000-0001\", \"name\": \"ABCD-1234\"",
        anonymizer.anonymize("\"uuid\": \"ABCD-1234\", \"name\": \"ABCD-1234\""));
  }

  @Test
  void aSampleGivesBackWhatTheRecorderWrote(@TempDir Path folder) throws Exception {
    SampleRecorder.write(
        folder,
        List.of(new CommandOutput(ReadCommands.LSBLK, 0, "{\"blockdevices\": []}", "")),
        List.of(new CommandOutput(ReadCommands.LVS, 5, "", "No permission")));
    SampleRunner sampleRunner = new SampleRunner(folder);
    assertEquals("{\"blockdevices\": []}", sampleRunner.run(ReadCommands.LSBLK).output());
    CommandOutput volumes = sampleRunner.runAsRoot(List.of(ReadCommands.LVS)).getFirst();
    assertEquals(5, volumes.exitCode());
    assertEquals("No permission", volumes.errorText());
    assertEquals(1, sampleRunner.rootCallCount());
  }
}
