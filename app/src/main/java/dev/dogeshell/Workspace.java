package dev.dogeshell;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;

final class Workspace {
  static void verifyRuntimeStorage(Path appFiles, Path runtimeFiles) throws IOException {
    if (appFiles.equals(runtimeFiles)) return;
    // Android can expose a single private directory at two distinct mount paths.
    // Check what the runtime can actually read before touching the Linux installation.
    byte[] token = java.util.UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII);
    Path probe = Files.createTempFile(appFiles, ".doge-storage-", ".check");
    try {
      Files.write(probe, token);
      Path alias = runtimeFiles.resolve(probe.getFileName());
      boolean matches;
      try (DataInputStream in = new DataInputStream(Files.newInputStream(alias))) {
        byte[] observed = new byte[token.length];
        in.readFully(observed);
        matches = java.util.Arrays.equals(observed, token) && in.read() == -1;
      } catch (IOException failure) {
        throw unavailableStorage(appFiles, runtimeFiles, failure);
      }
      if (!matches) throw unavailableStorage(appFiles, runtimeFiles, null);
    } finally {
      Files.deleteIfExists(probe);
    }
  }

  private static IOException unavailableStorage(
      Path appFiles, Path runtimeFiles, IOException cause) {
    return new IOException(
        "The Linux runtime cannot access this installation’s private files. "
            + "If DogeShell is in Secure Folder or a work profile, use your main personal profile."
            + "\nApp storage: "
            + appFiles
            + "\nRequired runtime path: "
            + runtimeFiles,
        cause);
  }

  static Path below(Path root, String relative) throws IOException {
    Path normalized = root.resolve(relative).normalize();
    if (Paths.get(relative).isAbsolute() || !normalized.startsWith(root))
      throw new IOException("Path leaves workspace");
    return normalized;
  }

  static Path child(Path parent, String name) throws IOException {
    if (name.isEmpty()
        || name.equals(".")
        || name.equals("..")
        || name.contains("/")
        || name.indexOf('\0') >= 0) throw new IOException("Enter a single file or folder name");
    return below(parent, name);
  }

  static void checked(Path root, Path path) throws IOException {
    if (!path.normalize().startsWith(root)
        || !path.toFile()
            .getCanonicalFile()
            .toPath()
            .startsWith(root.toFile().getCanonicalFile().toPath()))
      throw new IOException("Outside the workspace");
    Path check = root;
    if (Files.isSymbolicLink(check)) throw new IOException("Workspace is a symbolic link");
    for (Path part : root.relativize(path)) {
      check = check.resolve(part);
      if (Files.isSymbolicLink(check)) throw new IOException("Open symbolic links in the terminal");
    }
  }

  static void remove(Path path) throws IOException {
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
    Files.walkFileTree(
        path,
        new SimpleFileVisitor<Path>() {
          @Override
          public FileVisitResult visitFile(Path p, BasicFileAttributes attrs) throws IOException {
            Files.delete(p);
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult postVisitDirectory(Path dir, IOException failure)
              throws IOException {
            if (failure != null) throw failure;
            Files.delete(dir);
            return FileVisitResult.CONTINUE;
          }
        });
  }

  static void transfer(Path source, Path dest, boolean move) throws IOException {
    if (dest.startsWith(source) || Files.exists(dest, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("Destination already exists or is inside the source");
    if (move) {
      Files.move(source, dest);
      return;
    }
    Path tmp = Files.createTempDirectory(dest.getParent(), ".doge-copy-");
    try {
      Path staged = tmp.resolve("item");
      Files.walkFileTree(
          source,
          new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs)
                throws IOException {
              Files.createDirectory(staged.resolve(source.relativize(d)));
              return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes attrs) throws IOException {
              if (!attrs.isRegularFile())
                throw new IOException("Copy supports regular files and folders");
              Files.copy(
                  f, staged.resolve(source.relativize(f)), StandardCopyOption.COPY_ATTRIBUTES);
              return FileVisitResult.CONTINUE;
            }
          });
      Files.move(staged, dest);
    } finally {
      remove(tmp);
    }
  }

  static String readText(Path path) throws IOException {
    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > 1048576)
      throw new IOException("The editor opens text files up to 1 MiB");
    byte[] data = Files.readAllBytes(path);
    for (byte b : data) if (b == 0) throw new IOException("This file contains binary data");
    return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
  }

  static void save(Path path, String text, String original) throws IOException {
    if (!readText(path).equals(original))
      throw new IOException("The file changed on disk. Reopen it before saving.");
    byte[] data = text.getBytes(StandardCharsets.UTF_8);
    if (data.length > 1048576) throw new IOException("Editor limit is 1 MiB");
    Path tmp = Files.createTempFile(path.getParent(), ".doge-edit-", null);
    try {
      Files.write(tmp, data);
      Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(path));
      Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }
}
