package dev.dogeshell;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

final class ApkResources {
  static final String ANDROID = "http://schemas.android.com/apk/res/android";

  static Document manifest(Path file) throws Exception {
    return parse(Workspace.readText(file));
  }

  private static Document parse(String xml) throws Exception {
    if (xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE"))
      throw new IOException("Unsupported XML document type");
    DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    f.setExpandEntityReferences(false);
    javax.xml.parsers.DocumentBuilder parser = f.newDocumentBuilder();
    parser.setEntityResolver(
        (id, url) -> {
          throw new org.xml.sax.SAXException("External entity unavailable");
        });
    return parser.parse(new InputSource(new StringReader(xml)));
  }

  static void edit(Path dir, String label, byte[] icon) throws Exception {
    Path file = dir.resolve("AndroidManifest.xml");
    Workspace.checked(dir, file);
    String before = Workspace.readText(file);
    Document doc = parse(before);
    Element app = (Element) doc.getElementsByTagName("application").item(0);
    if (app == null) throw new IOException("Decoded manifest has no application");
    Set<Element> targets = new LinkedHashSet<>();
    targets.add(app);
    NodeList filters = app.getElementsByTagName("intent-filter");
    for (int i = 0; i < filters.getLength(); i++) {
      Element filter = (Element) filters.item(i);
      boolean main = false, launcher = false;
      for (Node n = filter.getFirstChild(); n != null; n = n.getNextSibling())
        if (n instanceof Element) {
          String value = ((Element) n).getAttributeNS(ANDROID, "name");
          main |= n.getNodeName().equals("action") && value.equals("android.intent.action.MAIN");
          launcher |=
              n.getNodeName().equals("category")
                  && (value.equals("android.intent.category.LAUNCHER")
                      || value.equals("android.intent.category.LEANBACK_LAUNCHER"));
        }
      if (main && launcher) targets.add((Element) filter.getParentNode());
    }
    String id = "dogeshell_" + UUID.randomUUID().toString().replace("-", "");
    Path asset = null;
    if (label != null) {
      if (label.trim().isEmpty() || label.length() > 120 || label.chars().anyMatch(c -> c < 32))
        throw new IOException("Enter a label of 1–120 printable characters");
      asset = dir.resolve("res/values/" + id + ".xml");
      Workspace.checked(dir, asset);
      Files.createDirectories(asset.getParent());
      String value =
          label
              .replace("\\", "\\\\")
              .replace("'", "\\'")
              .replace("\"", "\\\"")
              .replace("&", "&amp;")
              .replace("<", "&lt;")
              .replace(">", "&gt;");
      Files.write(
          asset,
          ("<resources><string name=\"" + id + "\">\"" + value + "\"</string></resources>")
              .getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE_NEW);
      for (Element elem : targets) elem.setAttributeNS(ANDROID, "android:label", "@string/" + id);
    } else {
      asset = dir.resolve("res/drawable-nodpi/" + id + ".png");
      Workspace.checked(dir, asset);
      Files.createDirectories(asset.getParent());
      Files.write(asset, icon, StandardOpenOption.CREATE_NEW);
      for (Element elem : targets) {
        elem.setAttributeNS(ANDROID, "android:icon", "@drawable/" + id);
        elem.setAttributeNS(ANDROID, "android:roundIcon", "@drawable/" + id);
      }
    }
    try {
      StringWriter writer = new StringWriter();
      TransformerFactory.newInstance()
          .newTransformer()
          .transform(new DOMSource(doc), new StreamResult(writer));
      Workspace.save(file, writer.toString(), before);
    } catch (Exception e) {
      Files.deleteIfExists(asset);
      throw e;
    }
  }
}
