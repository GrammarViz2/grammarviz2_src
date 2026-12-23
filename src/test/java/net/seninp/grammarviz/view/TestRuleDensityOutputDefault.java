package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.seninp.grammarviz.session.UserSession;

/**
 * Issue #115: UserSession defaulted ruleDensityOutputFileName to {@code <cwd>/density_curve.txt}
 * and GrammarvizChartPanel wrote it unconditionally when the rules density view opened. It now
 * defaults to {@code null} like the other outputs, and blank names skip the write.
 */
public class TestRuleDensityOutputDefault {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @Test
  public void ruleDensityOutputDefaultsToNullLikeOtherOutputs() {
    UserSession session = new UserSession();
    assertNull(session.ruleDensityOutputFileName);
    assertNull(session.grammarOutputFileName);
    assertNull(session.anomaliesOutputFileName);
    assertNull(session.chartsSaveFolder);
  }

  /**
   * The default name, "" and "   " write nothing, and an explicit name writes the curve. Run in a
   * child JVM whose working directory is an empty temporary folder, where a default or blank name
   * would put its file; the folder then holds the explicit file only.
   */
  @Test(timeout = 120000)
  public void onlyAnExplicitNameWritesTheCurve() throws Exception {
    Path dir = tmp.newFolder("cwd").toPath();
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    Process p = new ProcessBuilder(java, "-Djava.awt.headless=true", "-cp",
        System.getProperty("java.class.path"), Child.class.getName()).directory(dir.toFile())
        .redirectErrorStream(true).redirectOutput(tmp.newFile("child.log")).start();
    if (!p.waitFor(60, TimeUnit.SECONDS)) {
      p.destroyForcibly().waitFor();
      fail("the child did not exit within 60 s");
    }
    assertEquals(0, p.exitValue());
    try (Stream<Path> files = Files.list(dir)) {
      assertEquals(List.of("explicit-density.txt"),
          files.map(f -> f.getFileName().toString()).collect(Collectors.toList()));
    }
    assertEquals(List.of("4", "5", "6"),
        Files.readAllLines(dir.resolve("explicit-density.txt"), StandardCharsets.UTF_8));
  }

  /**
   * Saves a curve under a new session's default name, then "", "   " and null, then under
   * explicit-density.txt, in the working directory, and waits for every writer.
   */
  public static final class Child {
    public static void main(String[] args) throws Exception {
      GrammarvizChartPanel panel = new GrammarvizChartPanel();
      Field sessionField = GrammarvizChartPanel.class.getDeclaredField("session");
      sessionField.setAccessible(true);
      Method save = GrammarvizChartPanel.class.getDeclaredMethod("saveRuleDensityCurve",
          int[].class);
      save.setAccessible(true);
      UserSession session = new UserSession();
      sessionField.set(panel, session);

      save.invoke(panel, (Object) new int[] { 1, 2, 3 });
      for (String blank : new String[] { "", "   ", null }) {
        session.ruleDensityOutputFileName = blank;
        save.invoke(panel, (Object) new int[] { 1, 2, 3 });
      }
      session.ruleDensityOutputFileName = "explicit-density.txt";
      save.invoke(panel, (Object) new int[] { 4, 5, 6 });
      for (Thread t : Thread.getAllStackTraces().keySet()) {
        if ("rule-density-writer".equals(t.getName())) {
          t.join(10000);
        }
      }
      // AWT may have started threads that keep the JVM alive
      System.exit(0);
    }
  }
}
