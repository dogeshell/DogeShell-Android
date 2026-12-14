package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.*;

final class ApkStudio {
  final Workbench a;
  final Path root;

  ApkStudio(Workbench activity) {
    a = activity;
    root = a.home.resolve("APKStudio");
  }

  Path current() {
    String id = a.prefs.getString("studioId", "");
    if (!id.matches("[a-zA-Z0-9_-]{1,80}")) return null;
    Path p = root.resolve(id);
    return Files.isRegularFile(p.resolve("input.apk")) ? p : null;
  }

  void show() {
    Path p = current();
    boolean ready = p != null && Files.isRegularFile(p.resolve("decoded/apktool.yml"));
    android.widget.ScrollView scroll = new android.widget.ScrollView(a);
    android.widget.LinearLayout list = a.box(true);
    a.pad(list, 16, 12);
    list.setBackgroundColor(Workbench.BG);
    scroll.addView(list);
    AlertDialog dialog = new AlertDialog.Builder(a).setTitle(UiLanguage.text("APK Studio"))
        .setView(scroll).setNegativeButton(UiLanguage.text("Close"), null).create();
    a.title(list, p == null ? "Start a project" : p.getFileName().toString(),
        p == null ? "Import your standalone APK to begin." : ready
            ? "Decoded project ready to edit and rebuild." : "APK imported. Decode it to edit its files.");
    group(list, "1 · Set up");
    action(list, dialog, "Import APK", "Choose a standalone APK from your device.", () -> pick("*/*", 85));
    action(list, dialog, "Open previous project", "Continue working on an imported APK.", this::projects);
    action(list, dialog, "Install or repair tools", "Prepare Apktool, AAPT2, zipalign and signing tools.", this::install);
    if (p != null) {
      group(list, "2 · Decode and edit");
      action(list, dialog, "Decode APK", "Choose a full project with smali or resources only.", () -> {
        if (tools("apktool")) new AlertDialog.Builder(a).setTitle(UiLanguage.text("Decode mode"))
            .setItems(UiLanguage.choices(new String[]{"Full project (resources + smali)", "Resources only (preserve original DEX)"}),
                (d, i) -> job(p, "decode", i == 0 ? "full" : "resources")).show();
      });
      if (ready) {
        Path tree = p.resolve("decoded");
        action(list, dialog, "Edit project files", "Browse XML, smali and assets.", () -> a.files.enter(tree));
        Path manifest = tree.resolve("AndroidManifest.xml");
        if (Files.isRegularFile(manifest))
          action(list, dialog, "Edit AndroidManifest.xml", "Open the decoded manifest in the text editor.", () -> a.files.edit(manifest));
        for (String dir : new String[]{"res", "assets", "smali"}) {
          Path sub = tree.resolve(dir);
          if (Files.isDirectory(sub))
            action(list, dialog, "Browse " + dir, "Open the decoded " + dir + " folder.", () -> a.files.enter(sub));
        }
        action(list, dialog, "Change app name", "Set the launcher label for the next build.", () ->
            a.input(UiLanguage.text("New app name"), "", name -> a.work(() -> {
              ApkResources.edit(tree, name, null);
              return true;
            }, ok -> a.toast(UiLanguage.text("App label changed. Rebuild to apply.")))));
        action(list, dialog, "Replace launcher icon", "Choose a new image from this device.", () -> {
          a.prefs.edit().putString("studioIconId", p.getFileName().toString()).apply();
          pick("image/*", 86);
        });
      }
      group(list, "3 · Build and test");
      if (ready)
        action(list, dialog, "Build edited project and sign", "Compile your edits and verify a signed test APK.", () -> {
          if (tools("apktool", "aapt2", "apksigner", "zipalign", "keytool")) sign(p, "build");
        });
      action(list, dialog, "Sign original APK", "Sign the imported APK without applying edits.", () -> {
        if (tools("apksigner", "zipalign", "keytool")) sign(p, "sign");
      });
      action(list, dialog, "Install or export a signed APK", "Choose a verified output, newest first.", () -> outputs(p));
    }
    group(list, "Help");
    action(list, dialog, "Quick guide", "Learn which buttons to use for your first edit.", () ->
        new AlertDialog.Builder(a).setTitle(UiLanguage.text("Your first APK edit"))
            .setMessage(UiLanguage.text("1. Install tools and import an APK you own.\n\n2. Decode the full project. Use Change app name for a simple first edit.\n\n3. Build edited project and sign. Reuse the project test key for later updates.\n\n4. Install or export the newest rebuilt APK. Android checks the signing key before installing an update."))
            .setPositiveButton(UiLanguage.text("Back to Studio"), (d, i) -> show()).show());
    dialog.show();
  }

  void group(android.widget.LinearLayout list, String text) {
    android.widget.TextView heading = a.label(UiLanguage.text(text), 15, a.accent, true);
    heading.setPadding(0, a.dp(18), 0, a.dp(2));
    list.addView(heading);
  }

  void action(android.widget.LinearLayout list, AlertDialog dialog, String text, String detail, Runnable run) {
    a.card(list, text, detail, () -> { dialog.dismiss(); run.run(); });
  }

  void pick(String type, int code) {
    a.startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type),
        code);
  }

  boolean decoded(Path p) {
    if (Files.isRegularFile(p.resolve("decoded/apktool.yml"))) return true;
    a.toast(UiLanguage.text("Decode the APK first"));
    return false;
  }

  boolean tools(String... names) {
    for (String n : names)
      if (!a.tools.installed(n)) {
        install();
        return false;
      }
    return true;
  }

  void install() {
    a.confirm(
        UiLanguage.text("Install or repair APK Studio tools?"),
        "Update the native C++ runtime, AAPT tools, Apktool, OpenJDK and apksigner using verified"
            + " package indexes.",
        () ->
            a.tools.packages(
                "APK tools",
                "install",
                "--no-remove",
                "libc++",
                "apktool",
                "apksigner",
                "aapt",
                "aapt2",
                "openjdk-21"));
  }

  void sign(Path p, String mode) {
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Test signing key"))
        .setItems(
            UiLanguage.choices(new String[] {
              "Project test key (reusable for updates)", "New random test key for this build"
            }),
            (d, i) -> job(p, mode, i == 1 ? "fresh" : "reuse"))
        .show();
  }

  void job(Path p, String action, String variant) {
    try {
      Workspace.checked(a.home, p);
    } catch (IOException e) {
      a.error(e.getMessage());
      return;
    }
    a.run(
        "APK " + action,
        p,
        Linux.BASH,
        new File(a.getFilesDir(), "apk-studio.sh").toString(),
        action,
        p.toString(),
        new File(a.getFilesDir(), "studio-keys/" + p.getFileName()).toString(),
        variant);
  }

  void outputs(Path project) {
    Path dir = project.resolve("outputs");
    a.work(
        () -> {
          Workspace.checked(a.home, dir);
          List<Path> apks = new ArrayList<>();
          if (Files.isDirectory(dir))
            try (java.nio.file.DirectoryStream<Path> stream =
                Files.newDirectoryStream(dir, "*.apk")) {
              for (Path f : stream)
                if (Files.isRegularFile(f, java.nio.file.LinkOption.NOFOLLOW_LINKS)) apks.add(f);
            }
          apks.sort((x, y) -> Long.compare(y.toFile().lastModified(), x.toFile().lastModified()));
          return apks;
        },
        apks -> {
          if (apks.isEmpty()) {
            a.toast(UiLanguage.text("Build the edited project first"));
            return;
          }
          String[] names = new String[apks.size()];
          for (int i = 0; i < names.length; i++) names[i] = apks.get(i).getFileName().toString();
          new AlertDialog.Builder(a)
              .setTitle(UiLanguage.text("Signed APKs · newest first"))
              .setItems(
                  names,
                  (d, i) -> {
                    Path apk = apks.get(i);
                    new AlertDialog.Builder(a)
                        .setTitle(names[i])
                        .setItems(
                            UiLanguage.choices(new String[] {
                              "Install on this device", "Export a copy", "Open outputs folder"
                            }),
                            (dialog, k) -> {
                              if (k == 0) installOutput(apk);
                              else if (k == 1) a.files.exportCopy(apk);
                              else a.files.enter(dir);
                            })
                        .show();
                  })
              .show();
        });
  }

  void installOutput(Path apk) {
    try {
      Workspace.checked(a.home, apk);
      if (!a.getPackageManager().canRequestPackageInstalls()) {
        a.confirm(
            UiLanguage.text("Allow installation from DogeShell?"),
            "Open Android settings to allow this source, then return and tap Install again.",
            () -> {
              try {
                a.startActivity(
                    new Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
              } catch (ActivityNotFoundException e) {
                a.error(UiLanguage.text("Open Android Settings → Install unknown apps → DogeShell."));
              }
            });
        return;
      }
      Uri uri = ShareFile.uri(a.home.relativize(apk).toString());
      Intent intent =
          new Intent(Intent.ACTION_VIEW)
              .setDataAndType(uri, "application/vnd.android.package-archive")
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      intent.setClipData(ClipData.newRawUri("Signed APK", uri));
      a.startActivity(intent);
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void projects() {
    a.work(
        () -> {
          List<String> ids = new ArrayList<>();
          if (Files.isDirectory(root))
            try (java.nio.file.DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
              for (Path p : stream)
                if (Files.isRegularFile(p.resolve("input.apk")))
                  ids.add(p.getFileName().toString());
            }
          Collections.sort(ids);
          return ids;
        },
        ids -> {
          if (ids.isEmpty()) {
            a.toast(UiLanguage.text("No APK Studio projects yet"));
            return;
          }
          new AlertDialog.Builder(a)
              .setTitle(UiLanguage.text("APK projects"))
              .setItems(ids.toArray(new String[0]), (d, i) -> select(ids.get(i)))
              .show();
        });
  }

  void select(String id) {
    a.prefs.edit().putString("studioId", id).apply();
    show();
  }

  boolean editableProjectFile(Path target) {
    Path p = current();
    return p != null && target.startsWith(p.resolve("decoded"));
  }

  void chooseReplacement(Path target) {
    a.prefs.edit().putString("studioReplace", a.home.relativize(target).toString()).apply();
    pick("*/*", 87);
  }

  void replaceFromPicker(Uri uri) {
    String rel = a.prefs.getString("studioReplace", "");
    a.prefs.edit().remove("studioReplace").apply();
    try {
      Path target = Workspace.below(a.home, rel);
      Workspace.checked(a.home, target);
      if (!editableProjectFile(target) || !Files.isRegularFile(target))
        throw new IOException("Select a decoded file again.");
      long size = Files.size(target);
      java.nio.file.attribute.FileTime modified = Files.getLastModifiedTime(target);
      a.confirm(
          UiLanguage.text("Replace this decoded file?"),
          a.files.display(target),
          () ->
              a.work(
                  () -> {
                    Workspace.checked(a.home, target);
                    Path tmp = Files.createTempFile(target.getParent(), ".doge-replace-", null);
                    try {
                      try (InputStream in = a.getContentResolver().openInputStream(uri);
                          OutputStream out = Files.newOutputStream(tmp)) {
                        if (in == null) throw new IOException("Cannot read the selected file.");
                        byte[] block = new byte[65536];
                        long total = 0;
                        int n;
                        while ((n = in.read(block)) != -1) {
                          if ((total += n) > 512L * 1024 * 1024)
                            throw new IOException("Replacement exceeds 512 MiB.");
                          out.write(block, 0, n);
                        }
                      }
                      Workspace.checked(a.home, target);
                      if (Files.size(target) != size
                          || !Files.getLastModifiedTime(target).equals(modified))
                        throw new IOException("The project file changed. Choose it again.");
                      Files.move(
                          tmp,
                          target,
                          java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                          java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                    } finally {
                      Files.deleteIfExists(tmp);
                    }
                    return true;
                  },
                  ok -> {
                    a.toast(UiLanguage.text("Replaced. Build the edited project to apply."));
                    if (a.page == 1) a.files.load();
                  }));
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void result(int request, Uri uri) {
    if (request == 87) {
      replaceFromPicker(uri);
      return;
    }
    if (request == 86) {
      String id = a.prefs.getString("studioIconId", "");
      if (!id.matches("[A-Za-z0-9_-]{1,80}")) return;
      Path decoded = root.resolve(id).resolve("decoded");
      a.work(
          () -> {
            Workspace.checked(a.home, decoded);
            byte[] data;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
              data = Streams.read(in, 12 * 1024 * 1024);
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth < 1 || o.outHeight < 1)
              throw new IOException("Select a PNG, JPEG or WebP image");
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1024) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap src = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (src == null) throw new IOException("Image decoding failed");
            Bitmap icon = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
            float ratio = 512f / Math.max(src.getWidth(), src.getHeight());
            float w = src.getWidth() * ratio, h = src.getHeight() * ratio;
            new Canvas(icon)
                .drawBitmap(
                    src,
                    null,
                    new RectF((512 - w) / 2, (512 - h) / 2, (512 + w) / 2, (512 + h) / 2),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            icon.compress(Bitmap.CompressFormat.PNG, 100, bytes);
            src.recycle();
            icon.recycle();
            ApkResources.edit(decoded, null, bytes.toByteArray());
            return true;
          },
          ok -> a.toast(UiLanguage.text("Launcher icon changed. Rebuild to apply.")));
      return;
    }
    a.input(
        UiLanguage.text("Project name"),
        "test-app",
        name -> {
          if (!name.matches("[a-zA-Z0-9_-]{1,48}")) {
            a.error(UiLanguage.text("Use 1–48 letters, digits, dashes or underscores"));
            return;
          }
          a.work(
              () -> {
                Workspace.checked(a.home, root);
                Files.createDirectories(root);
                Path p = Files.createTempDirectory(root, name + "-");
                try {
                  Path file = p.resolve("input.apk");
                  try (InputStream in = a.getContentResolver().openInputStream(uri);
                      OutputStream out = Files.newOutputStream(file)) {
                    if (in == null) throw new IOException("Cannot read APK");
                    byte[] block = new byte[65536];
                    int read;
                    long total = 0;
                    while ((read = in.read(block)) != -1) {
                      if ((total += read) > 512L * 1024 * 1024)
                        throw new IOException("APK exceeds 512 MiB");
                      out.write(block, 0, read);
                    }
                  }
                  try (ZipFile zip = new ZipFile(file.toFile())) {
                    if (zip.getEntry("AndroidManifest.xml") == null)
                      throw new IOException("Select one Android APK file");
                    Enumeration<? extends ZipEntry> entries = zip.entries();
                    long unpacked = 0;
                    int count = 0;
                    while (entries.hasMoreElements()) {
                      ZipEntry e = entries.nextElement();
                      String path = e.getName();
                      Workspace.below(p, path);
                      if (path.contains("\\")
                          || Arrays.asList(path.split("/")).contains("..")
                          || ++count > 100000
                          || e.getSize() < 0
                          || (unpacked += e.getSize()) > 1536L * 1024 * 1024)
                        throw new IOException("Unsupported APK archive");
                    }
                  }
                  return p.getFileName().toString();
                } catch (Exception e) {
                  Workspace.remove(p);
                  throw e;
                }
              },
              this::select);
        });
  }
}
