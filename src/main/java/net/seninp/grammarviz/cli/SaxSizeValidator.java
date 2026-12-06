package net.seninp.grammarviz.cli;

import com.beust.jcommander.IValueValidator;
import com.beust.jcommander.ParameterException;

/**
 * Checks the CLIs' {@code -w}, {@code -p} and {@code -a} while parsing, with the GUI's ranges
 * (ruling 5) and the messages of jMotif/GI's TS2Grammar: window size at least 2, PAA size at
 * least 1, alphabet size in 2..20. {@link #checkPaaFitsWindow(int, int)} checks the two sizes
 * together once both are parsed. The discord count and the span-cache budget are checked here
 * too.
 */
public final class SaxSizeValidator {

  private SaxSizeValidator() {
  }

  /** The window size: a 1-point window z-normalizes to 0, so every word is the same. */
  public static final class Window implements IValueValidator<Integer> {
    @Override
    public void validate(String name, Integer value) throws ParameterException {
      if (value < 2) {
        throw new ParameterException("the window size must be at least 2, got " + value);
      }
    }
  }

  /** The PAA size: at 0 the CLIs ran and reported no discord. */
  public static final class Paa implements IValueValidator<Integer> {
    @Override
    public void validate(String name, Integer value) throws ParameterException {
      if (value < 1) {
        throw new ParameterException("the PAA size must be at least 1, got " + value);
      }
    }
  }

  /** The alphabet size: NormalAlphabet has cuts for 2 to 20 letters. */
  public static final class Alphabet implements IValueValidator<Integer> {
    @Override
    public void validate(String name, Integer value) throws ParameterException {
      if (value < 2 || value > 20) {
        throw new ParameterException("the alphabet size must be in 2..20, the range"
            + " NormalAlphabet supports, got " + value);
      }
    }
  }

  /** The number of discords: RRA and HOT-SAX sized a set from it and threw on -n -1. */
  public static final class DiscordCount implements IValueValidator<Integer> {
    @Override
    public void validate(String name, Integer value) throws ParameterException {
      if (value < 1) {
        throw new ParameterException("the number of discords must be at least 1, got " + value);
      }
    }
  }

  /** RRA's span-cache budget, 0 or more; RRA checked it only after building the grammar. */
  public static final class SpanCache implements IValueValidator<Double> {
    @Override
    public void validate(String name, Double value) throws ParameterException {
      // false for NaN too
      if (!(value >= 0)) {
        throw new ParameterException(
            "the span cache budget must be >= 0 MiB (Infinity for no cap), got " + value);
      }
    }
  }

  /**
   * Checks that the PAA size does not exceed the window size; jmotif-sax fails on such a pair
   * with a message about the series.
   *
   * @param windowSize the window size.
   * @param paaSize the PAA size.
   * @throws ParameterException if the PAA size exceeds the window size.
   */
  public static void checkPaaFitsWindow(int windowSize, int paaSize) {
    if (paaSize > windowSize) {
      throw new ParameterException(
          "the PAA size " + paaSize + " exceeds the window size " + windowSize);
    }
  }

}
