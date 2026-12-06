package net.seninp.grammarviz.view;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/**
 * The About dialog reads /AboutText.html from the class path (GV2-P1-13). The file sat in
 * src/resources, which Maven does not package, so every jar lacked it and the dialog was empty.
 */
public class TestAboutText {

  @Test
  public void aboutTextIsOnTheClassPath() throws Exception {
    URL url = AboutGrammarVizDialog.class.getResource("/AboutText.html");
    assertNotNull("AboutText.html is not on the class path", url);
    try (InputStream in = url.openStream()) {
      String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(text.contains("GrammarViz"));
    }
  }
}
