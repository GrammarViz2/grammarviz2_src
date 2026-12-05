package net.seninp.grammarviz.cli;

import com.beust.jcommander.IValueValidator;
import com.beust.jcommander.ParameterException;

/**
 * Rejects a z-normalization threshold that is not a number greater than 0 (0, negative values
 * and NaN), so the CLIs and the GUI report the bad value instead of passing it on to jmotif-sax.
 * At 0 or below a flat window passes the standard-deviation test and is divided by zero.
 * +Infinity is accepted: every window then normalizes to zeros.
 */
public class NormalizationThresholdValidator implements IValueValidator<Double> {

  /**
   * The error message for a rejected threshold.
   *
   * @param threshold the rejected value.
   * @return the message.
   */
  public static String message(double threshold) {
    return "normalization threshold must be > 0, got " + threshold;
  }

  /**
   * Tells whether a threshold is allowed.
   *
   * @param threshold the threshold.
   * @return true if the threshold is greater than 0 (NaN is not).
   */
  public static boolean isValid(double threshold) {
    return threshold > 0;
  }

  @Override
  public void validate(String name, Double value) throws ParameterException {
    if (!isValid(value)) {
      throw new ParameterException(message(value));
    }
  }

}
