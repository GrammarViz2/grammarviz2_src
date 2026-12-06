package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.discord.BruteForceDiscordImplementation;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.jmotif.sax.discord.HOTSAXImplementation;
import net.seninp.jmotif.sax.registry.LargeWindowAlgorithm;

/**
 * BRUTEFORCE and HOTSAX come from jmotif-sax. These pin what 2.1.0 gives through the calls the
 * CLI makes: its corrected standard deviation moves the ecg0606 distances in the 12th digit
 * (2.0.3: 5.279080006170648), and its 1e-9 tolerance leaves a repeating sine without a discord.
 */
public class TestJmotifSaxPin {

  private static final double THRESHOLD = 0.01;

  @Test
  public void bruteForceTopDiscordOnEcg0606() throws Exception {
    double[] ecg = TSProcessor.readFileColumn("src/resources/test-data/ecg0606_1.csv", 0, 0);
    DiscordRecords d = BruteForceDiscordImplementation.series2BruteForceDiscords(ecg, 100, 1,
        new LargeWindowAlgorithm(), THRESHOLD);
    assertEquals(1, d.getSize());
    assertEquals(430, d.get(0).getPosition());
    assertEquals(5.2790800061718395, d.get(0).getNNDistance(), 0.0);
  }

  @Test
  public void hotSaxTopDiscordOnEcg0606() throws Exception {
    double[] ecg = TSProcessor.readFileColumn("src/resources/test-data/ecg0606_1.csv", 0, 0);
    DiscordRecords d = HOTSAXImplementation.series2Discords(ecg, 1, 100, 3, 3,
        NumerosityReductionStrategy.NONE, THRESHOLD);
    assertEquals(1, d.getSize());
    assertEquals(430, d.get(0).getPosition());
    assertEquals(5.2790800061718395, d.get(0).getNNDistance(), 0.0);
  }

  @Test
  public void aRepeatingSineHasNoBruteForceOrHotSaxDiscord() throws Exception {
    double[] sine = new double[500];
    for (int i = 0; i < sine.length; i++) {
      sine[i] = Math.sin(2 * Math.PI * i / 50);
    }
    assertEquals(0, BruteForceDiscordImplementation
        .series2BruteForceDiscords(sine, 50, 3, new LargeWindowAlgorithm(), THRESHOLD).getSize());
    assertEquals(0, HOTSAXImplementation
        .series2Discords(sine, 3, 50, 4, 4, NumerosityReductionStrategy.NONE, THRESHOLD)
        .getSize());
  }
}
