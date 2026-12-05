package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Assume;
import org.junit.Test;
import com.beust.jcommander.ParameterException;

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
  public void testOutputFileMustBeWritable() {
    // GV-9: before, RulesWriter logged the failed write and the converter exited 0
    ParameterException e = assertThrows(ParameterException.class,
        () -> TS2SequiturGrammar.checkOutputFile("target"));
    assertEquals("cannot write the output file target: it is a directory", e.getMessage());
    String out = "target/no-such-dir/out.txt";
    e = assertThrows(ParameterException.class, () -> TS2SequiturGrammar.checkOutputFile(out));
    assertEquals("cannot write the output file " + out + ": the directory "
        + new File(out).getAbsoluteFile().getParentFile() + " does not exist", e.getMessage());
    TS2SequiturGrammar.checkOutputFile("target/out.txt");
  }

  @Test
  public void testOutputDirectoryMustBeWritable() throws IOException {
    Path dir = Files.createTempDirectory("ts2grammar-readonly");
    File d = dir.toFile();
    try {
      // as root, or on Windows, a directory stays writable: nothing to test there
      Assume.assumeTrue(d.setWritable(false) && !Files.isWritable(dir));
      String out = dir.resolve("out.txt").toString();
      ParameterException e = assertThrows(ParameterException.class,
          () -> TS2SequiturGrammar.checkOutputFile(out));
      assertEquals("cannot write the output file " + out + ": the directory " + d
          + " is not writable", e.getMessage());
    }
    finally {
      d.setWritable(true);
      Files.delete(dir);
    }
  }

  @Test
  public void testInputArgumentsRunTheConversion() {
    assertTrue(TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv", "-o",
        "target/ts2grammar-args-test.txt", "-w", "100", "-p", "8", "-a", "4" }));
  }
}
