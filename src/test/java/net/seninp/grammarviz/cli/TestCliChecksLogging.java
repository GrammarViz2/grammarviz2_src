package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.slf4j.Logger;

/**
 * Issue #115: CliChecks.readSeries logged skipped tokens verbatim without replacing control
 * characters, capping token length, or bounding the number of logged skipped rows.
 */
public class TestCliChecksLogging {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private static Logger capturingLogger(List<String> messages) {
    return (Logger) Proxy.newProxyInstance(Logger.class.getClassLoader(),
        new Class<?>[] { Logger.class }, (proxy, method, args) -> {
          if ("info".equals(method.getName()) && args != null && args.length >= 1) {
            messages.add(String.valueOf(args[0]));
          }
          return null;
        });
  }

  @Test
  public void replacesControlCharactersInSkippedTokens() throws Exception {
    Path file = tmp.newFile("ctrl.csv").toPath();
    String content = "foo\u001b[31mRED\u001b[0m\n"
        + "bar\u001b]0;TITLE\u0007end\n"
        + "baz\u009b31m\u007f\n"
        + "1.0\n2.0\n";
    Files.writeString(file, content, StandardCharsets.UTF_8);

    List<String> logs = new ArrayList<>();
    double[] series = CliChecks.readSeries(file.toString(), capturingLogger(logs));
    assertEquals(2, series.length);
    assertEquals(List.of("Skipping the row 0 with value \"foo?[31mRED?[0m\"",
        "Skipping the row 0 with value \"bar?]0;TITLE?end\"",
        "Skipping the row 0 with value \"baz?31m?\""), logs);
    for (String msg : logs) {
      for (int i = 0; i < msg.length(); i++) {
        assertFalse("control char in log message: " + msg,
            Character.isISOControl(msg.charAt(i)));
      }
    }
  }

  @Test
  public void capsLengthOfLongSkippedTokens() throws Exception {
    Path file = tmp.newFile("long.csv").toPath();
    Files.writeString(file, "x".repeat(500) + "\n" + "y".repeat(80) + "\n1.0\n",
        StandardCharsets.UTF_8);

    List<String> logs = new ArrayList<>();
    CliChecks.readSeries(file.toString(), capturingLogger(logs));
    assertEquals(List.of("Skipping the row 0 with value \"" + "x".repeat(80) + "...\"",
        "Skipping the row 0 with value \"" + "y".repeat(80) + "\""), logs);
  }

  @Test
  public void capsLoggedSkippedRowCountAndLogsTotal() throws Exception {
    Path file = tmp.newFile("many.csv").toPath();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 250; i++) {
      sb.append("bad").append(i).append('\n');
    }
    sb.append("1.0\n");
    Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);

    List<String> logs = new ArrayList<>();
    CliChecks.readSeries(file.toString(), capturingLogger(logs));
    assertEquals(11, logs.size());
    for (int i = 0; i < 10; i++) {
      assertEquals("Skipping the row 0 with value \"bad" + i + "\"", logs.get(i));
    }
    assertEquals("Skipped 250 rows that are not numbers, the first 10 listed above",
        logs.get(10));
  }

  @Test
  public void tenSkippedRowsNeedNoCountLine() throws Exception {
    Path file = tmp.newFile("ten.csv").toPath();
    Files.writeString(file, "bad\n".repeat(10) + "1.0\n", StandardCharsets.UTF_8);

    List<String> logs = new ArrayList<>();
    CliChecks.readSeries(file.toString(), capturingLogger(logs));
    assertEquals(10, logs.size());
  }
}
