package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
    return runIn(null, mainClass, args);
  }

  /** Runs the CLI with the working directory dir, or the build's when dir is null. */
  private static Result runIn(File dir, Class<?> mainClass, String... args)
      throws IOException, InterruptedException {
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-cp",
        System.getProperty("java.class.path"), mainClass.getName()));
    cmd.addAll(Arrays.asList(args));
    File out = File.createTempFile("cli-options", ".out");
    File err = File.createTempFile("cli-options", ".err");
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(err).redirectOutput(out)
          .directory(dir);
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
    // rulings 39 and 76: every error is one line that starts with Error:
    assertEquals(String.join("\n", r.stderr), Arrays.asList("Error: " + message), r.stderr);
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
  public void samplingOptionsAreCheckedForEveryAlgorithm() throws Exception {
    // ruling 88 (GVD2-2): -b and --subsample are checked while parsing, whatever the algorithm,
    // as -w, -p and -a are; before, RRA, HOTSAX and BRUTEFORCE ignored a bad value and exited 0
    String fraction2 = "--subsample must be a fraction in (0, 1], got 2.0";
    String[][] cases = {
        { fraction2, "-alg", "RRA", "-w", "100", "--subsample", "2", "-b",
            "1 2 3 4 5 6 7 8 9" },
        { fraction2, "-alg", "HOTSAX", "-w", "100", "--subsample", "2", "-b",
            "1 2 3 4 5 6 7 8 9" },
        { fraction2, "-alg", "BRUTEFORCE", "-w", "100", "--subsample", "2", "-b",
            "1 2 3 4 5 6 7 8 9" },
        { "the window minimum must be at least 2, got 1: \"1 2 3 4 5 6 7 8 9\"", "-alg", "RRA",
            "-w", "100", "-b", "1 2 3 4 5 6 7 8 9" },
        { "the grid boundaries must contain exactly 9 whitespace-separated integers, got 2:"
            + " \"10 20\"", "-alg", "RRAPRUNED", "-w", "100", "-b", "10 20" },
        { "grid boundary #9 is not an integer: \"x\"", "-alg", "HOTSAX", "-w", "100", "-b",
            "10 100 10 10 50 10 2 12 x" },
        { "--subsample must be a fraction in (0, 1], got 0.0", "-alg", "BRUTEFORCE", "-w", "100",
            "--subsample", "0" },
        // a typed NaN is refused; before, RRASAMPLED took it as "not set"
        { "--subsample must be a fraction in (0, 1], got NaN", "-alg", "RRA", "-w", "100",
            "--subsample", "NaN" },
        { "--subsample must be a fraction in (0, 1], got NaN", "-alg", "RRASAMPLED", "-b",
            "100 110 10 4 5 1 4 5 1", "--subsample", "NaN" } };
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
  public void grammarVizAnomalyRejectsGridsAndWindowsThatCannotRunAndExits1() throws Exception {
    String[][] cases = {
        // GV-2: before, ArrayIndexOutOfBoundsException, exit 1
        { "the PAA minimum must be at least 1, got 0: \"100 120 10 0 2 1 3 5 1\"", "-alg",
            "RRASAMPLED", "-b", "100 120 10 0 2 1 3 5 1" },
        // ruling 6: before, "no valid parameter samples" logged and exit 0
        { "the PAA minimum 30 exceeds the largest window size 20, so the grid samples no point:"
            + " \"10 20 10 30 40 10 2 5 1\"", "-alg", "RRASAMPLED", "-b",
            "10 20 10 30 40 10 2 5 1" },
        { "the window minimum must be at least 2, got -10: \"-10 20 10 2 4 1 3 5 1\"", "-alg",
            "EXPERIMENT", "-b", "-10 20 10 2 4 1 3 5 1" },
        // checked after reading the 2,299 points; before, SAXException or RuntimeException
        // ruling 18: the maximum 3010 is visited
        { "the grid visits window sizes up to 3010, which exceeds the series length 2299",
            "-alg", "RRASAMPLED", "-b", "3000 3010 10 4 6 1 3 5 1" },
        // ruling 7: before, SAXException
        { "the grid visits window sizes up to 600, which exceeds the 575 points --subsample 0.25"
            + " keeps of 2299", "-alg", "EXPERIMENT", "-b", "500 600 100 4 6 1 3 5 1",
            "--subsample", "0.25" },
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
    assertMessageOnly(r, "cannot write output file " + out + ": no such directory "
        + dir.resolve("missing"));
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

  @Test(timeout = 120000)
  public void aGridThatSamplesNoPointIsRejectedBeforeReadingTheData() throws Exception {
    // ruling 6: the input file does not exist, so a message about the grid means it came first
    Path dir = Files.createTempDirectory("cli-options");
    String missing = dir.resolve("missing.csv").toString();
    for (String alg : new String[] { "RRASAMPLED", "EXPERIMENT" }) {
      Result r = run(GrammarVizAnomaly.class, "-i", missing, "-alg", alg, "-b",
          "10 20 10 30 40 10 2 5 1");
      assertMessageOnly(r, "the PAA minimum 30 exceeds the largest window size 20, so the grid"
          + " samples no point: \"10 20 10 30 40 10 2 5 1\"");
      assertEquals(alg, 1, r.exitCode);
    }
    assertEmpty(dir);
  }

  @Test(timeout = 120000)
  public void anEmptySeriesIsRejected() throws Exception {
    // before, "--subsample NaN keeps 0 of the 0 points" without --subsample
    Path dir = Files.createTempDirectory("cli-options");
    Path empty = Files.write(dir.resolve("empty.csv"), new byte[0]);
    for (String alg : new String[] { "RRASAMPLED", "EXPERIMENT" }) {
      Result r = run(GrammarVizAnomaly.class, "-i", empty.toString(), "-alg", alg, "-b",
          "100 120 10 4 6 1 3 5 1");
      assertMessageOnly(r, "the series is empty");
      assertEquals(alg, 1, r.exitCode);
      r = run(GrammarVizAnomaly.class, "-i", empty.toString(), "-alg", alg, "-b",
          "100 120 10 4 6 1 3 5 1", "--subsample", "0.5");
      assertMessageOnly(r, "the series is empty");
      assertEquals(alg, 1, r.exitCode);
    }
  }

  @Test(timeout = 120000)
  public void experimentVisitsTheGridMaxima() throws Exception {
    // ruling 18: EXPERIMENT logs each grid point as "# window,PAA,alphabet,..."; before, the
    // maxima were exclusive and this grid had one point, 100,4,3
    Path dir = Files.createTempDirectory("cli-options");
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-o", dir.resolve("out").toString(),
        "-alg", "EXPERIMENT", "-n", "1", "-b", "100 120 20 4 5 1 3 4 1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertEquals(Arrays.asList("100,4,3", "100,4,4", "100,5,3", "100,5,4", "120,4,3", "120,4,4",
        "120,5,3", "120,5,4"), experimentPoints(r));
  }

  /** The window,PAA,alphabet triples EXPERIMENT logs, one per grid point, in order. */
  private static List<String> experimentPoints(Result r) {
    List<String> points = new ArrayList<>();
    Pattern point = Pattern.compile(".* # (-?\\d+,-?\\d+,-?\\d+),.*");
    for (String line : r.stdout) {
      Matcher m = point.matcher(line);
      if (m.matches()) {
        points.add(m.group(1));
      }
    }
    return points;
  }

  /** The best point RRASAMPLED prints, as "window,PAA,alphabet", or null if it prints none. */
  private static String bestPoint(Result r) {
    Pattern best = Pattern.compile(".*best parameters are SampledPoint "
        + "\\[window=(-?\\d+), paa=(-?\\d+), alphabet=(-?\\d+),.*");
    for (String line : r.stdout) {
      Matcher m = best.matcher(line);
      if (m.matches()) {
        return m.group(1) + "," + m.group(2) + "," + m.group(3);
      }
    }
    return null;
  }

  private static Result sampled(String grid) throws Exception {
    Path dir = Files.createTempDirectory("cli-options");
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-o", dir.resolve("out").toString(),
        "-alg", "RRASAMPLED", "-n", "1", "-b", grid);
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    return r;
  }

  @Test(timeout = 120000)
  public void rraSampledVisitsTheGridMaxima() throws Exception {
    // ruling 18 for the RRASAMPLED loop, which prints only the best point: with the window
    // maximum exclusive, the first grid has no point ("no valid parameter samples") and the
    // second has its best point at window 100, not 120
    assertEquals("120,4,4", bestPoint(sampled("120 120 20 4 5 1 3 4 1")));
    assertEquals("120,5,3", bestPoint(sampled("100 120 20 4 5 1 3 3 1")));
  }

  @Test(timeout = 120000)
  public void aStepPastIntegerMaxValueEndsTheGrid() throws Exception {
    // the grid loops count in long: in int, 100 + 2147483647 wraps to a negative window, the
    // loop goes on, and EXPERIMENT sampled 49 windows (100, 98, 96, ...) that are not in the
    // grid, and RRASAMPLED's best point had window 72
    String grid = "100 100 2147483647 4 4 1 3 3 1";
    Path dir = Files.createTempDirectory("cli-options");
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-o", dir.resolve("out").toString(),
        "-alg", "EXPERIMENT", "-n", "1", "-b", grid);
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertEquals(Arrays.asList("100,4,3"), experimentPoints(r));
    assertEquals("100,4,3", bestPoint(sampled(grid)));
  }

  @Test(timeout = 120000)
  public void anArgumentStartingWithAtIsAFileName() throws Exception {
    // ruling 11: before, JCommander read @ecg.csv as a file of arguments named ecg.csv and the
    // CLIs stopped with "Could not read file ecg.csv"
    Path dir = Files.createTempDirectory("cli-options");
    Files.write(dir.resolve("@ecg.csv"),
        Files.readAllLines(Paths.get(DATA), StandardCharsets.UTF_8).subList(0, 600),
        StandardCharsets.UTF_8);
    Result r = runIn(dir.toFile(), GrammarVizAnomaly.class, "-i", "@ecg.csv", "-alg", "RRA",
        "-w", "100", "-n", "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertTrue(String.join("\n", r.stdout),
        r.stdout.contains(" input file:                  @ecg.csv"));
    r = runIn(dir.toFile(), TS2SequiturGrammar.class, "-d", "@ecg.csv", "-o", "@grammar.txt",
        "-w", "100");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertTrue(Files.size(dir.resolve("@grammar.txt")) > 0);
    r = runIn(dir.toFile(), SamplerAnomaly.class, "-d", "@ecg.csv", "-o", "@anomaly.txt", "-w",
        "100", "-n", "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertEquals(600, Files.readAllLines(dir.resolve("@anomaly.txt")).size());
  }

  /** Writes the first n points of the data with NaN at the given positions. */
  private static Path withNaN(Path dir, String name, int n, int... nanAt) throws IOException {
    List<String> lines = new ArrayList<>(
        Files.readAllLines(Paths.get(DATA), StandardCharsets.UTF_8).subList(0, n));
    for (int i : nanAt) {
      lines.set(i, "NaN");
    }
    return Files.write(dir.resolve(name), lines, StandardCharsets.UTF_8);
  }

  /**
   * The test's own copy of the interpolation rule, so that this test also runs against code
   * without it: a NaN run between i0 and i1 gets x0 + (x1 - x0) * (k - i0) / (i1 - i0), and NaN
   * at either end take the nearest value.
   */
  private static Path imputed(Path nanFile, String name) throws IOException {
    List<String> lines = Files.readAllLines(nanFile, StandardCharsets.UTF_8);
    double[] x = new double[lines.size()];
    for (int i = 0; i < x.length; i++) {
      x[i] = Double.parseDouble(lines.get(i).trim());
    }
    int first = 0;
    while (Double.isNaN(x[first])) {
      first++;
    }
    int last = x.length - 1;
    while (Double.isNaN(x[last])) {
      last--;
    }
    List<String> out = new ArrayList<>();
    int i0 = first;
    for (int k = 0; k < x.length; k++) {
      double v = x[k];
      if (k < first) {
        v = x[first];
      }
      else if (k > last) {
        v = x[last];
      }
      else if (Double.isNaN(v)) {
        int i1 = k;
        while (Double.isNaN(x[i1])) {
          i1++;
        }
        v = x[i0] + (x[i1] - x[i0]) * (double) (k - i0) / (double) (i1 - i0);
      }
      else {
        i0 = k;
      }
      out.add(Double.toString(v));
    }
    return Files.write(nanFile.resolveSibling(name), out, StandardCharsets.UTF_8);
  }

  /**
   * The position and distance of each discord GrammarVizAnomaly prints; the rest of the line has
   * the elapsed time and, for RRA, a distance-call count that varies with the shuffle.
   */
  private static List<String> discords(Result r) {
    Pattern discord = Pattern.compile("discord #\\d+ .*, at (\\d+) distance to closest neighbor:"
        + " ([^,\"]+).*");
    List<String> res = new ArrayList<>();
    for (String line : r.stdout) {
      Matcher m = discord.matcher(line);
      if (m.matches()) {
        res.add(m.group(1) + " " + m.group(2));
      }
    }
    return res;
  }

  @Test(timeout = 120000)
  public void nanValuesAreImputedBeforeAnyWork() throws Exception {
    // ruling 1: a series with NaN gives the results of its imputed copy; before, jmotif-sax
    // mapped the windows holding a NaN to other SAX words, and RRA compared NaN distances
    Path dir = Files.createTempDirectory("cli-options");
    Path nan = withNaN(dir, "nan.csv", 800, 0, 1, 250, 400, 401, 402, 403, 799);
    Path clean = imputed(nan, "imputed.csv");
    for (String alg : new String[] { "RRA", "HOTSAX", "BRUTEFORCE" }) {
      Result a = run(GrammarVizAnomaly.class, "-i", nan.toString(), "-alg", alg, "-w", "100",
          "-n", "2");
      Result b = run(GrammarVizAnomaly.class, "-i", clean.toString(), "-alg", alg, "-w", "100",
          "-n", "2");
      assertEquals(alg + ": " + String.join("\n", a.stderr), 0, a.exitCode);
      assertEquals(alg, discords(b), discords(a));
      assertEquals(alg, 2, discords(a).size());
    }
    Path outNan = dir.resolve("out-nan.txt");
    Path outClean = dir.resolve("out-imputed.txt");
    Result a = run(TS2SequiturGrammar.class, "-d", nan.toString(), "-o", outNan.toString(), "-w",
        "100");
    Result b = run(TS2SequiturGrammar.class, "-d", clean.toString(), "-o", outClean.toString(),
        "-w", "100");
    assertEquals(String.join("\n", a.stderr), 0, a.exitCode);
    assertEquals(0, b.exitCode);
    // the first line names the output file
    List<String> grammarNan = Files.readAllLines(outNan);
    List<String> grammarClean = Files.readAllLines(outClean);
    assertEquals(grammarClean.subList(1, grammarClean.size()),
        grammarNan.subList(1, grammarNan.size()));
    Path sampledNan = dir.resolve("sampled-nan.txt");
    Path sampledClean = dir.resolve("sampled-imputed.txt");
    a = run(SamplerAnomaly.class, "-d", nan.toString(), "-o", sampledNan.toString(), "-w", "100",
        "-n", "2");
    b = run(SamplerAnomaly.class, "-d", clean.toString(), "-o", sampledClean.toString(), "-w",
        "100", "-n", "2");
    assertEquals(String.join("\n", a.stderr), 0, a.exitCode);
    assertEquals(Files.readAllLines(sampledClean), Files.readAllLines(sampledNan));
  }

  @Test(timeout = 120000)
  public void aSeriesOfNaNOnlyPrintsTheMessage() throws Exception {
    Path dir = Files.createTempDirectory("cli-options");
    Path nan = Files.write(dir.resolve("nan.csv"),
        Arrays.asList("NaN", "NaN", "NaN", "NaN", "NaN"), StandardCharsets.UTF_8);
    String message = "unable to impute NaN: all 5 values of the series are NaN";
    Result r = run(GrammarVizAnomaly.class, "-i", nan.toString(), "-alg", "RRA", "-w", "3", "-p",
        "2", "-a", "3");
    assertMessageOnly(r, message);
    assertEquals(1, r.exitCode);
    r = run(TS2SequiturGrammar.class, "-d", nan.toString(), "-o",
        dir.resolve("out.txt").toString(), "-w", "3", "-p", "2", "-a", "3");
    assertMessageOnly(r, message);
    assertEquals(1, r.exitCode);
    r = run(SamplerAnomaly.class, "-d", nan.toString(), "-o", dir.resolve("out.txt").toString(),
        "-w", "3", "-p", "2", "-a", "3");
    assertMessageOnly(r, message);
    assertEquals(255, r.exitCode & 0xFF);
    assertEquals(Arrays.asList("nan.csv"), Arrays.asList(dir.toFile().list()));
  }

}
