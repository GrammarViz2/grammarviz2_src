package net.seninp.grammarviz.cli;

import com.beust.jcommander.IValueValidator;
import com.beust.jcommander.ParameterException;

/**
 * Rejects a z-normalization threshold that is not a finite number greater than 0 (0, negative
 * values, NaN and the infinities), so the CLIs and the GUI report the bad value instead of passing
 * it on to jmotif-sax. At 0 or below a flat window passes the standard-deviation test and is
 * divided by zero; at +Infinity every window normalizes to zeros, so every SAX word is the same.
 * The message is the same for every rejected value.
 */
public class NormalizationThresholdValidator implements IValueValidator<Double> {

  /**
   * The error message for a rejected threshold.
   *
   * @param threshold the rejected value.
   * @return the message.
   */
  public static String message(double threshold) {
    return "normalization threshold must be finite and > 0, got " + threshold;
  }

  /**
   * Tells whether a threshold is allowed.
   *
   * @param threshold the threshold.
   * @return true if the threshold is finite and greater than 0 (NaN is not).
   */
  public static boolean isValid(double threshold) {
    // false for NaN too
    return threshold > 0 && threshold < Double.POSITIVE_INFINITY;
  }

  @Override
  public void validate(String name, Double value) throws ParameterException {
    if (!isValid(value)) {
      throw new ParameterException(message(value));
    }
  }

}
