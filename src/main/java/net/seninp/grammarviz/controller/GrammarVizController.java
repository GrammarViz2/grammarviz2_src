package net.seninp.grammarviz.controller;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import javax.swing.JFileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.seninp.grammarviz.model.GrammarVizListener;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizMessageBoard;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.grammarviz.session.UserSession;

/**
 * Implements the Controler component for GrammarViz2 GUI MVC.
 * 
 * @author psenin
 * 
 */
public class GrammarVizController implements ActionListener {

  private static final Logger LOGGER = LoggerFactory.getLogger(GrammarVizController.class);

  private GrammarVizModel model;

  private UserSession session;

  /** Broadcasts controller messages to listeners (replaces the deprecated Observable). */
  private final GrammarVizMessageBoard messageBoard = new GrammarVizMessageBoard();

  /**
   * Registers a listener for controller messages.
   *
   * @param listener the listener to add.
   */
  public void addListener(GrammarVizListener listener) {
    this.messageBoard.addListener(listener);
  }

  /**
   * Unregisters a controller message listener.
   *
   * @param listener the listener to remove.
   */
  public void removeListener(GrammarVizListener listener) {
    this.messageBoard.removeListener(listener);
  }

  /**
   * Constructor.
   * 
   * @param model the program's model.
   */
  public GrammarVizController(GrammarVizModel model) {
    super();
    this.model = model;
    this.session = new UserSession();
  }

  /**
   * Implements a listener for the "Browse" button at GUI; opens FileChooser and so on.
   * 
   * @return the action listener.
   */
  public ActionListener getBrowseFilesListener() {

    ActionListener selectDataActionListener = new ActionListener() {

      public void actionPerformed(ActionEvent e) {

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Select Data File");

        String filename = model.getDataFileName();
        if (!((null == filename) || filename.isEmpty())) {
          fileChooser.setSelectedFile(new File(filename));
        }

        if (fileChooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
          File file = fileChooser.getSelectedFile();

          // here it calls to model -informing about the selected file.
          //
          model.setDataSource(file.getAbsolutePath());
        }
      }

    };
    return selectDataActionListener;
  }

  /**
   * Load file listener.
   * 
   * @return the listener instance.
   */
  public ActionListener getLoadFileListener() {
    ActionListener loadDataActionListener = new ActionListener() {
      public void actionPerformed(ActionEvent e) {
        model.loadData(e.getActionCommand());
      }
    };
    return loadDataActionListener;
  }

  /**
   * This provide Process action listener. Gets all the parameters from the session component
   * 
   * @return the action listener.
   */
  public ActionListener getProcessDataListener() {

    ActionListener discretizeAndGrammarListener = new ActionListener() {
      public void actionPerformed(ActionEvent event) {

        log(settingsLogLine(session));

        try {
          model.processData(session.giAlgorithm, session.useSlidingWindow,
              session.numerosityReductionStrategy, session.saxWindow, session.saxPAA,
              session.saxAlphabet, session.normalizationThreshold, session.grammarOutputFileName);
        }
        catch (IOException exception) {
          LOGGER.error("error while processing data", exception);
        }

      }
    };
    return discretizeAndGrammarListener;
  }

  @Override
  public void actionPerformed(ActionEvent e) {
    this.messageBoard.fire(new GrammarVizMessage(GrammarVizMessage.STATUS_MESSAGE,
        "controller: Unknown action performed " + e.getActionCommand()));
  }

  /**
   * Gets the current session.
   * 
   * @return the user session.
   */
  public UserSession getSession() {
    return this.session;
  }

  /**
   * The log line that lists the settings an inference run uses.
   *
   * @param session the session the run reads.
   * @return the line.
   */
  static String settingsLogLine(UserSession session) {
    return "running inference with settings: SAX window: " + session.saxWindow
        + ", SAX paa: " + session.saxPAA + ", SAX alphabet: " + session.saxAlphabet
        + ", sliding window: " + session.useSlidingWindow
        + ", num.reduction: " + session.numerosityReductionStrategy
        + ", norm.threshold: " + session.normalizationThreshold + ", GI alg: "
        + session.giAlgorithm + ", grammar filename: " + session.grammarOutputFileName;
  }

  /**
   * Performs logging messages distribution.
   * 
   * @param message the message to log.
   */
  private void log(String message) {
    this.messageBoard
        .fire(new GrammarVizMessage(GrammarVizMessage.STATUS_MESSAGE, "controller: " + message));
  }
}
