package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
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
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Assume;
import org.junit.Test;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.tinker.SamplerAnomaly;

/**
 * Runs the three CLIs in a child JVM on the audit-2 cases (GV2-P1-02 to -07): the missing-value
 * tokens of ruling 37, the infinite values of ruling 24, the -w, -p, -a and -n ranges and the
 * errors after parsing of rulings 39, 75 and 76, and SamplerAnomaly under ruling 83. Each error
 * is one {@code Error:} line on stderr with the CLI's exit code (1; SamplerAnomaly 255), and no
 * file is written. Before, the tokens were skipped, infinite values were kept, and the other
 * cases ended in a stack trace or exited 0.
 */
public class TestCliErrorLines {

  private static final String DATA = "data/ecg0606_1.csv";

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

  /** Runs the CLI with the given working directory, or this JVM's if null. */
  private static Result runIn(Path dir, Class<?> mainClass, String... args)
      throws IOException, InterruptedException {
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-cp",
        System.getProperty("java.class.path"), mainClass.getName()));
    cmd.addAll(Arrays.asList(args));
    File out = File.createTempFile("cli-errors", ".out");
    File err = File.createTempFile("cli-errors", ".err");
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(err).redirectOutput(out);
      if (dir != null) {
        pb.directory(dir.toFile());
      }
      // the JVM prints "Picked up ..." on stderr when either is set, and stderr is compared exactly
      pb.environment().remove("JAVA_TOOL_OPTIONS");
      pb.environment().remove("JDK_JAVA_OPTIONS");
      Process p = pb.start();
      boolean exited;
      try {
        exited = p.waitFor(60, TimeUnit.SECONDS);
      }
      catch (InterruptedException e) {
        p.destroyForcibly();
        throw e;
      }
      if (!exited) {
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

  /** Asserts one Error: line and the exit code, 255 for SamplerAnomaly (System.exit(-1)). */
  private static void assertError(Class<?> mainClass, String message, Result r) {
    assertEquals(String.join("\n", r.stderr), Arrays.asList("Error: " + message), r.stderr);
    int code = SamplerAnomaly.class.equals(mainClass) ? 255 : 1;
    assertEquals(message, code, r.exitCode & 0xFF);
  }

  private static void assertFiles(Path dir, String... names) throws IOException {
    try (Stream<Path> files = Files.list(dir)) {
      List<String> found = new ArrayList<>();
      files.forEach(f -> found.add(f.getFileName().toString()));
      found.sort(null);
      List<String> expected = new ArrayList<>(Arrays.asList(names));
      expected.sort(null);
      assertEquals("files in " + dir, expected, found);
    }
  }

  /** The first n points of the data, with the given token on the given lines. */
  private static Path withTokens(Path dir, String name, int n, String token, int... at)
      throws IOException {
    List<String> lines = new ArrayList<>(
        Files.readAllLines(Paths.get(DATA), StandardCharsets.UTF_8).subList(0, n));
    for (int i : at) {
      lines.set(i, token);
    }
    return Files.write(dir.resolve(name), lines, StandardCharsets.UTF_8);
  }

  /** The position and distance of each discord GrammarVizAnomaly prints. */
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

  // ruling 37: nan, NA and blank lines are NaN, imputed in place; before, they were skipped and
  // every later point moved up (ECG 0606: the first RRA discord moved from 419 to 415)

  @Test(timeout = 300000)
  public void missingValueTokensGiveTheResultsOfNaN() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    int[] at = { 0, 250, 400, 401, 402, 403, 799 };
    Path nan = withTokens(dir, "NaN.csv", 800, "NaN", at);
    for (String token : new String[] { "nan", "NA", "" }) {
      Path tok = withTokens(dir, "tok" + token + ".csv", 800, token, at);
      for (String alg : new String[] { "RRA", "HOTSAX" }) {
        Result a = run(GrammarVizAnomaly.class, "-i", tok.toString(), "-alg", alg, "-w", "100",
            "-n", "2");
        Result b = run(GrammarVizAnomaly.class, "-i", nan.toString(), "-alg", alg, "-w", "100",
            "-n", "2");
        assertEquals(token + " " + alg + ": " + String.join("\n", a.stderr), 0, a.exitCode);
        assertEquals(token + " " + alg, discords(b), discords(a));
        assertEquals(token + " " + alg, 2, discords(a).size());
      }
      Path outTok = dir.resolve("grammar-tok" + token + ".txt");
      Path outNan = dir.resolve("grammar-NaN" + token + ".txt");
      Result a = run(TS2SequiturGrammar.class, "-d", tok.toString(), "-o", outTok.toString(),
          "-w", "100");
      Result b = run(TS2SequiturGrammar.class, "-d", nan.toString(), "-o", outNan.toString(),
          "-w", "100");
      assertEquals(token + ": " + String.join("\n", a.stderr), 0, a.exitCode);
      assertEquals(0, b.exitCode);
      // the first line names the output file
      List<String> gTok = Files.readAllLines(outTok);
      List<String> gNan = Files.readAllLines(outNan);
      assertEquals(token, gNan.subList(1, gNan.size()), gTok.subList(1, gTok.size()));
      Path sTok = dir.resolve("sampled-tok" + token + ".txt");
      Path sNan = dir.resolve("sampled-NaN" + token + ".txt");
      a = run(SamplerAnomaly.class, "-d", tok.toString(), "-o", sTok.toString(), "-w", "100",
          "-n", "2");
      b = run(SamplerAnomaly.class, "-d", nan.toString(), "-o", sNan.toString(), "-w", "100",
          "-n", "2");
      assertEquals(token + ": " + String.join("\n", a.stderr), 0, a.exitCode);
      List<String> out = Files.readAllLines(sTok);
      assertEquals(token, 800, out.size());
      assertEquals(token, Files.readAllLines(sNan), out);
    }
  }

  @Test(timeout = 300000)
  public void otherTextRowsAreSkippedWithOneInfoLineEach() throws Exception {
    // as jmotif-sax's reader logged them; the position is the number of values read before
    Path dir = Files.createTempDirectory("cli-errors");
    List<String> lines = new ArrayList<>(
        Files.readAllLines(Paths.get(DATA), StandardCharsets.UTF_8).subList(0, 800));
    lines.add(0, "value");
    lines.add(101, "N/A");
    Path in = Files.write(dir.resolve("in.csv"), lines, StandardCharsets.UTF_8);
    Result[] runs = {
        run(GrammarVizAnomaly.class, "-i", in.toString(), "-w", "100", "-n", "1"),
        run(TS2SequiturGrammar.class, "-d", in.toString(), "-o", dir.resolve("g.txt").toString(),
            "-w", "100"),
        run(SamplerAnomaly.class, "-d", in.toString(), "-o", dir.resolve("s.txt").toString(),
            "-w", "100", "-n", "1") };
    for (Result r : runs) {
      assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
      String out = String.join("\n", r.stdout);
      assertTrue(out, out.contains("Skipping the row 0 with value \"value\""));
      assertTrue(out, out.contains("Skipping the row 100 with value \"N/A\""));
      // at INFO, the fat jar's level; the test JVM also prints DEBUG lines
      for (String line : r.stdout) {
        if (line.contains("Skipping the row")) {
          assertTrue(line, line.contains(" INFO "));
        }
      }
    }
    assertEquals(800, Files.readAllLines(dir.resolve("s.txt")).size());
  }

  // ruling 24: an infinite value stops the run; before, every CLI ran on it and exited 0

  @Test(timeout = 300000)
  public void infiniteValuesAreRejected() throws Exception {
    String[][] cases = { { "Infinity", "Inf" }, { "-Infinity", "-Inf" }, { "inf", "Inf" },
        { "-inf", "-Inf" }, { "1e400", "Inf" } };
    for (String[] c : cases) {
      Path dir = Files.createTempDirectory("cli-errors");
      Path in = withTokens(dir, "in.csv", 800, c[0], 399);
      String message = "series must be finite, got " + c[1] + " at index 399";
      for (String alg : new String[] { "RRA", "RRAPRUNED", "HOTSAX", "BRUTEFORCE" }) {
        Result r = run(GrammarVizAnomaly.class, "-i", in.toString(), "-alg", alg, "-w", "100",
            "-n", "1", "-o", dir.resolve("p").toString());
        assertError(GrammarVizAnomaly.class, message, r);
      }
      assertError(TS2SequiturGrammar.class, message, run(TS2SequiturGrammar.class, "-d",
          in.toString(), "-o", dir.resolve("g.txt").toString(), "-w", "100"));
      assertError(SamplerAnomaly.class, message, run(SamplerAnomaly.class, "-d", in.toString(),
          "-o", dir.resolve("s.txt").toString(), "-w", "100", "-n", "1"));
      assertFiles(dir, "in.csv");
    }
  }

  // ruling 49: a filled value that overflows is rejected; before, the gap was filled with
  // -Infinity and the CLIs exited 0 (RRA: 419, 0, 1861, the signature of an infinite value)

  @Test(timeout = 300000)
  public void aFilledValueThatOverflowsIsRejected() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    List<String> lines = new ArrayList<>(
        Files.readAllLines(Paths.get(DATA), StandardCharsets.UTF_8).subList(0, 800));
    lines.set(399, "1.7e308");
    lines.set(400, "NaN");
    lines.set(401, "-1.7e308");
    Path in = Files.write(dir.resolve("in.csv"), lines, StandardCharsets.UTF_8);
    String message = "series must be finite, got -Inf at index 400";
    assertError(GrammarVizAnomaly.class, message, run(GrammarVizAnomaly.class, "-i",
        in.toString(), "-w", "100", "-n", "1", "-o", dir.resolve("p").toString()));
    assertError(TS2SequiturGrammar.class, message, run(TS2SequiturGrammar.class, "-d",
        in.toString(), "-o", dir.resolve("g.txt").toString(), "-w", "100"));
    assertError(SamplerAnomaly.class, message, run(SamplerAnomaly.class, "-d", in.toString(),
        "-o", dir.resolve("s.txt").toString(), "-w", "100", "-n", "1"));
    assertFiles(dir, "in.csv");
  }

  // ruling 84: no arguments is a missing required option; before, the usage went to stdout and
  // the CLIs exited 0

  @Test(timeout = 300000)
  public void noArgumentsIsAMissingOptionAndPrintsTheUsage() throws Exception {
    Object[][] cases = { { GrammarVizAnomaly.class, new String[] { "[--data | -i]" } },
        { TS2SequiturGrammar.class, new String[] { "[--data_in | -d]", "[--data_out | -o]" } },
        { SamplerAnomaly.class, new String[] { "[--data | -d]", "[--out | -o]" } } };
    for (Object[] c : cases) {
      Class<?> cls = (Class<?>) c[0];
      String[] missing = (String[]) c[1];
      Result r = run(cls);
      String name = cls.getSimpleName();
      assertEquals(name, SamplerAnomaly.class.equals(cls) ? 255 : 1, r.exitCode & 0xFF);
      assertEquals(name, Arrays.asList(), r.stdout);
      String first = r.stderr.get(0);
      assertTrue(first, first.startsWith(missing.length == 1
          ? "Error: The following option is required: "
          : "Error: The following options are required: "));
      for (String m : missing) {
        assertTrue(first, first.contains(m));
      }
      // the usage follows, as --help prints it
      Result help = run(cls, "--help");
      assertEquals(name, 0, help.exitCode);
      assertEquals(name, help.stdout, r.stderr.subList(1, r.stderr.size()));
    }
  }

  @Test(timeout = 300000)
  public void aWindowAsLongAsTheSeriesIsAccepted() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    Path in = withTokens(dir, "in.csv", 300, "NaN");
    Result r = run(GrammarVizAnomaly.class, "-i", in.toString(), "-alg", "BRUTEFORCE", "-w",
        "300", "-n", "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    r = run(TS2SequiturGrammar.class, "-d", in.toString(), "-o",
        dir.resolve("g.txt").toString(), "-w", "300");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    r = run(SamplerAnomaly.class, "-d", in.toString(), "-o", dir.resolve("s.txt").toString(),
        "-w", "300", "-n", "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertEquals(300, Files.readAllLines(dir.resolve("s.txt")).size());
  }

  @Test(timeout = 300000)
  public void anUnreadableInputIsAnError() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    Path in = withTokens(dir, "in.csv", 300, "NaN");
    try {
      Assume.assumeTrue(in.toFile().setReadable(false) && !Files.isReadable(in));
      String message = "cannot read input file " + in + ": permission denied";
      assertError(GrammarVizAnomaly.class, message,
          run(GrammarVizAnomaly.class, "-i", in.toString(), "-w", "100"));
      assertError(TS2SequiturGrammar.class, message, run(TS2SequiturGrammar.class, "-d",
          in.toString(), "-o", dir.resolve("g.txt").toString(), "-w", "100"));
      assertError(SamplerAnomaly.class, message, run(SamplerAnomaly.class, "-d", in.toString(),
          "-o", dir.resolve("s.txt").toString(), "-w", "100"));
      assertFiles(dir, "in.csv");
    }
    finally {
      in.toFile().setReadable(true);
    }
  }

  // rulings 5 and 39: the ranges are checked while parsing; before, -w 1 and -p 0 exited 0 with
  // no discord, -w 0, -p -3, -a 21 and -n -1 ended in a stack trace

  @Test(timeout = 300000)
  public void grammarVizAnomalyChecksTheRanges() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    String p = dir.resolve("p").toString();
    String[][] cases = { { "the window size must be at least 2, got 1", "-w", "1", "-p", "1" },
        { "the window size must be at least 2, got 0", "-w", "0" },
        { "the window size must be at least 2, got -5", "-w", "-5" },
        { "the window size must be at least 2, got 1", "-alg", "BRUTEFORCE", "-w", "1" },
        { "the PAA size must be at least 1, got 0", "-w", "100", "-p", "0" },
        { "the PAA size must be at least 1, got -3", "-alg", "HOTSAX", "-w", "100", "-p", "-3" },
        { "the PAA size 20 exceeds the window size 10", "-w", "10", "-p", "20" },
        { "the PAA size 20 exceeds the window size 10", "-alg", "HOTSAX", "-w", "10", "-p",
            "20" },
        { "the alphabet size must be in 2..20, the range NormalAlphabet supports, got 1", "-w",
            "100", "-a", "1" },
        { "the alphabet size must be in 2..20, the range NormalAlphabet supports, got 21", "-w",
            "100", "-a", "21" },
        { "the number of discords must be at least 1, got 0", "-w", "100", "-n", "0" },
        { "the number of discords must be at least 1, got -1", "-alg", "HOTSAX", "-w", "100",
            "-n", "-1" },
        { "the span cache budget must be >= 0 MiB (Infinity for no cap), got -1.0", "-w", "100",
            "--span_cache_mb", "-1" },
        { "the span cache budget must be >= 0 MiB (Infinity for no cap), got NaN", "-w", "100",
            "--span_cache_mb", "NaN" },
        { "Invalid value for -alg parameter. Allowed values:[BRUTEFORCE, HOTSAX, RRA, RRAPRUNED,"
            + " RRASAMPLED, EXPERIMENT]", "-alg", "FOO" } };
    for (String[] c : cases) {
      List<String> args = new ArrayList<>(Arrays.asList("-i", DATA, "-o", p));
      args.addAll(Arrays.asList(c).subList(1, c.length));
      Result r = run(GrammarVizAnomaly.class, args.toArray(new String[0]));
      assertError(GrammarVizAnomaly.class, c[0], r);
      // the parameters are not printed: the run stops while parsing
      assertEquals(c[0], Arrays.asList(), r.stdout);
    }
    assertFiles(dir);
    // BRUTEFORCE does not use -p, so the default PAA size 4 may exceed a window of 2
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-alg", "BRUTEFORCE", "-w", "2", "-n",
        "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
  }

  @Test(timeout = 300000)
  public void ts2SequiturGrammarAndSamplerCheckTheRanges() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    String out = dir.resolve("out.txt").toString();
    String[][] cases = { { "the window size must be at least 2, got 0", "-w", "0" },
        { "the PAA size must be at least 1, got 0", "-w", "100", "-p", "0" },
        { "the PAA size 20 exceeds the window size 10", "-w", "10", "-p", "20" },
        { "the alphabet size must be in 2..20, the range NormalAlphabet supports, got 21", "-w",
            "100", "-a", "21" } };
    for (String[] c : cases) {
      List<String> args = new ArrayList<>(Arrays.asList("-d", DATA, "-o", out));
      args.addAll(Arrays.asList(c).subList(1, c.length));
      assertError(TS2SequiturGrammar.class, c[0],
          run(TS2SequiturGrammar.class, args.toArray(new String[0])));
      assertError(SamplerAnomaly.class, c[0],
          run(SamplerAnomaly.class, args.toArray(new String[0])));
    }
    assertError(SamplerAnomaly.class, "the number of discords must be at least 1, got 0",
        run(SamplerAnomaly.class, "-d", DATA, "-o", out, "-w", "100", "-n", "0"));
    assertFiles(dir);
  }

  // rulings 39 and 75: errors after parsing

  @Test(timeout = 300000)
  public void inputErrorsAreOneLine() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    String missing = dir.resolve("missing.csv").toString();
    String out = dir.resolve("out.txt").toString();
    String noFile = "cannot read input file " + missing + ": no such file";
    String isDir = "cannot read input file " + dir + ": it is a directory";
    assertError(GrammarVizAnomaly.class, noFile, run(GrammarVizAnomaly.class, "-i", missing));
    assertError(GrammarVizAnomaly.class, isDir,
        run(GrammarVizAnomaly.class, "-i", dir.toString()));
    assertError(TS2SequiturGrammar.class, noFile,
        run(TS2SequiturGrammar.class, "-d", missing, "-o", out));
    assertError(TS2SequiturGrammar.class, isDir,
        run(TS2SequiturGrammar.class, "-d", dir.toString(), "-o", out));
    assertError(SamplerAnomaly.class, noFile, run(SamplerAnomaly.class, "-d", missing, "-o", out));
    assertError(SamplerAnomaly.class, isDir,
        run(SamplerAnomaly.class, "-d", dir.toString(), "-o", out));
    Path empty = Files.write(dir.resolve("empty.csv"), new byte[0]);
    Path one = Files.write(dir.resolve("one.csv"), "1.5\n".getBytes(StandardCharsets.UTF_8));
    assertError(GrammarVizAnomaly.class, "the series is empty",
        run(GrammarVizAnomaly.class, "-i", empty.toString(), "-w", "2", "-p", "2"));
    assertError(GrammarVizAnomaly.class, "the series is empty", run(GrammarVizAnomaly.class,
        "-i", empty.toString(), "-alg", "BRUTEFORCE", "-w", "2"));
    assertError(TS2SequiturGrammar.class, "the series is empty",
        run(TS2SequiturGrammar.class, "-d", empty.toString(), "-o", out, "-w", "2", "-p", "2"));
    assertError(SamplerAnomaly.class, "the series is empty",
        run(SamplerAnomaly.class, "-d", empty.toString(), "-o", out, "-w", "2", "-p", "2"));
    assertError(TS2SequiturGrammar.class, "the window size 2 exceeds the series length 1",
        run(TS2SequiturGrammar.class, "-d", one.toString(), "-o", out, "-w", "2", "-p", "2"));
    assertError(TS2SequiturGrammar.class, "the window size 3000 exceeds the series length 2299",
        run(TS2SequiturGrammar.class, "-d", DATA, "-o", out, "-w", "3000"));
    assertError(SamplerAnomaly.class, "the window size 3000 exceeds the series length 2299",
        run(SamplerAnomaly.class, "-d", DATA, "-o", out, "-w", "3000"));
    assertFiles(dir, "empty.csv", "one.csv");
  }

  @Test(timeout = 300000)
  public void outputErrorsAreOneLineBeforeAnyWork() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    Path noDir = dir.resolve("no-such-dir");
    // before, the discords were printed, then a FileNotFoundException stack trace
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-alg", "RRA", "-w", "100", "-n", "1",
        "-o", noDir.resolve("x").toString());
    assertError(GrammarVizAnomaly.class, "cannot write output file "
        + noDir.resolve("x_coverage.txt") + ": no such directory " + noDir, r);
    assertTrue(String.join("\n", r.stdout), discords(r).isEmpty());
    // the distances file is checked too
    Path ro = Files.write(dir.resolve("q_distances.txt"), new byte[0]);
    if (ro.toFile().setWritable(false) && !Files.isWritable(ro)) {
      r = run(GrammarVizAnomaly.class, "-i", DATA, "-alg", "RRA", "-w", "100", "-n", "1", "-o",
          dir.resolve("q").toString());
      assertError(GrammarVizAnomaly.class, "cannot write output file " + ro
          + ": permission denied", r);
      ro.toFile().setWritable(true);
    }
    Files.delete(ro);
    // HOTSAX and BRUTEFORCE write no -o file, so they do not check it
    r = run(GrammarVizAnomaly.class, "-i", DATA, "-alg", "HOTSAX", "-w", "100", "-n", "1", "-o",
        noDir.resolve("x").toString());
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertError(SamplerAnomaly.class, "cannot write output file " + noDir.resolve("s.txt")
        + ": no such directory " + noDir, run(SamplerAnomaly.class, "-d", DATA, "-o",
            noDir.resolve("s.txt").toString(), "-w", "100"));
    assertFiles(dir);
  }

  @Test(timeout = 300000)
  public void aReadOnlyOutputFileIsAnError() throws Exception {
    // GV2-P1-07: before, TS2SequiturGrammar logged "Permission denied" and exited 0
    Path dir = Files.createTempDirectory("cli-errors");
    Path ro = Files.write(dir.resolve("ro.txt"), new byte[0]);
    try {
      Assume.assumeTrue(ro.toFile().setWritable(false) && !Files.isWritable(ro));
      String message = "cannot write output file " + ro + ": permission denied";
      assertError(TS2SequiturGrammar.class, message,
          run(TS2SequiturGrammar.class, "-d", DATA, "-o", ro.toString(), "-w", "100"));
      assertError(SamplerAnomaly.class, message,
          run(SamplerAnomaly.class, "-d", DATA, "-o", ro.toString(), "-w", "100"));
      assertEquals(0, Files.size(ro));
    }
    finally {
      ro.toFile().setWritable(true);
    }
  }

  // ruling 83: SamplerAnomaly is treated like the other CLIs

  @Test(timeout = 300000)
  public void samplerRequiresItsFilesHonoursTheAlgorithmAndPrintsItsParameters()
      throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    String out = dir.resolve("s.txt").toString();
    // before, a NullPointerException stack trace
    assertError(SamplerAnomaly.class, "The following option is required: [--data | -d]",
        run(SamplerAnomaly.class, "-o", out));
    assertError(SamplerAnomaly.class, "The following option is required: [--out | -o]",
        run(SamplerAnomaly.class, "-d", DATA));
    assertError(SamplerAnomaly.class,
        "Invalid value for --algorithm parameter. Allowed values:[Sequitur, RePair]",
        run(SamplerAnomaly.class, "-d", DATA, "-o", out, "--algorithm", "FOO"));
    assertFiles(dir);
    // -w 60: at -w 100 the two grammars find the same two discords on ecg0606. At threshold
    // 0.5 almost every ecg0606 span is flat (the series SD is 0.376), flat spans compare as
    // zeros (ruling 86), and both grammars stop after the same one discord
    String[] common = { "-d", DATA, "-w", "60", "-p", "4", "-a", "4", "-n", "2", "--threshold",
        "0.01" };
    List<List<String>> outputs = new ArrayList<>();
    for (String alg : new String[] { null, "REPAIR", "SEQUITUR" }) {
      List<String> args = new ArrayList<>(Arrays.asList(common));
      Path o = dir.resolve("s-" + alg + ".txt");
      args.addAll(Arrays.asList("-o", o.toString()));
      if (alg != null) {
        args.addAll(Arrays.asList("--algorithm", alg));
      }
      Result r = run(SamplerAnomaly.class, args.toArray(new String[0]));
      assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
      String name = alg == null || "REPAIR".equals(alg) ? "RePair" : "Sequitur";
      assertTrue(String.join("\n", r.stdout),
          r.stdout.contains("  GI algorithm:                " + name));
      assertTrue(String.join("\n", r.stdout),
          r.stdout.contains("  SAX sliding window size:     60"));
      outputs.add(Files.readAllLines(o));
    }
    // the default is RePair, the grammar the sampler always built; before, SEQUITUR gave the
    // RePair output too
    assertEquals(outputs.get(1), outputs.get(0));
    assertNotEquals(outputs.get(1), outputs.get(2));
  }

  // ruling 87: the sampler's default threshold is 0.01, as in the other CLIs; at 0.5 this run
  // stopped after one discord

  @Test(timeout = 300000)
  public void samplerDefaultThresholdFindsTwoDiscordsOnEcg() throws Exception {
    Path dir = Files.createTempDirectory("cli-errors");
    Path o = dir.resolve("s.txt");
    Result r = run(SamplerAnomaly.class, "-d", DATA, "-w", "100", "-p", "4", "-a", "4", "-n",
        "2", "-o", o.toString());
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertTrue(String.join("\n", r.stdout),
        r.stdout.contains("  SAX normalization threshold: 0.01"));
    // the output marks each point of discord k with k
    List<String> marks = new ArrayList<>(new TreeSet<>(Files.readAllLines(o)));
    assertEquals(Arrays.asList("0", "1", "2"), marks);
  }

  @Test(timeout = 120000)
  public void experimentChecksAllEightSideFilesBeforeItStarts() throws Exception {
    Path dir = Files.createTempDirectory("cli-experiment");
    Path last = dir.resolve("x_covered_min_pruned_grammar_distances.txt");
    Files.createDirectory(last);
    Result r = run(GrammarVizAnomaly.class, "-i", DATA, "-alg", "EXPERIMENT", "-b",
        "100 120 20 4 5 1 3 4 1", "-n", "1", "-o", dir.resolve("x").toString());
    assertError(GrammarVizAnomaly.class,
        "cannot write output file " + last + ": it is a directory", r);
    assertFiles(dir, "x_covered_min_pruned_grammar_distances.txt");
  }

  /** EXPERIMENT without -o writes no side file, in the working directory either. */
  @Test(timeout = 120000)
  public void experimentWithoutAPrefixWritesNoSideFiles() throws Exception {
    Path dir = Files.createTempDirectory("cli-experiment");
    Result r = runIn(dir, GrammarVizAnomaly.class, "-i",
        Paths.get(DATA).toAbsolutePath().toString(), "-alg", "EXPERIMENT", "-b",
        "100 120 20 4 5 1 3 4 1", "-n", "1");
    assertEquals(String.join("\n", r.stderr), 0, r.exitCode);
    assertFiles(dir);
  }
}
