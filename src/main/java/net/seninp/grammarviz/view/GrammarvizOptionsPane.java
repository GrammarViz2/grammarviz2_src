package net.seninp.grammarviz.view;

import java.awt.Component;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.border.BevelBorder;
import javax.swing.border.TitledBorder;
import net.miginfocom.swing.MigLayout;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.cli.NormalizationThresholdValidator;
import net.seninp.grammarviz.logic.CoverageCountStrategy;
import net.seninp.grammarviz.session.UserSession;

/**
 * Implements the parameter panel for GrammarViz.
 * 
 * @author psenin
 * 
 */
public class GrammarvizOptionsPane extends JPanel {

  /** Serial id. */
  private static final long serialVersionUID = -1883929065855038047L;

  private static final String TITLE_FONT = "helvetica";

  // The coverage count strategies
  //
  private static final String STRATEGY_COUNT = CoverageCountStrategy.COUNT.toString();
  private static final String STRATEGY_LEVEL = CoverageCountStrategy.LEVEL.toString();
  private static final String STRATEGY_OCCURRENCE = CoverageCountStrategy.OCCURRENCE.toString();
  private static final String STRATEGY_YIELD = CoverageCountStrategy.YIELD.toString();
  private static final String STRATEGY_PRODUCT = CoverageCountStrategy.PRODUCT.toString();

  // and their UI widgets
  //
  private static final int STRATEGY_BUTTONS_NUM = 5;
  private static final JRadioButton[] strategyRadioButtons = new JRadioButton[STRATEGY_BUTTONS_NUM];
  private static final ButtonGroup strategyRadioGroup = new ButtonGroup();
  //
  // The GI algorithm variables
  //
  private static final String GI_SEQUITUR = GIAlgorithm.SEQUITUR.toString();
  private static final String GI_REPAIR = GIAlgorithm.REPAIR.toString();
  private static final int GI_BUTTONS_NUM = 2;
  private static final JRadioButton[] giRadioButtons = new JRadioButton[GI_BUTTONS_NUM];
  private static final ButtonGroup giRadioGroup = new ButtonGroup();
  //
  // Normalization threshold option
  //
  private static final String SAX_NORMALIZATION_THRESHOLD_LABEL = "Normalization threshold:";
  // a plain text field: a NumberFormatter rounded the text to 3 decimals, added grouping and
  // dropped exponents before the value was checked
  private static final JTextField normalizationThresholdField = new JTextField();

  // Input file params
  //
  // private static final String DELIMETER_MASK_LABEL = "Delimeter mask:";
  // private static final JTextField delimeterMask = new JTextField();

  //
  // Output options section
  //
  private static final String OUTPUT_RULE_DENSITY_CURVE_LABEL = "Rule density curve filename:";
  private static final JTextField outputRuleCoverageFilename = new JTextField();
  //
  private static final String OUTPUT_GRAMMAR_LABEL = "Grammar filename:";
  private static final JTextField outputGrammarFileName = new JTextField();
  //
  private static final String OUTPUT_ANOMALY_LABEL = "Anomalies filename:";
  private static final JTextField outputAnomalyFileName = new JTextField();
  //
  private static final String OUTPUT_CHARTS_LABEL = "Charts folder:";
  private static final JTextField outputChartsFolderName = new JTextField();

  /**
   * Constructor.
   * 
   * @param userSession the user session.
   */
  public GrammarvizOptionsPane(UserSession userSession) {

    super(new MigLayout("fill", "[grow]", "[grow]"));

    JTabbedPane tabbedPane = new JTabbedPane();

    // the count strategy pane
    //
    tabbedPane.addTab("Coverage Strategy", null, buildStrategyPanel(),
        "Coverage Count Strategy selection");

    // the GI Implementation pane
    //
    tabbedPane.addTab("GI Implementation", null, buildGIImplementationPanel(),
        "GI Implementation selection");

    // the Output pane
    //
    tabbedPane.addTab("Output", null, buildOutputFilesPanel(), "Output configuration");

    // the Auxiliary parameters pane pane
    //
    tabbedPane.addTab("Options", null, buildOptionsPanel(), "Other GrammarViz options");

    this.add(tabbedPane, "grow");

    // set params finally
    this.setValues(userSession);

  }

  /**
   * Builds the other options panel.
   * 
   * @return
   */
  private Component buildOptionsPanel() {
    // the resulting panel
    //
    JPanel res = new JPanel(
        new MigLayout("insets 0 0 0 0", "[fill,grow]", "[5:5:5][fill,grow 100]"));

    // the "spacer"
    res.add(new JLabel(), "wrap");

    // Create the GI radio components.
    //
    JPanel optionsPanel = new JPanel();

    optionsPanel.setBorder(BorderFactory.createTitledBorder(
        BorderFactory.createEtchedBorder(BevelBorder.LOWERED), "SAX Options", TitledBorder.LEFT,
        TitledBorder.CENTER, new Font(TITLE_FONT, Font.PLAIN, 10)));

    MigLayout optionsPaneLayout = new MigLayout("insets 0 0 0 0", "[]10[grow,fill]", "[]");

    optionsPanel.setLayout(optionsPaneLayout);

    optionsPanel.add(new JLabel(SAX_NORMALIZATION_THRESHOLD_LABEL));

    optionsPanel.add(normalizationThresholdField, "wrap");

    res.add(optionsPanel, "pad 0 0 0 0");

    return res;
  }

  private Component buildStrategyPanel() {

    // the resulting panel
    //
    JPanel res = new JPanel(
        new MigLayout("insets 0 0 0 0", "[fill,grow]", "[5:5:5][fill,grow 100]"));

    // the "spacer" JPanel strategyPanel = new JPanel();
    res.add(new JLabel(), "wrap");

    // the radio buttons panel
    JPanel strategyPanel = new JPanel();

    strategyPanel.setBorder(BorderFactory.createTitledBorder(
        BorderFactory.createEtchedBorder(BevelBorder.LOWERED), "Set the rule coverage strategy",
        TitledBorder.LEFT, TitledBorder.CENTER, new Font(TITLE_FONT, Font.PLAIN, 10)));

    MigLayout buttonsPaneLayout = new MigLayout("insets 0 0 0 0", "[]", "[][][][]");

    strategyPanel.setLayout(buttonsPaneLayout);

    // Create the STRATEGY radio components.
    //
    strategyRadioButtons[0] = new JRadioButton("rule count (i.e. coverage classic)");
    strategyRadioButtons[0].setActionCommand(STRATEGY_COUNT);

    strategyRadioButtons[1] = new JRadioButton("rule level increment");
    strategyRadioButtons[1].setActionCommand(STRATEGY_LEVEL);

    strategyRadioButtons[2] = new JRadioButton("rule occurrence increment");
    strategyRadioButtons[2].setActionCommand(STRATEGY_OCCURRENCE);

    strategyRadioButtons[3] = new JRadioButton(
        "rule yield (number of words in expanded form) increment");
    strategyRadioButtons[3].setActionCommand(STRATEGY_YIELD);

    strategyRadioButtons[4] = new JRadioButton("product of level and occurrence increment");
    strategyRadioButtons[4].setActionCommand(STRATEGY_PRODUCT);

    for (int i = 0; i < STRATEGY_BUTTONS_NUM; i++) {
      strategyRadioGroup.add(strategyRadioButtons[i]);
    }
    strategyRadioButtons[0].setSelected(true);

    int numChoices = strategyRadioButtons.length;

    for (int i = 0; i < numChoices; i++) {
      strategyPanel.add(strategyRadioButtons[i], "wrap");
    }

    res.add(strategyPanel, "pad 0 0 0 0");
    return res;
  }

  private Component buildGIImplementationPanel() {
    // the resulting panel
    //
    JPanel res = new JPanel(
        new MigLayout("insets 0 0 0 0", "[fill,grow]", "[5:5:5][fill,grow 100]"));

    // the "spacer"
    res.add(new JLabel(), "wrap");

    // Create the GI radio components.
    //
    JPanel giOptionPanel = new JPanel();

    giOptionPanel.setBorder(BorderFactory.createTitledBorder(
        BorderFactory.createEtchedBorder(BevelBorder.LOWERED), "Set the GI implementation",
        TitledBorder.LEFT, TitledBorder.CENTER, new Font(TITLE_FONT, Font.PLAIN, 10)));

    MigLayout buttonsPaneLayout = new MigLayout("insets 0 0 0 0", "[]", "[][]");

    giOptionPanel.setLayout(buttonsPaneLayout);

    giRadioButtons[0] = new JRadioButton("Sequitur");
    giRadioButtons[0].setActionCommand(GI_SEQUITUR);

    giRadioButtons[1] = new JRadioButton("RePair");
    giRadioButtons[1].setActionCommand(GI_REPAIR);

    for (int i = 0; i < GI_BUTTONS_NUM; i++) {
      giRadioGroup.add(giRadioButtons[i]);
    }
    giRadioButtons[0].setSelected(true);

    int numChoices = giRadioButtons.length;

    for (int i = 0; i < numChoices; i++) {
      giOptionPanel.add(giRadioButtons[i], "wrap");
    }

    res.add(giOptionPanel, "pad 0 0 0 0");

    return res;
  }

  private Component buildOutputFilesPanel() {
    // the resulting panel
    //
    JPanel res = new JPanel(
        new MigLayout("insets 0 0 0 0", "[fill,grow]", "[5:5:5][fill,grow 100]"));

    // the "spacer"
    res.add(new JLabel(), "wrap");

    // Create the GI radio components.
    //
    JPanel outputConfigurationPanel = new JPanel();

    outputConfigurationPanel.setBorder(BorderFactory.createTitledBorder(
        BorderFactory.createEtchedBorder(BevelBorder.LOWERED), "Configure the output filenames",
        TitledBorder.LEFT, TitledBorder.CENTER, new Font(TITLE_FONT, Font.PLAIN, 10)));

    MigLayout filenamesLayout = new MigLayout("insets 0 0 0 0", "[][grow,fill]", "10[]10[]10[]");

    outputConfigurationPanel.setLayout(filenamesLayout);

    outputConfigurationPanel.add(new JLabel(OUTPUT_RULE_DENSITY_CURVE_LABEL));
    outputConfigurationPanel.add(outputRuleCoverageFilename, "wrap");

    outputConfigurationPanel.add(new JLabel(OUTPUT_GRAMMAR_LABEL));
    outputConfigurationPanel.add(outputGrammarFileName, "wrap");

    outputConfigurationPanel.add(new JLabel(OUTPUT_ANOMALY_LABEL));
    outputConfigurationPanel.add(outputAnomalyFileName, "wrap");

    outputConfigurationPanel.add(new JLabel(OUTPUT_CHARTS_LABEL));
    outputConfigurationPanel.add(outputChartsFolderName, "wrap");

    res.add(outputConfigurationPanel, "pad 0 0 0 0");

    return res;
  }

  private void setValues(UserSession userSession) {
    //
    // the computation params
    strategyRadioButtons[userSession.countStrategy.index()].setSelected(true);
    giRadioButtons[userSession.giAlgorithm.toAlgIndex()].setSelected(true);
    normalizationThresholdField
        .setText(formatNormalizationThreshold(userSession.normalizationThreshold));
    //
    // the output parameters
    outputRuleCoverageFilename.setText(userSession.ruleDensityOutputFileName);
    outputGrammarFileName.setText(userSession.grammarOutputFileName);
    outputAnomalyFileName.setText(userSession.anomaliesOutputFileName);
    outputChartsFolderName.setText(userSession.chartsSaveFolder);
  }

  public CoverageCountStrategy getSelectedStrategyValue() {
    return CoverageCountStrategy.fromValue(strategyRadioGroup.getSelection().getActionCommand());
  }

  public GIAlgorithm getSelectedAlgorithmValue() {
    return GIAlgorithm.fromValue(giRadioGroup.getSelection().getActionCommand());
  }

  /**
   * Normalization threshold getter.
   * 
   * @return The normalization threshold value.
   * @throws IllegalArgumentException if the field does not hold a number greater than 0.
   */
  public Double getNormalizationThreshold() {
    return parseNormalizationThreshold(normalizationThresholdField.getText());
  }

  /**
   * Formats a threshold for the options dialog so that {@link #parseNormalizationThreshold}
   * reads back the same value.
   *
   * @param threshold the threshold.
   * @return its text.
   */
  static String formatNormalizationThreshold(double threshold) {
    return Double.toString(threshold);
  }

  /**
   * The threshold field, for tests that type into it.
   *
   * @return the field.
   */
  static JTextField normalizationThresholdField() {
    return normalizationThresholdField;
  }

  /**
   * Writes the dialog's values into the session. The threshold is checked first; if it is not a
   * number greater than 0, nothing is written.
   *
   * @param session the session to write into.
   * @throws IllegalArgumentException if the threshold field does not hold a number greater than
   *     0; the session is unchanged.
   */
  public void saveValues(UserSession session) {
    double threshold = getNormalizationThreshold();
    session.countStrategy = getSelectedStrategyValue();
    session.giAlgorithm = getSelectedAlgorithmValue();
    session.normalizationThreshold = threshold;
    session.grammarOutputFileName = getGrammarOutputFileName();
    session.ruleDensityOutputFileName = getRuleCoverageFileName();
    session.anomaliesOutputFileName = getAnomalyOutputFileName();
    session.chartsSaveFolder = getChartsFolderName();
  }

  /**
   * Parses the normalization threshold typed in the options dialog: the text as Java reads a
   * double (so 1e-3 is accepted), with no locale, grouping or rounding.
   *
   * @param text the field's text.
   * @return the threshold, a finite number greater than 0.
   * @throws IllegalArgumentException if the text is not a number, or the number is 0, negative,
   *     NaN or infinite.
   */
  static double parseNormalizationThreshold(String text) {
    double threshold;
    try {
      threshold = Double.parseDouble(text);
    }
    catch (NumberFormatException e) {
      throw new IllegalArgumentException(
          "normalization threshold must be a finite number > 0, got \"" + text + "\"", e);
    }
    if (!NormalizationThresholdValidator.isValid(threshold)) {
      throw new IllegalArgumentException(NormalizationThresholdValidator.message(threshold));
    }
    return threshold;
  }

  /**
   * Get the rule coverage output filename.
   * 
   * @return the coverage file name.
   */
  public String getRuleCoverageFileName() {
    return outputRuleCoverageFilename.getText();
  }

  /**
   * Get the rule coverage output filename.
   * 
   * @return the output file name.
   */
  public String getGrammarOutputFileName() {
    return outputGrammarFileName.getText();
  }

  /**
   * Get the rule coverage output filename.
   * 
   * @return the output folder name.
   */
  public String getChartsFolderName() {
    return outputChartsFolderName.getText();
  }

  /**
   * Get the rule coverage output filename.
   * 
   * @return the output file name.
   */
  public String getAnomalyOutputFileName() {
    return outputAnomalyFileName.getText();
  }
}
