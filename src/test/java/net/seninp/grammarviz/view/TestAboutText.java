package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;
import org.junit.Test;

/**
 * The About dialog reads /AboutText.html from the class path (GV2-P1-13). The file sat in
 * src/resources, which Maven does not package, so every jar lacked it and the dialog was empty.
 * Ruling 93: the text names the version, the GitHub URL, the licence and the citation, with no
 * affiliation and no e-mail address; before, it was the 2014 text of GrammarViz 2.0.
 */
public class TestAboutText {

  private static String readAboutHtml() throws Exception {
    URL url = AboutGrammarVizDialog.class.getResource("/AboutText.html");
    assertNotNull("AboutText.html is not on the class path", url);
    try (InputStream in = url.openStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  public void aboutTextIsOnTheClassPath() throws Exception {
    assertTrue(readAboutHtml().contains("GrammarViz"));
  }

  @Test
  public void aboutTextNamesTheVersionUrlLicenceAndCitation() throws Exception {
    String html = readAboutHtml();
    // the version comes from the pom by resource filtering
    assertFalse("the version placeholder was not filled in", html.contains("${"));
    // the dialog shows the file in a JEditorPane, whose kit is HTMLEditorKit
    HTMLEditorKit kit = new HTMLEditorKit();
    HTMLDocument doc = (HTMLDocument) kit.createDefaultDocument();
    kit.read(new StringReader(html), doc, 0);
    String text = doc.getText(0, doc.getLength());
    assertTrue(text, text.matches("(?s)\\s*GrammarViz \\d+\\.\\d+\\.\\d+(-SNAPSHOT)?\\s.*"));
    assertTrue(text, text.contains("https://github.com/GrammarViz2/grammarviz2_src"));
    assertTrue(text, text.contains("GNU General Public License v2.0"));
    assertTrue(text, text.contains("https://doi.org/10.1145/3051126"));
    assertFalse("no e-mail address", html.contains("@") || html.contains("mailto"));
    assertFalse("no affiliation", text.contains("University"));
    assertFalse("no 2.0 version line", text.contains("beta"));
  }

  @Test
  public void theLinksHaveAHandler() {
    // a JEditorPane opens no link by itself; before, the pane had no handler and a click did
    // nothing. The browser itself cannot be opened in a test.
    assertEquals(1, AboutGrammarVizDialog.createTextPane().getHyperlinkListeners().length);
  }
}
