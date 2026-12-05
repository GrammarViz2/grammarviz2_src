package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.Test;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.tinker.SamplerAnomaly;

/**
 * Runs each CLI in a child JVM: an unknown option, a missing -i, -d or -o, an unusable output
 * directory, and in GrammarVizAnomaly a bad -b or --subsample or a window longer than the series,
 * prints one message line with no stack trace, exits with the code of the CLI's other parsing
 * errors and writes nothing. Each bad run would succeed without the bad argument;
 * before, the unknown option was ignored (exit 0) and -b and --subsample ended in a stack trace.
 */
public class TestCliOptionsExit {

  private static final String DATA = "data/ecg0606_1.csv";

  private static final String REQUIRED_INPUT = "The following option is required: [--data | -i]";
  private static final String REQUIRED_DATA_IN =
      "The following option is required: [--data_in | -d]";
  private static final String REQUIRED_DATA_OUT =
      "The following option is required: [--data_out | -o]";

  /** The child's exit code, stdout and stderr lines. */
  private static final class Result {
    final int exitCode;
    final List<String> stdout;
    final List<String> stderr;

    Result(int exitCode, List<String> stdout, List<String> stderr) {
      this.exitCode = exitCode;
      this.stdout = stdout;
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
    File out = File.createTempFile("cli-options", ".out");
    File err = File.createTempFile("cli-options", ".err");
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(err).redirectOutput(out);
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
      return new Result(p.exitValue(), Files.readAllLines(out.toPath(), StandardCharsets.UTF_8),
          Files.readAllLines(err.toPath(), StandardCharsets.UTF_8));
    }
    finally {
      Files.deleteIfExists(out.toPath());
      Files.deleteIfExists(err.toPath());
    }
  }

  private static void assertMessageOnly(Result r, String message) {
    assertEquals(String.join("\n", r.stderr), Arrays.asList(message), r.stderr);
  }

  private static void assertEmpty(Path dir) throws IOException {
    try (Stream<Path> files = Files.list(dir)) {
      assertEquals("files written", 0, files.count());
    }
  }

  @Test(timeout = 120000)
  public void grammarVizAnomalyRejectsBadArgumentsAndExits1() throws Exception {
    String[][] cases = {
        { "unknown option: --bogus", "-w", "100", "--bogus", "5" },
        { "unexpected argument: stray", "-w", "100", "stray" },
        { "the grid boundaries must contain exactly 9 whitespace-separated integers, got 2:"
            + " \"10 20\"", "-alg", "RRASAMPLED", "-b", "10 20" },
        { "the grid boundaries must contain exactly 9 whitespace-separated integers, got 2:"
            + " \"10 20\"", "-alg", "EXPERIMENT", "-b", "10 20" },
        { "--subsample must be a fraction in (0, 1], got 2.0", "-alg", "RRASAMPLED", "-b",
            "50 150 50 3 7 2 3 7 2", "--subsample", "2" },
        // moved from TestSamplingArgs, which called main in the test JVM
        { "--subsample must be a fraction in (0, 1], got 1.5", "-alg", "RRASAMPLED", "-b",
            "100 110 10 4 5 1 4 5 1", "-n", "1", "--subsample", "1.5" },
        { "--subsample must be a fraction in (0, 1], got 1.5", "-alg", "EXPERIMENT", "-b",
            "100 110 10 4 5 1 4 5 1", "-n", "1", "--subsample", "1.5" } };
    for (String[] c : cases) {
      Path dir = Files.createTempDirectory("cli-options");
      List<String> args = new ArrayList<>(
          Arrays.asList("-i", DATA, "-o", dir.resolve("out").toString()));
      args.addAll(Arrays.asList(c).subList(1, c.length));
      Result r = run(GrammarVizAnomaly.class, args.toArray(new String[0]));
      assertMessageOnly(r, c[0]);
      assertEquals(c[0], 1, r.exitCode);
      assertEmpty(dir);
    }
  }

  @Test(timeout = 120000)
  public void grammarVizAnomalyRejectsGridsAndWindowsThatCannotRunAndExits1() throws Exception {
    String[][] cases = {
        // GV-2: before, ArrayIndexOutOfBoundsException, exit 1
        { "the PAA minimum must be at least 1, got 0: \"100 120 10 0 2 1 3 5 1\"", "-alg",
            "RRASAMPLED", "-b", "100 120 10 0 2 1 3 5 1" },
        // before, "no valid parameter samples" logged and exit 0
        { "the window minimum 100 equals its maximum, which is exclusive, so the grid is empty:"
            + " \"100 100 10 4 4 1 3 3 1\"", "-alg", "RRASAMPLED", "-b",
            "100 100 10 4 4 1 3 3 1" },
        { "the window minimum must be at least 2, got -10: \"-10 20 10 2 4 1 3 5 1\"", "-alg",
            "EXPERIMENT", "-b", "-10 20 10 2 4 1 3 5 1" },
        // checked after reading the 2,299 points; before, SAXException or RuntimeException
        { "the grid visits window sizes up to 3000, which exceeds the series length 2299",
            "-alg", "RRASAMPLED", "-b", "3000 3010 10 4 6 1 3 5 1" },
        { "--subsample 1.0E-9 keeps 0 of the 2299 points", "-alg", "RRASAMPLED", "-b",
            "100 120 10 4 6 1 3 5 1", "--subsample", "1e-9" },
        { "the window size 3000 exceeds the series length 2299", "-alg", "RRA", "-w", "3000" },
        { "the window size 3000 exceeds the series length 2299", "-alg", "BRUTEFORCE", "-w",
            "3000" } };
    for (String[] c : cases) {
      Path dir = Files.createTempDirectory("cli-options");
      List<String> args = new ArrayList<>(
          Arrays.asList("-i", DATA, "-o", dir.resolve("out").toString(), "-n", "1"));
      args.addAll(Arrays.asList(c).subList(1, c.length));
      Result r = run(GrammarVizAnomaly.class, args.toArray(new String[0]));
      assertMessageOnly(r, c[0]);
      assertEquals(c[0], 1, r.exitCode);
      assertEmpty(dir);
    }
  }

  @Test(timeout = 120000)
  public void missingInputOrOutputOptionsPrintTheMessageAndExit1() throws Exception {
    // GV-9: before, a NullPointerException stack trace
    Result r = run(GrammarVizAnomaly.class, "-alg", "RRA", "-w", "100", "-p", "4", "-a", "4");
    assertMessageOnly(r, REQUIRED_INPUT);
    assertEquals(1, r.exitCode);
    Path dir = Files.createTempDirectory("cli-options");
    String out = dir.resolve("out.txt").toString();
    r = run(TS2SequiturGrammar.class, "-o", out, "-w", "100", "-p", "4", "-a", "4");
    assertMessageOnly(r, REQUIRED_DATA_IN);
    assertEquals(1, r.exitCode);
    r = run(TS2SequiturGrammar.class, "-d", DATA, "-w", "100", "-p", "4", "-a", "4");
    assertMessageOnly(r, REQUIRED_DATA_OUT);
    assertEquals(1, r.exitCode);
    assertEmpty(dir);
  }

  @Test(timeout = 120000)
  public void ts2SequiturGrammarRejectsAMissingOutputDirectoryAndExits1() throws Exception {
    // GV-9: before, RulesWriter logged the FileNotFoundException and the CLI exited 0
    Path dir = Files.createTempDirectory("cli-options");
    String out = dir.resolve("missing").resolve("out.txt").toString();
    Result r = run(TS2SequiturGrammar.class, "-d", DATA, "-o", out, "-w", "100", "-p", "4", "-a",
        "4");
    assertMessageOnly(r, "cannot write the output file " + out + ": the directory "
        + dir.resolve("missing") + " does not exist");
    assertEquals(1, r.exitCode);
    assertEmpty(dir);
  }

  @Test(timeout = 120000)
  public void ts2SequiturGrammarRejectsAnUnknownOptionAndExits1() throws Exception {
    Path dir = Files.createTempDirectory("cli-options");
    Result r = run(TS2SequiturGrammar.class, "-d", DATA, "-o",
        dir.resolve("out.txt").toString(), "--bogus", "5");
    assertMessageOnly(r, "unknown option: --bogus");
    assertEquals(1, r.exitCode);
    assertEmpty(dir);
  }

  @Test(timeout = 120000)
  public void samplerAnomalyRejectsAnUnknownOptionAndExits255() throws Exception {
    Path dir = Files.createTempDirectory("cli-options");
    Result r = run(SamplerAnomaly.class, "-d", DATA, "-o", dir.resolve("out.txt").toString(),
        "-w", "100", "-p", "4", "-a", "4", "--bogus", "5");
    assertMessageOnly(r, "unknown option: --bogus");
    // System.exit(-1): 255 on Linux and macOS, -1 on Windows
    assertEquals(255, r.exitCode & 0xFF);
    assertEmpty(dir);
  }

  @Test(timeout = 120000)
  public void samplerAnomalyHelpPrintsTheUsageAndExits0() throws Exception {
    for (String help : new String[] { "--help", "-h" }) {
      Result r = run(SamplerAnomaly.class, help);
      assertEquals(help + ": " + String.join("\n", r.stderr), 0, r.exitCode);
      assertEquals(help, "Usage: <main class> [options]", r.stdout.get(0));
      assertTrue(help, r.stdout.contains("    --help, -h"));
      assertEquals(help, Arrays.asList(), r.stderr);
    }
  }

}
