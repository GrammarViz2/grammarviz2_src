/*
 * Regenerates the README's "Memory vs speed in RRA" table: RRA search time by span-cache budget.
 *
 * Run from the repository root, after building the fat jar (mvn -Psingle -DskipTests package):
 *
 *   java -cp target/grammarviz2-<version>-jar-with-dependencies.jar scripts/SpanBudget.java \
 *       [--repeats 5] [--update-readme]
 *
 * The grammar comes from the CLI's RRA path (RePair on parallel SAX, no pruning, w=100, p=4,
 * a=4, EXACT, threshold 0.01). Only RRAImplementation.series2RRAAnomalies is timed, with a
 * seeded Random(0) so every budget visits candidates in the same order. One untimed run at each
 * budget warms up the JIT; each cell is then the best of --repeats runs. The script exits with an error if any budget reports different discords.
 */

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.gi.repair.RePairFactory;
import net.seninp.gi.repair.RePairGrammar;
import net.seninp.grammarviz.anomaly.RRAImplementation;
import net.seninp.grammarviz.anomaly.RRAIntervalBuilder;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;

public class SpanBudget {

  static final int[] BUDGETS = { 0, 16, 64, 256 };
  static final String[][] DATASETS = { { "stdb_308", "data/stdb_308_0.txt" },
      { "dutch_power", "data/dutch_power_demand.txt" } };
  static final int W = 100, P = 4, A = 4, DISCORDS = 2;
  static final double THRESHOLD = 0.01;
  static final String START = "<!-- span-budget:start -->", END = "<!-- span-budget:end -->";

  public static void main(String[] args) throws Exception {
    int repeats = 5;
    boolean update = false;
    for (int i = 0; i < args.length; i++) {
      if ("--repeats".equals(args[i])) {
        repeats = Integer.parseInt(args[++i]);
      }
      else if ("--update-readme".equals(args[i])) {
        update = true;
      }
      else {
        throw new IllegalArgumentException("unknown argument " + args[i]);
      }
    }
    ((Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).setLevel(Level.WARN);

    Map<String, double[]> seconds = new LinkedHashMap<>();
    Map<String, Integer> lengths = new LinkedHashMap<>();
    for (String[] ds : DATASETS) {
      double[] ts = new TSProcessor().readTS(ds[1], 0);
      lengths.put(ds[0], ts.length);
      ArrayList<RuleInterval> intervals = intervals(ts);
      // Untimed warm-up at every budget, so the first budget timed does not pay for JIT compiling.
      for (int b : BUDGETS) {
        RRAImplementation.series2RRAAnomalies(ts, DISCORDS, intervals, THRESHOLD, new Random(0), b);
      }
      double[] best = new double[BUDGETS.length];
      String reference = null;
      for (int b = 0; b < BUDGETS.length; b++) {
        best[b] = Double.MAX_VALUE;
        for (int r = 0; r < repeats; r++) {
          long t0 = System.nanoTime();
          DiscordRecords discords = RRAImplementation.series2RRAAnomalies(ts, DISCORDS, intervals,
              THRESHOLD, new Random(0), BUDGETS[b]);
          best[b] = Math.min(best[b], (System.nanoTime() - t0) / 1e9);
          String found = describe(discords);
          if (reference == null) {
            reference = found;
          }
          else if (!reference.equals(found)) {
            throw new IllegalStateException(ds[0] + " budget " + BUDGETS[b] + " found " + found
                + ", expected " + reference);
          }
        }
        System.out.printf(Locale.ROOT, "%s budget %d: %.2f s, discords %s%n", ds[0], BUDGETS[b],
            best[b], reference);
      }
      seconds.put(ds[0], best);
    }

    String block = table(seconds, lengths, repeats, update);
    System.out.println();
    System.out.println(block);
    if (update) {
      Path readme = Path.of("README.md");
      String text = Files.readString(readme, StandardCharsets.UTF_8);
      int s = text.indexOf(START), e = text.indexOf(END);
      if (s < 0 || e < s) {
        throw new IllegalStateException("README.md has no " + START + " ... " + END + " block");
      }
      Files.writeString(readme, text.substring(0, s + START.length()) + "\n" + block + "\n"
          + text.substring(e), StandardCharsets.UTF_8);
      System.out.println("\nupdated README.md");
    }
  }

  /** The CLI's RePair path: parallel SAX, RePair, rule intervals. */
  static ArrayList<RuleInterval> intervals(double[] ts) throws Exception {
    ParallelSAXImplementation ps = new ParallelSAXImplementation();
    SAXRecords sax;
    try {
      sax = ps.process(ts, 2, W, P, A, NumerosityReductionStrategy.EXACT, THRESHOLD);
    }
    finally {
      ps.shutdown();
    }
    RePairGrammar grammar = RePairFactory.buildGrammar(sax);
    grammar.expandRules();
    grammar.buildIntervals(sax, ts, W);
    GrammarRules rules = grammar.toGrammarRulesData();
    return RRAIntervalBuilder.buildFromGrammarRules(rules, ts.length, W, P).getIntervals();
  }

  static String describe(DiscordRecords discords) {
    List<String> out = new ArrayList<>();
    for (DiscordRecord d : discords) {
      out.add(d.getPosition() + "/" + Double.toHexString(d.getNNDistance()));
    }
    return out.toString();
  }

  static String table(Map<String, double[]> seconds, Map<String, Integer> lengths, int repeats,
      boolean update) throws IOException, InterruptedException {
    StringBuilder sb = new StringBuilder("| `--span_cache_mb` |");
    StringBuilder rule = new StringBuilder("|---|");
    for (String name : seconds.keySet()) {
      sb.append(String.format(Locale.ROOT, " %s (n = %,d) |", name, lengths.get(name)));
      rule.append("---:|");
    }
    sb.append('\n').append(rule).append('\n');
    for (int b = 0; b < BUDGETS.length; b++) {
      String label = BUDGETS[b] == 0 ? "0 (off)"
          : BUDGETS[b] == RRAImplementation.DEFAULT_SPAN_CACHE_MB ? BUDGETS[b] + " (default)"
              : String.valueOf(BUDGETS[b]);
      sb.append("| ").append(label).append(" |");
      for (double[] s : seconds.values()) {
        String fmt = s[b] < 0.1 ? " %.3f s |" : s[b] < 1 ? " %.2f s |" : " %.1f s |";
        sb.append(String.format(Locale.ROOT, fmt, s[b]));
      }
      sb.append('\n');
    }
    String when = ZonedDateTime.now(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'"));
    String command = "java -cp target/grammarviz2-<version>-jar-with-dependencies.jar "
        + "scripts/SpanBudget.java" + (update ? " --update-readme" : "");
    sb.append('\n').append(String.format(Locale.ROOT,
        "_Generated %s by `%s` (GrammarViz %s (%s), Java %s, %s; best of %d)._", when, command,
        version(), git("rev-parse", "--short", "HEAD"), System.getProperty("java.version"), cpu(),
        repeats));
    return sb.toString();
  }

  static String version() throws IOException {
    Matcher m = Pattern.compile("<artifactId>grammarviz2</artifactId>\\s*<version>([^<]+)")
        .matcher(Files.readString(Path.of("pom.xml")));
    return m.find() ? m.group(1) : "?";
  }

  static String git(String... args) throws IOException, InterruptedException {
    List<String> cmd = new ArrayList<>(List.of("git"));
    cmd.addAll(List.of(args));
    Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
    String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    return p.waitFor() == 0 ? out : "unknown";
  }

  static String cpu() throws IOException {
    Path info = Path.of("/proc/cpuinfo");
    if (Files.exists(info)) {
      for (String line : Files.readAllLines(info)) {
        if (line.startsWith("model name")) {
          return line.substring(line.indexOf(':') + 1).trim();
        }
      }
    }
    return System.getProperty("os.arch");
  }
}
