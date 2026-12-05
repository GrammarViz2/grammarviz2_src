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
   * Parses the SAX window, PAA and alphabet fields.
   *
   * @param window the window size text, an integer of at least 2.
   * @param paa the PAA size text, an integer of at least 1.
   * @param alphabet the alphabet size text, an integer in 2..20, the range NormalAlphabet
   *     supports.
   * @return the window, PAA and alphabet sizes.
   * @throws IllegalArgumentException naming the first field that is not valid.
   */
  static int[] parseSaxParameters(String window, String paa, String alphabet) {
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
    return new int[] { w, p, a };
  }

  /**
   * Parses the cluster dialog's thresholds.
   *
   * @param length the length threshold text, a fraction of the motif length: a number >= 0.
   * @param overlap the overlap threshold text, a fraction: a number in [0, 1].
   * @return the length and overlap thresholds.
   * @throws IllegalArgumentException naming the first threshold that is not valid.
   */
  static double[] parseClusterThresholds(String length, String overlap) {
    double l = parseDouble(length, "length threshold must be a number >= 0");
    // !(l >= 0) also rejects NaN
    if (!(l >= 0)) {
      throw invalid("length threshold must be a number >= 0", length);
    }
    double o = parseDouble(overlap, "overlap threshold must be a number in [0, 1]");
    if (!(o >= 0 && o <= 1)) {
      throw invalid("overlap threshold must be a number in [0, 1]", overlap);
    }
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
