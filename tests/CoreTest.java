package dev.dogeshell;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Host-JVM regression checks for the code used in the Android APK. */
public class CoreTest {
  interface Job {
    void run() throws Exception;
  }

  static int count;

  static void check(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    count++;
    System.out.println("PASS " + name);
  }

  static void rejects(Job f, String name) throws Exception {
    try {
      f.run();
    } catch (IOException expected) {
      check(true, name);
      return;
    }
    throw new AssertionError(name);
  }

  static String request(SiteServer site, String method, String path, String host) throws Exception {
    URI uri = new URI(site.url());
    try (Socket s = new Socket("127.0.0.1", uri.getPort())) {
      s.setSoTimeout(3000);
      s.getOutputStream()
          .write(
              (method + " " + path + " HTTP/1.1\r\nHost: " + host + "\r\n\r\n")
                  .getBytes(StandardCharsets.US_ASCII));
      return new String(s.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  public static void main(String[] args) throws Exception {
    Path home = Files.createTempDirectory("dogeshell-test");
    try {
      Path storage = Files.createDirectory(home.resolve("app-files"));
      Workspace.verifyRuntimeStorage(storage, storage);
      Path alias = Files.createSymbolicLink(home.resolve("runtime-files"), storage);
      Workspace.verifyRuntimeStorage(storage, alias);
      check(true, "runtime storage verified through a different path");
      Path other = Files.createDirectory(home.resolve("other-profile"));
      rejects(() -> Workspace.verifyRuntimeStorage(storage, other), "isolated profile rejected");
      rejects(
          () -> Workspace.verifyRuntimeStorage(storage, home.resolve("missing")),
          "unavailable runtime path rejected");
      try (DirectoryStream<Path> entries = Files.newDirectoryStream(storage)) {
        check(!entries.iterator().hasNext(), "setup probes removed after success and failure");
      }
      rejects(() -> Workspace.below(home, "../escape"), "parent path rejected");
      rejects(() -> Workspace.child(home, "a/b"), "nested name rejected");
      Path agentRoot = Files.createDirectory(home.resolve("agent"));
      Files.write(agentRoot.resolve("main.py"), "print(1)".getBytes(StandardCharsets.UTF_8));
      Files.write(agentRoot.resolve(".env"), "PRIVATE".getBytes(StandardCharsets.UTF_8));
      Files.createSymbolicLink(agentRoot.resolve("external.py"), home.resolve("outside.py"));
      AgentFiles group = new AgentFiles(home, agentRoot);
      check(
          group.originals.keySet().equals(Collections.singleton("main.py")),
          "scoped agent context excludes hidden files and symbolic links");
      Map<String, String> changes = new LinkedHashMap<>();
      changes.put("main.py", "print(2)");
      changes.put("tests/test_main.py", "assert True");
      group.apply(changes);
      check(
          Files.exists(agentRoot.resolve("tests/test_main.py"))
              && Workspace.readText(agentRoot.resolve("main.py")).equals("print(2)"),
          "agent creates directories and edits existing source");
      rejects(() -> group.apply(changes), "stale agent plan rejected");
      AgentFiles single = new AgentFiles(home, agentRoot.resolve("main.py"));
      rejects(
          () -> single.apply(Collections.singletonMap("elsewhere.py", "pass")),
          "file agent restricted to selected file");
      rejects(
          () -> group.apply(Collections.singletonMap("../escape.py", "pass")),
          "agent cannot traverse out of project");
      rejects(
          () -> group.apply(Collections.singletonMap("external.py", "pass")),
          "agent cannot follow symbolic links");
      AgentFiles latest = new AgentFiles(home, agentRoot);
      Map<String, String> conflict = new LinkedHashMap<>();
      conflict.put("new.py", "x");
      conflict.put("new.py/nested.py", "x");
      rejects(() -> latest.apply(conflict), "multi-file conflict reported");
      check(!Files.exists(agentRoot.resolve("new.py")), "failed write set rolled back");
      Path decoded = Files.createDirectory(home.resolve("decoded"));
      Path xml = decoded.resolve("AndroidManifest.xml");
      Files.write(
          xml,
          ("<manifest xmlns:android='http://schemas.android.com/apk/res/android'><application"
               + " android:label='Old'><activity-alias"
               + " android:name='Launcher'><intent-filter><action"
               + " android:name='android.intent.action.MAIN'/><category"
               + " android:name='android.intent.category.LAUNCHER'/></intent-filter></activity-alias></application></manifest>")
              .getBytes(StandardCharsets.UTF_8));
      ApkResources.edit(decoded, "Doge & Co.", null);
      check(
          Workspace.readText(xml).contains("android:label=\"@string/dogeshell_"),
          "APK application and launcher label reference updated");
      ApkResources.edit(decoded, null, new byte[] {1, 2, 3});
      check(
          Workspace.readText(xml).contains("android:roundIcon=\"@drawable/dogeshell_"),
          "APK launcher icon references updated");
      Files.write(xml, "<!DOCTYPE f><manifest/>".getBytes(StandardCharsets.UTF_8));
      rejects(() -> ApkResources.manifest(xml), "external document type rejected");
      Path site = Projects.create(home, "web", 0);
      for (int i = 1; i < 4; i++)
        check(Files.isDirectory(Projects.create(home, "starter" + i, i)), "starter template " + i);
      rejects(() -> Projects.create(home, "web", 0), "existing project preserved");
      Path file = site.resolve("index.html");
      String original = Workspace.readText(file);
      Workspace.save(file, "hello नमस्ते", original);
      check(Workspace.readText(file).equals("hello नमस्ते"), "UTF-8 editor save");
      rejects(() -> Workspace.save(file, "stale", original), "concurrent edit detected");
      Path copy = home.resolve("copy");
      Workspace.transfer(site, copy, false);
      check(
          Workspace.readText(copy.resolve("index.html")).equals("hello नमस्ते"), "recursive copy");
      rejects(
          () -> Workspace.transfer(site, site.resolve("nested"), false),
          "recursive destination rejected");
      Path moved = home.resolve("moved");
      Workspace.transfer(copy, moved, true);
      check(Files.isDirectory(moved) && !Files.exists(copy), "move");
      Files.createSymbolicLink(site.resolve("alias"), moved.resolve("index.html"));
      rejects(() -> Workspace.checked(site, site.resolve("alias")), "editor symlink rejection");
      try (SiteServer server = new SiteServer(site, 0)) {
        if (server.preview("HEAD", "/missing?private=value") != 404
            || !server.history().contains("HEAD /missing  →  404")
            || server.history().contains("private")) throw new AssertionError("local inspector");
        try {server.preview("GET","//example.com/");throw new AssertionError("external target");}
        catch (IOException expected) {}
        server.clearHistory();
        if (!server.history().isEmpty()) throw new AssertionError("clear history");

        String page = request(server, "GET", "/", "localhost:8081");
        check(
            page.startsWith("HTTP/1.1 200") && page.endsWith("hello नमस्ते"),
            "loopback GET through forwarded host and port");
        String head = request(server, "HEAD", "/", "127.0.0.1");
        check(head.startsWith("HTTP/1.1 200") && head.endsWith("\r\n\r\n"), "HEAD has no body");
        for (String p : List.of("/alias", "/%2e%2e/private", "/.secret", "//other/file", "/absent"))
          check(request(server, "GET", p, "localhost").startsWith("HTTP/1.1 404"), "blocked " + p);
        check(
            request(server, "POST", "/", "localhost").startsWith("HTTP/1.1 405"),
            "server is read-only");
        check(
            request(server, "GET", "/", "example.com").startsWith("HTTP/1.1 403"),
            "untrusted host rejected");
        rejects(
            () -> new SiteServer(site, new URI(server.url()).getPort()), "port collision reported");
      }
      Workspace.remove(site);
      check(
          Files.isRegularFile(moved.resolve("index.html")), "delete never follows symbolic links");
      System.out.println(count + " checks passed");
    } finally {
      Workspace.remove(home);
    }
  }
}
