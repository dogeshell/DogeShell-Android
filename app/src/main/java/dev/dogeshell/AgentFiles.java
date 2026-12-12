package dev.dogeshell;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

final class AgentFiles {
  final Path selection, root, home;
  final boolean single;
  final Map<String, String> originals = new TreeMap<>();
  static final Set<String> EXT =
      new HashSet<>(
          Arrays.asList(
              "java kt kts sh py rb go rs c cc cpp h hpp html htm css js jsx ts tsx json xml yaml yml toml md txt php sql gradle properties vue svelte scss dart swift csv"
                  .split(" ")));
  static final Set<String> OMIT =
      new HashSet<>(
          Arrays.asList("node_modules", "build", "dist", "vendor", "target", "out", "coverage"));

  AgentFiles(Path home, Path selected) throws IOException {
    this.home = home;
    Workspace.checked(home, selected);
    selection = selected;
    for (Path part : home.relativize(selected)) {
      String n = part.toString();
      if (n.startsWith(".") || OMIT.contains(n))
        throw new IOException("Choose a visible project source outside generated directories");
    }
    single = Files.isRegularFile(selected, LinkOption.NOFOLLOW_LINKS);
    root = single ? selected.getParent() : selected;
    if (single) {
      String name = selected.getFileName().toString();
      allow(name);
      originals.put(name, read(selected, 96000));
      return;
    }
    if (!Files.isDirectory(root)) throw new IOException("Choose a workspace file or directory");
    final int[] used = {0}, visited = {0};
    Files.walkFileTree(
        root,
        EnumSet.noneOf(FileVisitOption.class),
        10,
        new SimpleFileVisitor<Path>() {
          public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes at) {
            if (++visited[0] > 4096) return FileVisitResult.TERMINATE;
            String n = p.getFileName().toString();
            return !p.equals(root) && (n.startsWith(".") || OMIT.contains(n))
                ? FileVisitResult.SKIP_SUBTREE
                : FileVisitResult.CONTINUE;
          }

          public FileVisitResult visitFile(Path p, BasicFileAttributes at) throws IOException {
            if (++visited[0] > 4096) return FileVisitResult.TERMINATE;
            if (!at.isRegularFile() || at.size() > 32000 || used[0] + at.size() > 96000)
              return FileVisitResult.CONTINUE;
            String rel = root.relativize(p).toString();
            try {
              allow(rel);
            } catch (IOException ignored) {
              return FileVisitResult.CONTINUE;
            }
            String text;
            try {
              text = read(p, 32000);
            } catch (IOException ignored) {
              return FileVisitResult.CONTINUE;
            }
            originals.put(rel, text);
            used[0] += text.getBytes(StandardCharsets.UTF_8).length;
            return originals.size() >= 32 ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
          }
        });
  }

  static void allow(String rel) throws IOException {
    if (rel.isEmpty()
        || rel.length() > 320
        || rel.startsWith("/")
        || rel.contains("\\")
        || rel.chars().anyMatch(c -> c < 32 || c == 127))
      throw new IOException("Invalid project path");
    String[] parts = rel.split("/", -1);
    for (String part : parts)
      if (part.isEmpty() || part.startsWith(".") || OMIT.contains(part))
        throw new IOException("Restricted project path: " + rel);
    String n = parts[parts.length - 1].toLowerCase(Locale.ROOT);
    if (n.matches(".*(credential|secret|private[-_]?key|keystore|local\\.properties).*")
        || !(EXT.contains(n.substring(n.lastIndexOf('.') + 1))
            || n.equals("dockerfile")
            || n.equals("makefile"))) throw new IOException("Choose a source or text file: " + rel);
  }

  static String read(Path p, int max) throws IOException {
    try (InputStream in = Files.newInputStream(p, LinkOption.NOFOLLOW_LINKS)) {
      String text =
          StandardCharsets.UTF_8
              .newDecoder()
              .decode(java.nio.ByteBuffer.wrap(Streams.read(in, max)))
              .toString();
      if (text.indexOf(0) >= 0) throw new IOException("Binary content");
      return text;
    }
  }

  void validateName(String name) throws IOException {
    allow(name);
    if (single && !name.equals(selection.getFileName().toString()))
      throw new IOException("Change leaves the selected file");
  }

  Path destination(String name) throws IOException {
    validateName(name);
    Path p = Workspace.below(root, name);
    Workspace.checked(home, p);
    return p;
  }

  synchronized void apply(Map<String, String> changes) throws IOException {
    if (changes.isEmpty() || changes.size() > 24) throw new IOException("Choose 1–24 changes");
    List<String> applied = new ArrayList<>();
    List<Path> createdDirs = new ArrayList<>();
    int total = 0;
    for (Map.Entry<String, String> item : changes.entrySet()) {
      Path p = destination(item.getKey());
      String original = originals.get(item.getKey());
      total += item.getValue().getBytes(StandardCharsets.UTF_8).length;
      if (total > 512000) throw new IOException("Generated files exceed 500 KiB");
      if (original == null && Files.exists(p, LinkOption.NOFOLLOW_LINKS))
        throw new IOException("Existing file was outside the AI context: " + item.getKey());
      if (original != null && !original.equals(read(p, 96000)))
        throw new IOException("File changed since preview: " + item.getKey());
    }
    try {
      for (Map.Entry<String, String> item : changes.entrySet()) {
        String name = item.getKey(), before = originals.get(name);
        Path p = destination(name);
        Deque<Path> missing = new ArrayDeque<>();
        for (Path d = p.getParent(); !Files.exists(d); d = d.getParent()) missing.push(d);
        while (!missing.isEmpty()) {
          Path d = missing.pop();
          Files.createDirectory(d);
          createdDirs.add(d);
        }
        if (before != null) Workspace.save(p, item.getValue(), before);
        else {
          Path tmp = Files.createTempFile(p.getParent(), ".doge-ai-", ".tmp");
          try {
            Files.write(tmp, item.getValue().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, p);
          } finally {
            Files.deleteIfExists(tmp);
          }
        }
        applied.add(name);
      }
    } catch (IOException ex) {
      Collections.reverse(applied);
      for (String name : applied)
        try {
          Path p = destination(name);
          String old = originals.get(name);
          if (old != null) Workspace.save(p, old, changes.get(name));
          else if (read(p, 512000).equals(changes.get(name))) Files.delete(p);
        } catch (IOException rollback) {
          ex.addSuppressed(rollback);
        }
      Collections.reverse(createdDirs);
      for (Path d : createdDirs)
        try {
          Files.deleteIfExists(d);
        } catch (IOException ignored) {
        }
      throw ex;
    }
  }
}
