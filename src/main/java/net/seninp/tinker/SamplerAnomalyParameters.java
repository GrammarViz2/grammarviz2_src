package net.seninp.tinker;

import java.util.ArrayList;
import java.util.List;
import com.beust.jcommander.Parameter;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.cli.NormalizationThresholdValidator;
import net.seninp.grammarviz.cli.SaxSizeValidator;
import net.seninp.grammarviz.cli.UnknownArgumentValidator;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * Parameters accepted by {@link SamplerAnomaly}, which finds RRA discords with one set of SAX
 * parameters, and their default values.
 * 
 * @author psenin
 * 
 */
public class SamplerAnomalyParameters {

  // general setup
  //
  @Parameter(validateWith = UnknownArgumentValidator.class)
  public List<String> parameters = new ArrayList<String>();

  @Parameter(names = { "--help", "-h" }, help = true)
  public boolean help;

  // dataset
  //
  @Parameter(names = { "--data", "-d" }, description = "The input file name", required = true)
  public static String IN_FILE;

  // output
  //
  @Parameter(names = { "--out", "-o" }, description = "The output file name", required = true)
  public static String OUT_FILE;

  @Parameter(names = { "--dnum", "-n" },
      description = "The number of discords to report, at least 1",
      validateValueWith = SaxSizeValidator.DiscordCount.class)
  public static int DISCORDS_NUM = 5;

  // discretization parameters
  //
  @Parameter(names = { "--window_size", "-w" },
      description = "SAX sliding window size, at least 2",
      validateValueWith = SaxSizeValidator.Window.class)
  public static int SAX_WINDOW_SIZE = 30;

  @Parameter(names = { "--word_size", "-p" },
      description = "SAX PAA word size, at least 1 and at most the window size",
      validateValueWith = SaxSizeValidator.Paa.class)
  public static int SAX_PAA_SIZE = 4;

  @Parameter(names = { "--alphabet_size", "-a" }, description = "SAX alphabet size, 2 to 20",
      validateValueWith = SaxSizeValidator.Alphabet.class)
  public static int SAX_ALPHABET_SIZE = 3;

  @Parameter(names = "--strategy", description = "SAX numerosity reduction strategy")
  public static NumerosityReductionStrategy SAX_NR_STRATEGY = NumerosityReductionStrategy.NONE;

  @Parameter(names = "--threshold", description = "SAX normalization threshold, finite and > 0",
      validateValueWith = NormalizationThresholdValidator.class)
  public static double SAX_NORM_THRESHOLD = 0.01;

  // GI parameter
  //
  // the default is RePair, the grammar the sampler always built: before, it ignored this option
  @Parameter(names = { "--algorithm" }, description = "GI algorithm to use")
  public static GIAlgorithm GI_ALGORITHM_IMPLEMENTATION = GIAlgorithm.REPAIR;

}
