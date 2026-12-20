package xy.hrvapp.xiaomi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;

public final class XiaomiDiagnosticLogTest {
    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void keepsOnlyTheCurrentAndPreviousLogsAcrossInstances() throws IOException {
        var directory = temporary.getRoot().toPath();
        var log = new XiaomiDiagnosticLog(directory, 12);
        log.append("first\n");
        log.append("other\n");
        var reopened = new XiaomiDiagnosticLog(directory, 12);
        reopened.append("third\n");
        assertEquals("first\nother\n", Files.readString(directory.resolve("xiaomi.log.1")));
        reopened.append("after\n");
        reopened.append("final\n");
        assertEquals("third\nafter\n", Files.readString(directory.resolve("xiaomi.log.1")));
        assertEquals("final\n", Files.readString(directory.resolve("xiaomi.log")));
        try (var files = Files.list(directory)) {
            assertEquals(2L, files.count());
        }
    }
}
