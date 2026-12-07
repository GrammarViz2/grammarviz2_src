package net.seninp.grammarviz;

import java.util.ArrayList;
import java.util.List;
import com.beust.jcommander.IValueValidator;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;
import com.beust.jcommander.converters.DoubleConverter;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.anomaly.AnomalyAlgorithm;
import net.seninp.grammarviz.cli.NormalizationThresholdValidator;
import net.seninp.grammarviz.cli.SaxSizeValidator;
import net.seninp.grammarviz.cli.UnknownArgumentValidator;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * Implements a parameters template for CLI conversion.
 * 
 * @author psenin
 * 
 */
public class GrammarVizAnomalyParameters {

  // general setup
  //
  @Parameter(validateWith = UnknownArgumentValidator.class)
  public List<String> parameters = new ArrayList<String>();

  @Parameter(names = { "--help", "-h" }, help = true)
  public boolean help;

  // dataset
  //
  @Parameter(names = { "--data", "-i" }, description = "The input file name", required = true)
  public static String IN_FILE;

  // output
  //
  @Parameter(names = { "--output", "-o" }, description = "The output file prefix")
  public static String OUT_FILE = "";

  // discretization parameters
  //
  @Parameter(names = { "--window_size", "-w" }, description = "Sliding window size, at least 2",
      validateValueWith = SaxSizeValidator.Window.class)
  public static int SAX_WINDOW_SIZE = 170;

  @Parameter(names = { "--word_size", "-p" },
      description = "PAA word size, at least 1 and at most the window size",
      validateValueWith = SaxSizeValidator.Paa.class)
  public static int SAX_PAA_SIZE = 4;

  @Parameter(names = { "--alphabet_size", "-a" }, description = "SAX alphabet size, 2 to 20",
      validateValueWith = SaxSizeValidator.Alphabet.class)
  public static int SAX_ALPHABET_SIZE = 4;

  @Parameter(names = "--strategy", description = "Numerosity reduction strategy")
  public static NumerosityReductionStrategy SAX_NR_STRATEGY = NumerosityReductionStrategy.EXACT;

  @Parameter(names = "--threshold", description = "Normalization threshold, finite and > 0",
      validateValueWith = NormalizationThresholdValidator.class)
  public static double SAX_NORM_THRESHOLD = 0.01;

  // the algorithms params
  //
  @Parameter(names = { "--algorithm", "-alg" }, description = "The algorithm to use")
  public static AnomalyAlgorithm ALGORITHM = AnomalyAlgorithm.RRA;
  
  @Parameter(names = { "--discords_num", "-n" },
      description = "The number of discords to report, at least 1",
      validateValueWith = SaxSizeValidator.DiscordCount.class)
  public static int DISCORDS_NUM = 5;

  @Parameter(names = { "--span_cache_mb" }, description = "RRA span-cache memory budget in MiB"
      + " (0 disables the cache; results are identical for every value)",
      validateValueWith = SaxSizeValidator.SpanCache.class)
  public static double SPAN_CACHE_MB = 256;
  
  // GI parameter
  //
  @Parameter(names = { "--gi", "-g" }, description = "GI algorithm to use")
  public static GIAlgorithm GI_ALGORITHM_IMPLEMENTATION = GIAlgorithm.SEQUITUR;

  // sub-sampling parameter
  //
  @Parameter(names = {
      "--subsample" }, description = "RRASAMPLED subsampling fraction (0.0 - 1.0) for longer time series",
      converter = SubsampleFraction.class)
  public static Double SUBSAMPLING_FRACTION = Double.NaN;

  // grid boundaries for discretization parameters
  //
  @Parameter(names = { "--bounds",
      "-b" }, description = "RRASAMPLED grid boundaries (Wmin Wmax Wstep Pmin Pmax Pstep Amin Amax Astep)",
      validateValueWith = GridBoundaries.class)
  public static String GRID_BOUNDARIES = "10 100 10 10 50 10 2 12 2";

  /**
   * Checks {@code -b} while parsing, for every algorithm, as {@code -w}, {@code -p} and
   * {@code -a} are checked (ruling 88), with {@link GrammarVizAnomaly#toBoundaries(String)}'s
   * messages. Whether the grid fits the series is checked once the series is read.
   */
  public static final class GridBoundaries implements IValueValidator<String> {

    /** Creates the validator; JCommander instantiates it for {@code -b}. */
    public GridBoundaries() {
    }

    @Override
    public void validate(String name, String value) throws ParameterException {
      try {
        GrammarVizAnomaly.toBoundaries(value);
      }
      catch (IllegalArgumentException e) {
        throw new ParameterException(e.getMessage());
      }
    }
  }

  /**
   * Parses {@code --subsample} and checks it while parsing, for every algorithm (ruling 88): a
   * fraction in (0, 1]. A converter, not a validator: JCommander validates the default value too,
   * and the default NaN means "not set", while a NaN typed on the command line is refused.
   */
  public static final class SubsampleFraction extends DoubleConverter {

    /**
     * Creates the converter; JCommander passes the option name.
     *
     * @param optionName the option name, for the message on a value that is not a number.
     */
    public SubsampleFraction(String optionName) {
      super(optionName);
    }

    @Override
    public Double convert(String value) {
      Double fraction = super.convert(value);
      if (fraction.isNaN()) {
        throw new ParameterException("--subsample must be a fraction in (0, 1], got NaN");
      }
      try {
        GrammarVizAnomaly.checkSubsamplingFraction(fraction);
      }
      catch (IllegalArgumentException e) {
        throw new ParameterException(e.getMessage());
      }
      return fraction;
    }
  }

}
