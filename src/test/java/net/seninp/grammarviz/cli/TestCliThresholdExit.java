package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.tinker.SamplerAnomaly;

/**
 * Runs each CLI in a child JVM with --threshold 0 and Infinity: stderr must be the one-line
 * message with no stack trace, and the exit code the one the CLI's other parsing errors use. The
 * CLIs call System.exit, so they cannot run in the test JVM. Before rulings 10 and 19
 * (2026-12-05), Infinity was accepted.
 */
public class TestCliThresholdExit {

  private static final String MESSAGE = "normalization threshold must be finite and > 0, got 0.0";
  private static final String INFINITY_MESSAGE =
      "normalization threshold must be finite and > 0, got Infinity";

  /** The child's exit code and stderr lines. */
  private static final class Result {
    final int exitCode;
    final List<String> stderr;

    Result(int exitCode, List<String> stderr) {
      this.exitCode = exitCode;
      this.stderr = stderr;
    }
  }

  private static Result run(Class<?> mainClass, String... args)
      throws IOException, InterruptedException {
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-cp",
        System.getProperty("java.class.path"), mainClass.getName()));
    cmd.addAll(Arrays.asList(args));
    File err = File.createTempFile("cli-threshold", ".err");
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(err)
          .redirectOutput(ProcessBuilder.Redirect.DISCARD);
      // the JVM prints "Picked up ..." on stderr when either is set, and stderr is compared exactly
      pb.environment().remove("JAVA_TOOL_OPTIONS");
      pb.environment().remove("JDK_JAVA_OPTIONS");
      Process p = pb.start();
      boolean exited;
      try {
        exited = p.waitFor(60, TimeUnit.SECONDS);
      }
      catch (InterruptedException e) {
        // the test's own timeout interrupts the wait: kill the child here too
        p.destroyForcibly();
        throw e;
      }
      if (!exited) {
        // kill the child, which would otherwise outlive the test and the build
        p.destroyForcibly().waitFor();
        fail(mainClass.getSimpleName() + " did not exit within 60 s");
      }
      return new Result(p.exitValue(), Files.readAllLines(err.toPath(), StandardCharsets.UTF_8));
    }
    finally {
      Files.deleteIfExists(err.toPath());
    }
  }

  private static void assertMessageOnly(Result r) {
    assertMessageOnly(r, MESSAGE);
  }

  private static void assertMessageOnly(Result r, String message) {
    // rulings 39 and 76: every error is one line that starts with Error:
    assertEquals(String.join("\n", r.stderr), Arrays.asList("Error: " + message), r.stderr);
  }

  @Test(timeout = 120000)
  public void grammarVizAnomalyPrintsTheMessageAndExits1() throws Exception {
    Result r = run(GrammarVizAnomaly.class, "--threshold", "0");
    assertMessageOnly(r);
    assertEquals(1, r.exitCode);
  }

  @Test(timeout = 120000)
  public void ts2SequiturGrammarPrintsTheMessageAndExits1() throws Exception {
    Result r = run(TS2SequiturGrammar.class, "--threshold", "0");
    assertMessageOnly(r);
    assertEquals(1, r.exitCode);
  }

  @Test(timeout = 120000)
  public void samplerAnomalyPrintsTheMessageAndExits255() throws Exception {
    Result r = run(SamplerAnomaly.class, "--threshold", "0");
    assertMessageOnly(r);
    // System.exit(-1): 255 on Linux and macOS, -1 on Windows
    assertEquals(255, r.exitCode & 0xFF);
  }

  @Test(timeout = 120000)
  public void infinityGetsTheSameMessageAndExitCode() throws Exception {
    Result r = run(GrammarVizAnomaly.class, "--threshold", "Infinity");
    assertMessageOnly(r, INFINITY_MESSAGE);
    assertEquals(1, r.exitCode);
    r = run(TS2SequiturGrammar.class, "--threshold", "Infinity");
    assertMessageOnly(r, INFINITY_MESSAGE);
    assertEquals(1, r.exitCode);
    r = run(SamplerAnomaly.class, "--threshold", "Infinity");
    assertMessageOnly(r, INFINITY_MESSAGE);
    assertEquals(255, r.exitCode & 0xFF);
  }

}
