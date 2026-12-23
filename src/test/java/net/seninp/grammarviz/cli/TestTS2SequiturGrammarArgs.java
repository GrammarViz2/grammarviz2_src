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
import net.seninp.gi.logic.GrammarRules;

/**
 * The converter must stop after printing its usage text. Before 3.0.7 it went on to read a null
 * input file and threw a NullPointerException, both with no arguments and with --help.
 */
public class TestTS2SequiturGrammarArgs {

  @Test
  public void testNoArgumentsIsAMissingOptionWithTheUsage() {
    // ruling 84: before, the usage was printed and the converter exited 0
    ParameterException e = assertThrows(ParameterException.class,
        () -> TS2SequiturGrammar.parseArgs(new String[0]));
    assertTrue(e.getMessage(), e.getMessage().startsWith("The following options are required: "));
    assertTrue(e.getMessage(), e.getMessage().contains(System.lineSeparator() + "Usage: "));
  }

  @Test
  public void testHelpOnlyPrintsUsage() {
    assertFalse(TS2SequiturGrammar.parseArgs(new String[] { "-h" }));
    assertFalse(TS2SequiturGrammar.parseArgs(new String[] { "--help" }));
  }

  @Test
  public void testOutputFileMustBeWritable() {
    // GV-9: before, RulesWriter logged the failed write and the converter exited 0
    IOException e = assertThrows(IOException.class, () -> CliChecks.checkOutput("target"));
    assertEquals("cannot write output file target: it is a directory", e.getMessage());
    String out = "target/no-such-dir/out.txt";
    e = assertThrows(IOException.class, () -> CliChecks.checkOutput(out));
    assertEquals("cannot write output file " + out + ": no such directory "
        + new File(out).getAbsoluteFile().getParentFile(), e.getMessage());
  }

  @Test
  public void testOutputDirectoryMustBeWritable() throws IOException {
    Path dir = Files.createTempDirectory("ts2grammar-readonly");
    File d = dir.toFile();
    try {
      // as root, or on Windows, a directory stays writable: nothing to test there
      Assume.assumeTrue(d.setWritable(false) && !Files.isWritable(dir));
      String out = dir.resolve("out.txt").toString();
      IOException e = assertThrows(IOException.class, () -> CliChecks.checkOutput(out));
      assertEquals("cannot write output file " + out + ": permission denied", e.getMessage());
    }
    finally {
      d.setWritable(true);
      Files.delete(dir);
    }
  }

  @Test
  public void testAReadOnlyOutputFileIsRejected() throws IOException {
    // GV2-P1-07: the old check looked at the directory only, so a read-only file passed it
    Path dir = Files.createTempDirectory("ts2grammar-readonly-file");
    Path file = Files.write(dir.resolve("out.txt"), new byte[0]);
    try {
      Assume.assumeTrue(file.toFile().setWritable(false) && !Files.isWritable(file));
      IOException e = assertThrows(IOException.class,
          () -> CliChecks.checkOutput(file.toString()));
      assertEquals("cannot write output file " + file + ": permission denied", e.getMessage());
    }
    finally {
      file.toFile().setWritable(true);
      Files.delete(file);
      Files.delete(dir);
    }
  }

  @Test
  public void testAFailedWriteIsAnError() throws IOException {
    // GV2-P1-07: before, RulesWriter logged the error and the converter exited 0
    Path dir = Files.createTempDirectory("ts2grammar-write");
    try {
      IOException e = assertThrows(IOException.class,
          () -> new RulesWriter(dir.toString()).write(new GrammarRules()));
      assertTrue(e.getMessage(), e.getMessage().startsWith("cannot write output file " + dir
          + ": "));
    }
    finally {
      Files.delete(dir);
    }
  }

  @Test
  public void testPaaLongerThanTheWindowIsAnArgumentError() {
    ParameterException e = assertThrows(ParameterException.class,
        () -> TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv", "-o",
            "target/ts2grammar-args-test.txt", "-w", "10", "-p", "20" }));
    assertEquals("the PAA size 20 exceeds the window size 10", e.getMessage());
  }

  @Test
  public void testInputArgumentsRunTheConversion() {
    assertTrue(TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv", "-o",
        "target/ts2grammar-args-test.txt", "-w", "100", "-p", "8", "-a", "4" }));
  }

  @Test
  public void testNumWorkersIsValidated() {
    for (String bad : new String[] { "0", "-1", "-100", "257", "1000000" }) {
      ParameterException e = assertThrows(bad, ParameterException.class,
          () -> TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv", "-o",
              "target/ts2grammar-args-test.txt", "--num-workers", bad }));
      assertEquals("the number of workers must be in 1..256, got " + bad, e.getMessage());
    }
    for (String good : new String[] { "1", "4", "256" }) {
      assertTrue(good, TS2SequiturGrammar.parseArgs(new String[] { "-d", "data/ecg0606_1.csv",
          "-o", "target/ts2grammar-args-test.txt", "--num-workers", good }));
    }
  }
}
