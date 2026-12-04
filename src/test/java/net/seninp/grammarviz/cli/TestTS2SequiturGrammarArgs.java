package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The converter must stop after printing its usage text. Before 3.0.7 it went on to read a null
 * input file and threw a NullPointerException, both with no arguments and with --help.
 */
public class TestTS2SequiturGrammarArgs {

  @Test
  public void testNoArgumentsOnlyPrintsUsage() {
    assertFalse(TS2SequiturGrammar.parseArgs(new String[0]));
  }

  @Test
  public void testHelpOnlyPrintsUsage() {
    assertFalse(TS2SequiturGrammar.parseArgs(new String[] { "-h" }));
    assertFalse(TS2SequiturGrammar.parseArgs(new String[] { "--help" }));
  }

  @Test
  public void testInputArgumentsRunTheConversion() {
    assertTrue(TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv", "-o",
        "target/ts2grammar-args-test.txt", "-w", "100", "-p", "8", "-a", "4" }));
  }
}
