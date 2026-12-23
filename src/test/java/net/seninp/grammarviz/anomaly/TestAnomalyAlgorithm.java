package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.Locale;

import org.junit.Test;

/**
 * Issue #113: AnomalyAlgorithm.fromValue(String) rejected "HOTSAX" and "hotsax" while accepting
 * only the legacy name "hotsaxtrie".
 */
public class TestAnomalyAlgorithm {

  @Test
  public void fromValueAcceptsEveryEnumNameCaseInsensitively() {
    for (AnomalyAlgorithm alg : AnomalyAlgorithm.values()) {
      assertEquals(alg, AnomalyAlgorithm.fromValue(alg.name()));
      assertEquals(alg, AnomalyAlgorithm.fromValue(alg.name().toLowerCase(Locale.ROOT)));
      assertEquals(alg, AnomalyAlgorithm.fromValue(alg.index()));
    }
    assertEquals(AnomalyAlgorithm.HOTSAX, AnomalyAlgorithm.fromValue("HotSax"));
    // legacy alias remains accepted
    assertEquals(AnomalyAlgorithm.HOTSAX, AnomalyAlgorithm.fromValue("hotsaxtrie"));
  }

  @Test
  public void fromValueRejectsUnknownValues() {
    assertThrows(RuntimeException.class, () -> AnomalyAlgorithm.fromValue("unknown"));
    assertThrows(RuntimeException.class, () -> AnomalyAlgorithm.fromValue(99));
  }
}
