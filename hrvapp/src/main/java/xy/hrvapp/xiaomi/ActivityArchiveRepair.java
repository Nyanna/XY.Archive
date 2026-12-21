package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

final class ActivityArchiveRepair {

  private ActivityArchiveRepair() {
  }

  static void run(Path root, Consumer<String> trace) throws IOException {
    if (!Files.isDirectory(root))
      return;
    Path staging = root.resolve(".repair");
    List<Path> candidates = new ArrayList<>();
    try (var files = Files.find(root, 2, (path, attr) -> attr.isRegularFile() && path.getFileName().toString().matches("[0-9a-f]{14}\\.bin") && path.getParent().getFileName().toString().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) {
      files.forEach(candidates::add);
    }
    for (Path file : candidates) {
      var id = header(file);
      if (id == null || destination(root, id).equals(file))
        continue;
      if (verifiedId(file) == null) {
        trace.accept("Activity archive repair retained invalid input name=" + file.getFileName());
        continue;
      }
      Files.createDirectories(staging);
      Files.move(file, staging.resolve(UUID.randomUUID() + ".bin"), StandardCopyOption.ATOMIC_MOVE);
      trace.accept("Activity archive repair staged name=" + file.getFileName() + " header-id=" + id.hex());
    }
    if (!Files.isDirectory(staging))
      return;
    var verified = new LinkedHashMap<ActivityFile.Id, List<Path>>();
    try (var files = Files.newDirectoryStream(staging, "*.bin")) {
      for (Path file : files) {
        var id = verifiedId(file);
        if (id != null && id.isHeartRateOrSleep())
          verified.computeIfAbsent(id, ignored -> new ArrayList<>()).add(file);
      }
    }
    for (var entry : verified.entrySet()) {
      var id = entry.getKey();
      var copies = entry.getValue();
      if (copies.size() != 1) {
        trace.accept("Activity archive repair retained competing copies id=" + id.hex());
        continue;
      }
      Path target = destination(root, id);
      Files.createDirectories(target.getParent());
      try {
        Files.move(copies.get(0), target);
        trace.accept("Activity archive repaired id=" + id.hex() + " " + ActivityArchive.describe(id));
      } catch (FileAlreadyExistsException e) {
        trace.accept("Activity archive repair retained conflicting copy id=" + id.hex());
      }
    }
  }

  private static ActivityFile.Id header(Path file) throws IOException {
    byte[] prefix = new byte[ActivityFile.ID_LENGTH];
    try (var input = Files.newInputStream(file)) {
      for (int i = 0; i < prefix.length; i++) {
        int value = input.read();
        if (value < 0)
          return null;
        prefix[i] = (byte) value;
      }
    }
    try {
      return ActivityFile.Id.parse(prefix, 0);
    } catch (IOException ignored) {
      return null;
    }
  }

  private static ActivityFile.Id verifiedId(Path file) throws IOException {
    if (Files.size(file) > ActivityFile.MAX_FILE_BYTES)
      return null;
    byte[] data = Files.readAllBytes(file);
    try {
      return ActivityFile.verify(data);
    } catch (IOException ignored) {
      return null;
    }
  }

  private static Path destination(Path root, ActivityFile.Id id) {
    return root.resolve(id.date().toString()).resolve(id.hex() + ".bin");
  }
}
