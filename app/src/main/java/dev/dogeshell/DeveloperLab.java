package dev.dogeshell;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.zip.*;

final class DeveloperLab {
  static final String[] GROUPS = {
    "APK and ZIP archives",
    "Binary inspection",
    "Text and source",
    "Data conversion",
    "Project inventory"
  };
  static final String[][] TOOLS = {
    {
      "Archive summary",
      "Entry manifest",
      "Largest entries",
      "Compression savings",
      "DEX inventory",
      "Native libraries by ABI",
      "Android resource groups",
      "Asset inventory",
      "Repeated entry names",
      "Archive annotations"
    },
    {
      "File signature",
      "SHA-256 checksum",
      "CRC32 checksum",
      "Hex and ASCII dump",
      "Printable strings",
      "Byte frequency",
      "Shannon entropy",
      "ELF header",
      "PNG chunk map",
      "UTF-8 validation"
    },
    {
      "Line and word statistics",
      "Number lines",
      "Sort lines",
      "Remove duplicate lines",
      "Trim line endings",
      "Normalize newlines",
      "Show indentation",
      "Find merge conflicts",
      "Find TODO comments",
      "Longest lines"
    },
    {
      "Base64 encode",
      "Base64 decode to text",
      "Hex encode",
      "Hex decode to text",
      "URL form encode",
      "URL form decode",
      "Escape HTML text",
      "Read properties",
      "Unix seconds to ISO time",
      "ISO time to Unix seconds"
    },
    {
      "Project overview",
      "File inventory",
      "Largest files",
      "Recently modified files",
      "Empty files",
      "Extensions by disk use",
      "Repeated filenames",
      "Build manifests",
      "License files",
      "Test file inventory"
    }
  };
  static final int TEXT_LIMIT = 128 * 1024, BINARY_LIMIT = 32 * 1024 * 1024, ROW_LIMIT = 500;
  static final char[] HEX = "0123456789abcdef".toCharArray();

  static String run(Path home, Path target, int group, int id) throws Exception {
    Workspace.checked(home, target);
    if (group == 4) {
      if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS))
        throw new IOException("Select a project folder.");
      return project(target, id);
    }
    if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("Select a regular file.");
    if (group == 0) return archive(target, id);
    int limit = group == 1 ? BINARY_LIMIT : TEXT_LIMIT;
    long size = Files.size(target);
    if (size > limit)
      throw new IOException("This tool accepts files up to " + (limit / 1024) + " KiB.");
    byte[] bytes = new byte[(int) size];
    try (DataInputStream in =
        new DataInputStream(Files.newInputStream(target, LinkOption.NOFOLLOW_LINKS))) {
      in.readFully(bytes);
      if (in.read() != -1) throw new IOException("File changed while reading. Try again.");
    }
    if (group == 1) return binary(bytes, id);
    if (group == 3) return convert(bytes, id);
    return text(utf8(bytes), id);
  }

  static String utf8(byte[] b) throws IOException {
    return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
  }

  static String hex(byte[] b) {
    char[] out = new char[b.length * 2];
    int i = 0;
    for (byte v : b) {
      out[i++] = HEX[(v & 255) >>> 4];
      out[i++] = HEX[v & 15];
    }
    return new String(out);
  }

  static String rows(Collection<String> values) {
    if (values.isEmpty()) return "No matches.";
    StringBuilder out = new StringBuilder();
    int n = 0;
    for (String v : values) {
      if (n++ == ROW_LIMIT) {
        out.append("… Additional rows omitted.");
        break;
      }
      out.append(v).append('\n');
    }
    return out.toString();
  }

  static String counts(Map<String, ? extends Number> map) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, ? extends Number> e : map.entrySet())
      out.add(e.getKey() + "  " + e.getValue());
    return rows(out);
  }

  static String archive(Path p, int id) throws IOException {
    if (Files.size(p) > 128L * 1024 * 1024) throw new IOException("Archive limit is 128 MiB.");
    try (ZipFile zip = new ZipFile(p.toFile())) {
      if (zip.size() > 20000) throw new IOException("Archive exceeds 20,000 entries.");
      List<ZipEntry> entries = new ArrayList<>(Collections.list(zip.entries()));
      Map<String, Integer> groups = new TreeMap<>();
      Set<String> seen = new HashSet<>(), duplicates = new TreeSet<>();
      List<String> out = new ArrayList<>();
      if (id == 2) entries.sort(Comparator.comparingLong(ZipEntry::getSize).reversed());
      if (id == 3)
        entries.sort(
            Comparator.<ZipEntry>comparingLong(e -> e.getSize() - e.getCompressedSize())
                .reversed());
      long plain = 0, packed = 0, metadata = 0;
      int files = 0;
      if (id == 9 && zip.getComment() != null) out.add("Archive: " + zip.getComment());
      for (ZipEntry e : entries) {
        String n = e.getName();
        metadata += n.length() + (e.getComment() == null ? 0 : e.getComment().length());
        if (metadata > 2000000)
          throw new IOException("Archive metadata exceeds the inspection limit.");
        if (!seen.add(n)) duplicates.add(n);
        if (id == 1) out.add(n);
        if (id == 9 && e.getComment() != null) out.add(n + "  " + e.getComment());
        if (e.isDirectory()) continue;
        files++;
        plain += e.getSize();
        packed += e.getCompressedSize();
        if (id == 2) out.add(e.getSize() + " B  " + n);
        if (id == 3) out.add((e.getSize() - e.getCompressedSize()) + " B saved  " + n);
        if (id == 4 && n.matches("classes([0-9]+)?\\.dex")) out.add(n + "  " + e.getSize() + " B");
        if (id == 5 && n.startsWith("lib/") && n.endsWith(".so")) {
          String[] parts = n.split("/", 3);
          if (parts.length == 3) out.add(parts[1] + "  " + parts[2]);
        }
        if (id == 6 && n.startsWith("res/")) {
          String[] parts = n.split("/", 3);
          if (parts.length == 3) groups.merge(parts[1], 1, Integer::sum);
        }
        if (id == 7 && n.startsWith("assets/")) out.add(n.substring(7) + "  " + e.getSize() + " B");
      }
      if (id == 0)
        return files
            + " files\n"
            + (entries.size() - files)
            + " directory entries\n"
            + plain
            + " uncompressed bytes\n"
            + packed
            + " compressed bytes";
      if (id == 6) return counts(groups);
      return rows(id == 8 ? duplicates : out);
    }
  }

  static boolean prefix(byte[] b, int... signature) {
    if (b.length < signature.length) return false;
    for (int i = 0; i < signature.length; i++) if ((b[i] & 255) != signature[i]) return false;
    return true;
  }

  static String binary(byte[] b, int id) throws Exception {
    if (id == 0) {
      if (prefix(b, 0x7f, 69, 76, 70)) return "ELF";
      if (prefix(b, 80, 75, 3, 4) || prefix(b, 80, 75, 5, 6)) return "ZIP family (including APK)";
      if (prefix(b, 100, 101, 120, 10)) return "Android DEX";
      if (prefix(b, 137, 80, 78, 71, 13, 10, 26, 10)) return "PNG";
      if (prefix(b, 255, 216, 255)) return "JPEG";
      if (prefix(b, 37, 80, 68, 70)) return "PDF";
      if (prefix(b, 31, 139)) return "gzip";
      return "Unrecognized signature · " + b.length + " bytes";
    }
    if (id == 1) return hex(MessageDigest.getInstance("SHA-256").digest(b));
    if (id == 2) {
      CRC32 c = new CRC32();
      c.update(b);
      return String.format(Locale.ROOT, "%08x", c.getValue());
    }
    if (id == 3) {
      StringBuilder out = new StringBuilder();
      int stop = Math.min(4096, b.length);
      for (int i = 0; i < stop; i += 16) {
        out.append(String.format(Locale.ROOT, "%08x  ", i));
        for (int j = 0; j < 16; j++)
          out.append(i + j < stop ? String.format(Locale.ROOT, "%02x ", b[i + j] & 255) : "   ");
        out.append(" |");
        for (int j = i; j < Math.min(stop, i + 16); j++)
          out.append(b[j] >= 32 && b[j] < 127 ? (char) b[j] : '.');
        out.append("|\n");
      }
      if (b.length > stop) out.append("Preview: first 4096 bytes.");
      return out.toString();
    }
    if (id == 4) {
      List<String> out = new ArrayList<>();
      int start = 0;
      for (int i = 0; i <= b.length; i++) {
        if (i < b.length && b[i] >= 32 && b[i] < 127) continue;
        if (i - start >= 4) {
          out.add(
              start
                  + "  "
                  + new String(b, start, Math.min(i - start, 256), StandardCharsets.US_ASCII)
                  + (i - start > 256 ? "…" : ""));
          if (out.size() > ROW_LIMIT) break;
        }
        start = i + 1;
      }
      return rows(out);
    }
    if (id == 5 || id == 6) {
      int[] freq = new int[256];
      for (byte v : b) freq[v & 255]++;
      List<String> out = new ArrayList<>();
      double entropy = 0;
      for (int i = 0; i < 256; i++)
        if (freq[i] > 0) {
          double prob = (double) freq[i] / b.length;
          entropy -= prob * Math.log(prob) / Math.log(2);
          if (id == 5) out.add(String.format(Locale.ROOT, "%02x  %d", i, freq[i]));
        }
      return id == 5 ? rows(out) : String.format(Locale.ROOT, "%.5f bits per byte", entropy);
    }
    if (id == 7) {
      if (b.length < 20
          || !prefix(b, 127, 69, 76, 70)
          || (b[4] != 1 && b[4] != 2)
          || (b[5] != 1 && b[5] != 2)) throw new IOException("Invalid ELF header.");
      ByteOrder endian = b[5] == 1 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
      ByteBuffer header = ByteBuffer.wrap(b).order(endian);
      return (b[4] == 1 ? "ELF32" : "ELF64")
          + "\nByte order: "
          + endian
          + "\nObject type: "
          + (header.getShort(16) & 65535)
          + "\nMachine ID: "
          + (header.getShort(18) & 65535);
    }
    if (id == 8) {
      if (!prefix(b, 137, 80, 78, 71, 13, 10, 26, 10))
        throw new IOException("Invalid PNG signature.");
      List<String> out = new ArrayList<>();
      int i = 8;
      while (i <= b.length - 12) {
        long size = ByteBuffer.wrap(b, i, 4).getInt() & 0xffffffffL;
        if (size > b.length - i - 12) throw new IOException("Truncated PNG chunk.");
        String name = new String(b, i + 4, 4, StandardCharsets.US_ASCII);
        if (out.size() <= ROW_LIMIT) out.add(i + "  " + name + "  " + size + " B");
        i += (int) size + 12;
        if (name.equals("IEND")) return rows(out);
      }
      throw new IOException("Missing PNG end chunk.");
    }
    java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
    ByteBuffer in = ByteBuffer.wrap(b);
    java.nio.CharBuffer buffer = java.nio.CharBuffer.allocate(2048);
    while (true) {
      java.nio.charset.CoderResult result = decoder.decode(in, buffer, true);
      if (result.isError()) return "Invalid UTF-8 at byte " + in.position();
      if (result.isUnderflow()) return "Valid UTF-8 · " + b.length + " bytes";
      buffer.clear();
    }
  }

  static String text(String source, int id) {
    String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
    boolean end = normalized.endsWith("\n");
    List<String> lines = new ArrayList<>(Arrays.asList(normalized.split("\n", -1)));
    if (end || normalized.isEmpty()) lines.remove(lines.size() - 1);
    List<String> out = new ArrayList<>();
    switch (id) {
      case 0:
        return lines.size()
            + " lines\n"
            + (source.trim().isEmpty() ? 0 : source.trim().split("\\s+").length)
            + " words\n"
            + source.codePointCount(0, source.length())
            + " Unicode code points";
      case 1:
        for (int i = 0; i < lines.size(); i++) out.add((i + 1) + "  " + lines.get(i));
        return rows(out);
      case 2:
        Collections.sort(lines);
        break;
      case 3:
        lines = new ArrayList<>(new LinkedHashSet<>(lines));
        break;
      case 4:
        for (int i = 0; i < lines.size(); i++)
          lines.set(i, lines.get(i).replaceFirst("[ \\t]+$", ""));
        break;
      case 5:
        return normalized;
      case 6:
        for (int i = 0; i < lines.size(); i++) {
          String l = lines.get(i);
          int j = 0;
          while (j < l.length() && (l.charAt(j) == ' ' || l.charAt(j) == '\t')) j++;
          out.add((i + 1) + "  " + l.substring(0, j).replace(" ", "·").replace("\t", "→"));
        }
        return rows(out);
      case 7:
      case 8:
        for (int i = 0; i < lines.size(); i++) {
          String l = lines.get(i);
          if (id == 7
              ? (l.startsWith("<<<<<<<") || l.equals("=======") || l.startsWith(">>>>>>>"))
              : (l.contains("TODO") || l.contains("FIXME"))) out.add((i + 1) + "  " + l);
        }
        return rows(out);
      case 9:
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) order.add(i);
        final List<String> ranked = lines;
        order.sort((a, b) -> Integer.compare(ranked.get(b).length(), ranked.get(a).length()));
        for (int i : order)
          out.add("Line " + (i + 1) + "  " + lines.get(i).length() + " UTF-16 units");
        return rows(out);
    }
    return String.join("\n", lines) + (end ? "\n" : "");
  }

  static String convert(byte[] b, int id) throws Exception {
    if (id == 0) return Base64.getEncoder().encodeToString(b);
    if (id == 2) return hex(b);
    String s = utf8(b);
    switch (id) {
      case 1:
        return utf8(Base64.getDecoder().decode(s.replaceAll("\\s", "")));
      case 3:
        String compact = s.replaceAll("\\s", "");
        if (!compact.matches("(?:[a-fA-F0-9]{2})*"))
          throw new IOException("Expected pairs of hex digits.");
        byte[] result = new byte[compact.length() / 2];
        for (int i = 0; i < result.length; i++)
          result[i] = (byte) Integer.parseInt(compact.substring(i * 2, i * 2 + 2), 16);
        return utf8(result);
      case 4:
        return URLEncoder.encode(s, "UTF-8");
      case 5:
        return URLDecoder.decode(s, "UTF-8");
      case 6:
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
      case 7:
        Properties properties = new Properties();
        properties.load(new StringReader(s));
        List<String> out = new ArrayList<>();
        for (String key : new TreeSet<>(properties.stringPropertyNames()))
          out.add(key + " = " + properties.getProperty(key));
        return rows(out);
      case 8:
        return Instant.ofEpochSecond(Long.parseLong(s.trim())).toString();
      default:
        return Long.toString(Instant.parse(s.trim()).getEpochSecond());
    }
  }

  static final class Item {
    final Path path;
    final long size, modified;

    Item(Path p, BasicFileAttributes a) {
      path = p;
      size = a.size();
      modified = a.lastModifiedTime().toMillis();
    }
  }

  static String project(Path dir, int id) throws IOException {
    List<Item> items = new ArrayList<>();
    int[] visited = {0}, dirs = {0};
    Files.walkFileTree(
        dir,
        EnumSet.noneOf(FileVisitOption.class),
        16,
        new SimpleFileVisitor<Path>() {
          public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) {
            if (++visited[0] > 8000) return FileVisitResult.TERMINATE;
            String n = p.getFileName().toString();
            if (!p.equals(dir)
                && (n.startsWith(".") || n.equals("node_modules") || n.equals("build")))
              return FileVisitResult.SKIP_SUBTREE;
            dirs[0]++;
            return FileVisitResult.CONTINUE;
          }

          public FileVisitResult visitFile(Path p, BasicFileAttributes a) {
            if (++visited[0] > 8000) return FileVisitResult.TERMINATE;
            if (a.isRegularFile() && !p.getFileName().toString().startsWith("."))
              items.add(new Item(dir.relativize(p), a));
            return FileVisitResult.CONTINUE;
          }
        });
    items.sort(Comparator.comparing(v -> v.path.toString()));
    if (id == 2) items.sort(Comparator.comparingLong((Item v) -> v.size).reversed());
    if (id == 3) items.sort(Comparator.comparingLong((Item v) -> v.modified).reversed());
    List<String> out = new ArrayList<>();
    Map<String, Long> map = new TreeMap<>();
    long bytes = 0;
    for (Item item : items) {
      String path = item.path.toString(),
          n = item.path.getFileName().toString(),
          lower = n.toLowerCase(Locale.ROOT);
      bytes += item.size;
      switch (id) {
        case 1:
          out.add(path);
          break;
        case 2:
          out.add(item.size + " B  " + path);
          break;
        case 3:
          out.add(Instant.ofEpochMilli(item.modified) + "  " + path);
          break;
        case 4:
          if (item.size == 0) out.add(path);
          break;
        case 5:
          int dot = n.lastIndexOf('.');
          map.merge(dot < 0 ? "(no extension)" : lower.substring(dot + 1), item.size, Long::sum);
          break;
        case 6:
          map.merge(n, 1L, Long::sum);
          break;
        case 7:
          if (lower.matches(
              "package\\.json|cargo\\.toml|go\\.mod|pom\\.xml|makefile|cmakelists\\.txt|build\\.gradle(\\.kts)?|pyproject\\.toml|gemfile"))
            out.add(path);
          break;
        case 8:
          if (lower.matches("(licen[sc]e|copying|notice)([._-].*)?")) out.add(path);
          break;
        case 9:
          if (lower.startsWith("test_")
              || lower.matches(
                  ".*(test\\.java|test\\.kt|_test\\.go|_test\\.py|\\.(test|spec)\\.[jt]sx?)")
              || path.matches("(^|.*/)(tests?|__tests__)/.*")) out.add(path);
          break;
      }
    }
    if (id == 6) map.values().removeIf(v -> v < 2);
    String result =
        id == 0
            ? items.size() + " files\n" + dirs[0] + " folders\n" + bytes + " bytes"
            : (id == 5 || id == 6) ? counts(map) : rows(out);
    return visited[0] > 8000 ? result + "\nPartial inventory: traversal limit reached." : result;
  }
}
