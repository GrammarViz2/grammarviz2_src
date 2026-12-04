package net.seninp.grammarviz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Projects that depend on grammarviz2 must not inherit an SLF4J provider (audit GV-10). Logback
 * reaches them two ways, and each needs its own guard: our own dependency, unless it is optional,
 * and jmotif-gi 2.1.1's runtime-scope one, unless it is excluded.
 */
public class TestPomDependencies {

  private List<Element> dependencies;

  /** The direct child element's text, or null. */
  private static String child(Element e, String name) {
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element && name.equals(n.getNodeName())) {
        return n.getTextContent().trim();
      }
    }
    return null;
  }

  private static List<Element> children(Element e, String name) {
    List<Element> res = new ArrayList<Element>();
    for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element && name.equals(n.getNodeName())) {
        res.add((Element) n);
      }
    }
    return res;
  }

  @Before
  public void readPom() throws Exception {
    Element project = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(new File("pom.xml")).getDocumentElement();
    List<Element> sections = children(project, "dependencies");
    assertEquals(1, sections.size());
    dependencies = children(sections.get(0), "dependency");
  }

  private Element dependency(String artifactId) {
    for (Element d : dependencies) {
      if (artifactId.equals(child(d, "artifactId"))) {
        return d;
      }
    }
    return null;
  }

  @Test
  public void ownLogbackIsOptional() {
    Element logback = dependency("logback-classic");
    assertNotNull("no logback-classic dependency in pom.xml", logback);
    // runtime scope alone is transitive; optional keeps it out of consumers' class paths
    assertEquals("runtime", child(logback, "scope"));
    assertEquals("true", child(logback, "optional"));
  }

  @Test
  public void jmotifGiLogbackIsExcluded() {
    Element gi = dependency("jmotif-gi");
    assertNotNull("no jmotif-gi dependency in pom.xml", gi);
    boolean excluded = false;
    NodeList exclusions = gi.getElementsByTagName("exclusion");
    for (int i = 0; i < exclusions.getLength(); i++) {
      Element x = (Element) exclusions.item(i);
      excluded |= "ch.qos.logback".equals(child(x, "groupId"))
          && "logback-classic".equals(child(x, "artifactId"));
    }
    assertTrue("jmotif-gi must exclude ch.qos.logback:logback-classic", excluded);
  }
}
