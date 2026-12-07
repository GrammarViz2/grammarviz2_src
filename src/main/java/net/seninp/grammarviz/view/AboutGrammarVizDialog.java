package net.seninp.grammarviz.view;

import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.net.URISyntaxException;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.HyperlinkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.miginfocom.swing.MigLayout;

/**
 * Help &gt; About: shows /AboutText.html, whose links open in the browser.
 */
public class AboutGrammarVizDialog extends JDialog implements ActionListener {

  private static final Logger LOGGER = LoggerFactory.getLogger(AboutGrammarVizDialog.class);

  private static final long serialVersionUID = -8273240552350932580L;

  private static final String OK_BUTTON_TEXT = "OK";

  /**
   * Builds the dialog and shows it, modal.
   *
   * @param parentFrame the main window, or null.
   */
  public AboutGrammarVizDialog(JFrame parentFrame) {

    super(parentFrame, "About GrammarViz", true);
    if (parentFrame != null) {
      Dimension parentSize = parentFrame.getSize();
      Point p = parentFrame.getLocation();
      setLocation(p.x + parentSize.width / 4, p.y + parentSize.height / 4);
    }

    JEditorPane aboutTextPane = createTextPane();

    // Put the editor pane in a scroll pane.
    JScrollPane editorScrollPane = new JScrollPane(aboutTextPane);
    editorScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);

    MigLayout mainFrameLayout = new MigLayout("fill", "[grow,center]", "[grow]5[]");

    getContentPane().setLayout(mainFrameLayout);

    // 400 px holds the text on macOS (352 px) with room for larger fonts elsewhere
    getContentPane().add(editorScrollPane, "h 200:400:,w 400:500:,growx,growy,wrap");

    JPanel buttonPane = new JPanel();
    JButton okButton = new JButton(OK_BUTTON_TEXT);

    buttonPane.add(okButton);
    okButton.addActionListener(this);

    getContentPane().add(buttonPane, "wrap");

    pack();
    setVisible(true);

  }

  /**
   * The read-only pane with /AboutText.html. A click on a link opens it in the browser; before,
   * the pane had no link handler and a click did nothing.
   *
   * @return the pane.
   */
  static JEditorPane createTextPane() {
    JEditorPane pane = new JEditorPane();
    pane.setEditable(false);
    java.net.URL helpURL = AboutGrammarVizDialog.class.getResource("/AboutText.html");
    if (helpURL != null) {
      try {
        pane.setPage(helpURL);
      }
      catch (IOException e) {
        LOGGER.error("attempted to read a bad URL: {}", helpURL, e);
      }
    }
    else {
      LOGGER.error("couldn't find file: AboutText.html");
    }
    pane.addHyperlinkListener(e -> {
      if (HyperlinkEvent.EventType.ACTIVATED.equals(e.getEventType()) && e.getURL() != null) {
        openInBrowser(e.getURL());
      }
    });
    return pane;
  }

  private static void openInBrowser(java.net.URL url) {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
      LOGGER.warn("cannot open a browser here; the link is {}", url);
      return;
    }
    try {
      Desktop.getDesktop().browse(url.toURI());
    }
    catch (IOException | URISyntaxException e) {
      LOGGER.error("cannot open {} in the browser", url, e);
    }
  }

  @Override
  public void actionPerformed(ActionEvent e) {
    if (OK_BUTTON_TEXT.equalsIgnoreCase(e.getActionCommand())) {
      this.dispose();
    }
  }

  /** This method clears the dialog and hides it. */
  public void clearAndHide() {
    setVisible(false);
  }
}
