package net.seninp.grammarviz.view;

/**
 * Reads the main window's SAX fields and the cluster dialog's thresholds. The view shows the
 * message of the exception and keeps its old settings. Kept apart from {@link GrammarVizView},
 * whose static frame cannot be built headless, so that tests can call it.
 */
final class ParameterFields {

  private ParameterFields() {
  }

  /**
   * Parses the SAX window, PAA and alphabet fields: a window of at least 2, a PAA size of at least
   * 1, an alphabet size in 2..20, the range NormalAlphabet supports, and, with a sliding window, a
   * PAA size no larger than the window.
   *
   * @param window the window size text, an integer of at least 2.
   * @param paa the PAA size text, an integer of at least 1.
   * @param alphabet the alphabet size text, an integer in 2..20.
   * @param slidingWindow whether the series is discretized with a sliding window.
   * @return the window, PAA and alphabet sizes.
   * @throws IllegalArgumentException naming the first field that is not valid.
   */
  static int[] parseSaxParameters(String window, String paa, String alphabet,
      boolean slidingWindow) {
    int w = parseInt(window, "window size must be an integer >= 2");
    if (w < 2) {
      throw invalid("window size must be an integer >= 2", window);
    }
    int p = parseInt(paa, "PAA size must be an integer >= 1");
    if (p < 1) {
      throw invalid("PAA size must be an integer >= 1", paa);
    }
    int a = parseInt(alphabet, "alphabet size must be an integer in 2..20");
    if (a < 2 || a > 20) {
      throw invalid("alphabet size must be an integer in 2..20", alphabet);
    }
    if (slidingWindow && p > w) {
      throw new IllegalArgumentException(
          "PAA size must not exceed the window size " + w + ", got \"" + paa + "\"");
    }
    return new int[] { w, p, a };
  }

  /**
   * Parses the cluster dialog's thresholds. Any number is accepted, as before: clustering ran
   * with every value (a negative or NaN length threshold groups as 0 does, and the overlap
   * threshold is not used at present).
   *
   * @param length the length threshold text, a number.
   * @param overlap the overlap threshold text, a number.
   * @return the length and overlap thresholds.
   * @throws IllegalArgumentException naming the first threshold that is not a number.
   */
  static double[] parseClusterThresholds(String length, String overlap) {
    double l = parseDouble(length, "length threshold must be a number");
    double o = parseDouble(overlap, "overlap threshold must be a number");
    return new double[] { l, o };
  }

  private static int parseInt(String text, String rule) {
    try {
      return Integer.parseInt(text.trim());
    }
    catch (NumberFormatException e) {
      throw invalid(rule, text);
    }
  }

  private static double parseDouble(String text, String rule) {
    try {
      return Double.parseDouble(text);
    }
    catch (NumberFormatException e) {
      throw invalid(rule, text);
    }
  }

  private static IllegalArgumentException invalid(String rule, String text) {
    return new IllegalArgumentException(rule + ", got \"" + text + "\"");
  }
}
