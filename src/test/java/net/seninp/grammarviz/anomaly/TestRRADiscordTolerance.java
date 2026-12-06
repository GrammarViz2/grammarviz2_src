package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecord;

/**
 * Ruling 2 (2026-12-05): a best discord whose nearest-neighbour distance is below 1e-9 means the
 * pattern repeats, so RRA reports no discord, or stops and returns the ones found so far, with
 * one INFO log line. Before, RRA stopped only at a distance of exactly 0 and reported the
 * round-off distances of a repeating sine as discords. Ruling 82: the result carries the same
 * sentence, for the GUI's log pane.
 */
public class TestRRADiscordTolerance {

  private static final int PERIOD = 50;

  private ListAppender<ILoggingEvent> appender;
  private Logger logger;

  @Before
  public void attach() {
    logger = (Logger) LoggerFactory.getLogger(RRAImplementation.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
  }

  @After
  public void detach() {
    logger.detachAppender(appender);
  }

  private List<String> stopLines() {
    List<String> res = new ArrayList<>();
    for (ILoggingEvent e : appender.list) {
      if (e.getFormattedMessage().startsWith("stopping the discord search")) {
        assertEquals(Level.INFO, e.getLevel());
        res.add(e.getFormattedMessage());
      }
    }
    return res;
  }

  /** Ten periods of sin(2 pi i / 50); bumped, the period starting at 250 has a bump. */
  private static double[] sine(boolean bumped) {
    double[] x = new double[10 * PERIOD];
    for (int i = 0; i < x.length; i++) {
      x[i] = Math.sin(2 * Math.PI * i / PERIOD);
    }
    if (bumped) {
      for (int i = 260; i < 270; i++) {
        x[i] += 1.5;
      }
    }
    return x;
  }

  /** One rule whose occurrences are the ten periods. */
  private static ArrayList<RuleInterval> periods() {
    ArrayList<RuleInterval> res = new ArrayList<>();
    for (int start = 0; start < 10 * PERIOD; start += PERIOD) {
      res.add(new RuleInterval(1, start, start + PERIOD, 10));
    }
    return res;
  }

  private static RRADiscordRecords rra(double[] series, int count) throws Exception {
    return (RRADiscordRecords) RRAImplementation.series2RRAAnomalies(series, count, periods(), 0.01, new Random(0),
        RRAImplementation.DEFAULT_SPAN_CACHE_MB);
  }

  @Test
  public void theToleranceIs1e9() {
    assertEquals(1e-9, RRAImplementation.DISCORD_TOLERANCE, 0.0);
  }

  @Test
  public void aRepeatingSineHasNoDiscord() throws Exception {
    RRADiscordRecords discords = rra(sine(false), 3);
    assertEquals(discords.toString(), 0, discords.getSize());
    List<String> lines = stopLines();
    assertEquals(1, lines.size());
    assertTrue(lines.get(0), lines.get(0).endsWith(", below the tolerance 1.0E-9; 0 discords found"));
    assertTrue(discords.isStoppedByTolerance());
    assertEquals(lines.get(0), discords.getToleranceStopMessage());
  }

  @Test
  public void theBumpIsReportedAndTheSearchStopsAfterIt() throws Exception {
    RRADiscordRecords discords = rra(sine(true), 3);
    assertEquals(discords.toString(), 1, discords.getSize());
    assertEquals(250, discords.get(0).getPosition());
    assertTrue(discords.get(0).getNNDistance() > 0.01);
    List<String> lines = stopLines();
    assertEquals(1, lines.size());
    assertTrue(lines.get(0), lines.get(0).endsWith("; 1 discords found"));
    assertEquals(lines.get(0), discords.getToleranceStopMessage());
  }

  @Test
  public void oneDiscordAskedIsOneFoundWithoutTheLogLine() throws Exception {
    RRADiscordRecords discords = rra(sine(true), 1);
    assertEquals(1, discords.getSize());
    assertEquals(250, discords.get(0).getPosition());
    assertEquals(0, stopLines().size());
    assertFalse(discords.isStoppedByTolerance());
    assertNull(discords.getToleranceStopMessage());
  }

  private static DiscordRecord record(double distance) {
    DiscordRecord d = new DiscordRecord(100, distance);
    d.setLength(50);
    d.setRuleId(1);
    return d;
  }

  @Test
  public void belowTheToleranceIsStrict() {
    assertTrue(RRAValidation.isValidDiscord(record(1e-9)));
    assertFalse(RRAValidation.isBelowTolerance(record(1e-9)));
    assertFalse(RRAValidation.isValidDiscord(record(9.999e-10)));
    assertTrue(RRAValidation.isBelowTolerance(record(9.999e-10)));
    assertTrue(RRAValidation.isBelowTolerance(record(0.0)));
    // no candidate, or a distance that is not a number: not a repeating pattern
    assertFalse(RRAValidation.isBelowTolerance(new DiscordRecord(Integer.MIN_VALUE, 0.0)));
    assertFalse(RRAValidation.isBelowTolerance(record(Double.NaN)));
    assertFalse(RRAValidation.isValidDiscord(record(Double.NaN)));
  }
}
