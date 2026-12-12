package dev.dogeshell;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;

final class ZipFiles {
  static void create(Path home, List<Path> sources, Path target) throws IOException {
    Workspace.checked(home, target);
    if (Files.exists(target)) throw new IOException("Choose a new archive name");
    Path tmp = Files.createTempFile(target.getParent(), ".archive-", ".tmp");
    try {
      try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
        for (Path source : sources) {
          Workspace.checked(home, source);
          if (tmp.startsWith(source)) throw new IOException("Archive cannot contain itself");
          Files.walkFileTree(source, new SimpleFileVisitor<Path>() {
            String name(Path path) { return source.getParent().relativize(path).toString(); }
            public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) throws IOException {
              out.putNextEntry(new ZipEntry(name(path) + "/")); out.closeEntry();
              return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
              if (!attrs.isRegularFile()) throw new IOException("Only regular files and folders can be archived");
              out.putNextEntry(new ZipEntry(name(path))); Files.copy(path, out); out.closeEntry();
              return FileVisitResult.CONTINUE;
            }
          });
        }
      }
      Files.move(tmp, target);
    } finally { Files.deleteIfExists(tmp); }
  }

  static void extract(Path home, Path archive, Path target) throws IOException {
    Workspace.checked(home, archive);
    Workspace.checked(home, target);
    if (Files.exists(target)) throw new IOException("Choose a new output folder");
    Path stage = Files.createTempDirectory(target.getParent(), ".extract-");
    try (ZipFile zip = new ZipFile(archive.toFile())) {
      byte[] block = new byte[65536]; long total = 0; int count = 0;
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry e = entries.nextElement(); String name = e.getName();
        if (++count > 50000 || name.contains("\\") || Arrays.asList(name.split("/")).contains(".."))
          throw new IOException("Unsupported archive entry");
        Path path = Workspace.below(stage, name);
        if (path.equals(stage)) throw new IOException("Invalid archive path");
        if (e.isDirectory()) { Files.createDirectories(path); continue; }
        Files.createDirectories(path.getParent());
        CRC32 crc = new CRC32();
        try (InputStream in = zip.getInputStream(e); OutputStream out = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
          int n;
          while ((n=in.read(block))!=-1) {
            if ((total+=n)>1024L*1024*1024) throw new IOException("Expanded data exceeds 1 GiB");
            crc.update(block,0,n); out.write(block,0,n);
          }
        }
        if (crc.getValue()!=e.getCrc()) throw new IOException("Archive checksum mismatch");
      }
      Files.move(stage,target);
    } finally { Workspace.remove(stage); }
  }
}
