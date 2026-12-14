package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class FilePanel {
  final Workbench a;
  Path dir = Paths.get(Linux.HOME), exportFile, importDir;
  final Set<Path> selected = new LinkedHashSet<>();
  final List<Path> clipboard = new ArrayList<>(),
      entries = new ArrayList<>(),
      filtered = new ArrayList<>();
  boolean cut;
  String query = "";
  int generation;
  Map<Path,String> metadata = new HashMap<>();
  ListView list;
  BaseAdapter adapter;
  LinearLayout actions;

  FilePanel(Workbench a) {
    this.a = a;
  }

  void show() {
    LinearLayout crumb = a.horizontal(a.body);
    a.action(crumb, "⌂  Home", () -> enter(a.home));
    Path current = a.home;
    for (Path part : a.home.relativize(dir)) {
      if (part.toString().isEmpty()) continue;
      current = current.resolve(part);
      final Path target = current;
      a.action(crumb, "› " + part, () -> enter(target));
    }
    EditText search = new EditText(a);
    search.setSingleLine(true);
    search.setHint(UiLanguage.text("Search this folder"));
    search.setText(query);
    search.setTextSize(15);
    a.pad(search, 14, 3);
    search.setBackground(a.shape(Workbench.SURFACE,Workbench.LINE,9));
    search.setCompoundDrawables(new WorkspaceIcon("search",Workbench.MUTED,a.dp(16)),null,null,null);
    search.setCompoundDrawablePadding(a.dp(7));
    LinearLayout.LayoutParams field=new LinearLayout.LayoutParams(-1,a.dp(42));
    field.setMargins(a.dp(10),a.dp(3),a.dp(10),a.dp(6));
    a.body.addView(search,field);
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int st, int c, int af) {}

          public void afterTextChanged(Editable s) {}

          public void onTextChanged(CharSequence s, int st, int before, int count) {
            query = s.toString();
            filter();
          }
        });
    actions = a.horizontal(a.body);
    bar();
    a.line(a.body);
    list = new ListView(a);
    a.pad(list,10,7);
    list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
    list.setDividerHeight(a.dp(5));
    list.setFastScrollEnabled(true);
    a.weight(a.body, list);
    adapter =
        new BaseAdapter() {
          public int getCount() {
            return filtered.size();
          }

          public Path getItem(int i) {
            return filtered.get(i);
          }

          public long getItemId(int i) {
            return i;
          }

          public View getView(int i, View old, ViewGroup parent) {
            Path p = getItem(i);
            boolean folder = Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS);
            LinearLayout row = old instanceof LinearLayout ? (LinearLayout) old : a.box(false);
            row.removeAllViews();
            a.pad(row, 15, 5);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon=new ImageView(a);
            icon.setImageDrawable(new WorkspaceIcon(folder?"folder":"file",folder?0xff9fc6f6:0xffeca078,a.dp(24)));
            row.addView(icon,a.dp(32),a.dp(34));
            LinearLayout copy=a.box(true);
            a.pad(copy,9,2);
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            TextView name=a.label(p.getFileName().toString(),15,Workbench.TEXT,false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(name);
            copy.addView(a.label(metadata.getOrDefault(p,folder?"Folder":"File"),12,Workbench.MUTED,false));
            row.addView(a.label(selected.contains(p)?"✓":folder?"›":"⋯",18,Workbench.MUTED,true));
            row.setMinimumHeight(a.dp(51));
            row.setBackground(a.shape(selected.contains(p)?0xff303d55:Workbench.SURFACE,Workbench.LINE,9));
            return row;
          }
        };
    list.setAdapter(adapter);
    list.setOnItemClickListener(
        (p, v, i, id) -> {
          Path path = filtered.get(i);
          if (!selected.isEmpty()) select(path);
          else open(path);
        });
    list.setOnItemLongClickListener(
        (p, v, i, id) -> {
          select(filtered.get(i));
          return true;
        });
    TextView empty = a.label(UiLanguage.text("No matching files"), 14, Workbench.MUTED, false);
    empty.setGravity(Gravity.CENTER);
    a.body.addView(empty, -1, a.dp(48));
    list.setEmptyView(empty);
    load();
  }

  void load() {
    int ticket = ++generation;
    final Path at = dir;
    Map<Path,String> info = new HashMap<>();
    final boolean hidden = a.prefs.getBoolean("hidden", false);
    a.work(
        () -> {
          Workspace.checked(a.home, at);
          List<Path> result = new ArrayList<>();
          try (DirectoryStream<Path> stream = Files.newDirectoryStream(at)) {
            for (Path p : stream)
              if (hidden || !p.getFileName().toString().startsWith(".")) result.add(p);
          }
          for (Path file:result) {
            try {
              java.nio.file.attribute.BasicFileAttributes attr=Files.readAttributes(file,java.nio.file.attribute.BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
              String kind=attr.isDirectory()?"Folder":android.text.format.Formatter.formatShortFileSize(a,attr.size());
              CharSequence modified=android.text.format.DateUtils.getRelativeTimeSpanString(attr.lastModifiedTime().toMillis(),System.currentTimeMillis(),60000);
              info.put(file,kind+" · "+modified);
            } catch (IOException vanished) { /* The next listing will reflect removals. */ }
          }
          result.sort(
              Comparator.comparing((Path p) -> !Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS))
                  .thenComparing(p -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
          return result;
        },
        paths -> {
          if (ticket != generation || a.page != 1) return;
          metadata=info;
          entries.clear();
          entries.addAll(paths);
          selected.retainAll(paths);
          filter();
          bar();
        });
  }

  void filter() {
    filtered.clear();
    for (Path p : entries)
      if (p.getFileName()
          .toString()
          .toLowerCase(Locale.ROOT)
          .contains(query.toLowerCase(Locale.ROOT))) filtered.add(p);
    if (adapter != null) adapter.notifyDataSetChanged();
  }

  void select(Path p) {
    if (!selected.remove(p)) selected.add(p);
    adapter.notifyDataSetChanged();
    bar();
  }

  void bar() {
    actions.removeAllViews();
    if (!selected.isEmpty()) {
      a.action(
          actions,
          "× " + selected.size(),
          () -> {
            selected.clear();
            filter();
            bar();
          });
      a.action(actions, "Copy", () -> buffer(false));
      a.action(actions, "Create ZIP", this::archive);
      a.action(actions, "Cut", () -> buffer(true));
      if (selected.size() == 1) a.action(actions, "Rename", this::rename);
      a.action(actions, "Delete", this::delete);
      a.action(
          actions,
          "Select all",
          () -> {
            selected.addAll(filtered);
            filter();
            bar();
          });
    } else {
      a.action(actions, "＋ New", this::create);
      a.action(actions, "Device storage", () -> new DeviceFiles(a).open());
      if (!dir.equals(a.home))
        a.action(actions, "Start local web here", () -> a.tools.hostDialog(a.home.relativize(dir).toString()));
      a.action(actions, "APK Studio", () -> {
        if (dir.startsWith(a.studio.root) && !dir.equals(a.studio.root)) {
          String project = a.studio.root.relativize(dir).getName(0).toString();
          if (Files.isRegularFile(a.studio.root.resolve(project).resolve("input.apk"))) {
            a.studio.select(project);
            return;
          }
        }
        a.studio.show();
      });
      a.action(actions, "Inspect folder", () -> new LabPanel(a).groups(dir, true));
      a.action(actions, "AI here", () -> a.ai.choose(dir));
      if (!clipboard.isEmpty()) a.action(actions, "Paste (" + clipboard.size() + ")", this::paste);
      a.action(
          actions,
          "Import",
          () -> {
            importDir = dir;
            Intent i =
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            a.startActivityForResult(i, 71);
          });
      a.action(actions, "Terminal here", () -> a.addShell(dir));
      a.action(
          actions,
          a.prefs.getBoolean("hidden", false) ? "Hide dotfiles" : "Show dotfiles",
          () -> {
            a.prefs.edit().putBoolean("hidden", !a.prefs.getBoolean("hidden", false)).apply();
            bar();
            load();
          });
      a.action(actions, "Refresh", this::load);
    }
  }

  boolean back() {
    if (!selected.isEmpty()) {
      selected.clear();
      filter();
      bar();
      return true;
    }
    if (!dir.equals(a.home)) {
      enter(dir.getParent());
      return true;
    }
    return false;
  }

  void enter(Path path) {
    try {
      Workspace.checked(a.home, path);
    } catch (Exception e) {
      a.error(e.getMessage());
      return;
    }
    dir = path;
    query = "";
    selected.clear();
    entries.clear();
    filtered.clear();
    a.go(1);
  }

  void buffer(boolean move) {
    clipboard.clear();
    clipboard.addAll(selected);
    cut = move;
    selected.clear();
    filter();
    bar();
    a.toast(UiLanguage.text("Choose a destination folder and tap Paste"));
  }

  void paste() {
    final Path destination = dir;
    final List<Path> items = new ArrayList<>(clipboard);
    final boolean move = cut;
    a.work(
        () -> {
          List<Path> done = new ArrayList<>();
          String error = null;
          for (Path p : items) {
            try {
              Path to = destination.resolve(p.getFileName());
              Workspace.checked(a.home, p);
              Workspace.checked(a.home, to);
              Workspace.transfer(p, to, move);
              done.add(p);
            } catch (IOException ex) {
              error = ex.getMessage();
              break;
            }
          }
          return new Transfer(done, error);
        },
        r -> {
          if (move) clipboard.removeAll(r.done);
          if (r.error != null) a.error(r.error);
          else a.toast(r.done.size() + " item(s) pasted");
          if (a.page == 1) {
            bar();
            load();
          }
        });
  }

  static final class Transfer {
    final List<Path> done;
    final String error;

    Transfer(List<Path> d, String e) {
      done = d;
      error = e;
    }
  }

  void delete() {
    final List<Path> items = new ArrayList<>(selected);
    a.confirm(
        UiLanguage.text("Delete ") + items.size() + " item(s)?",
        "Selected files and folder contents will be permanently removed.",
        () ->
            a.work(
                () -> {
                  for (Path p : items) {
                    Workspace.checked(a.home, p.getParent());
                    Workspace.remove(p);
                  }
                  return true;
                },
                ok -> {
                  selected.clear();
                  if (a.page == 1) {
                    bar();
                    load();
                  }
                }));
  }

  void rename() {
    Path p = selected.iterator().next();
    a.input(
        UiLanguage.text("Rename"),
        p.getFileName().toString(),
        name ->
            a.work(
                () -> {
                  Workspace.checked(a.home, p.getParent());
                  Path target = Workspace.child(p.getParent(), name);
                  Files.move(p, target);
                  return true;
                },
                ok -> {
                  selected.clear();
                  if (a.page == 1) {
                    bar();
                    load();
                  }
                }));
  }

  void create() {
    Path parent = dir;
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Create in ") + display(dir))
        .setItems(
            UiLanguage.choices(new String[] {"Text file", "Folder"}),
            (d, i) ->
                a.input(
                    i == 0 ? "File name" : "Folder name",
                    i == 0 ? "main.sh" : "project",
                    name ->
                        a.work(
                            () -> {
                              Workspace.checked(a.home, parent);
                              Path path = Workspace.child(parent, name);
                              return i == 0 ? Files.createFile(path) : Files.createDirectory(path);
                            },
                            p -> {
                              if (a.page == 1) load();
                              if (i == 0) edit(p);
                            })))
        .show();
  }

  String display(Path p) {
    String rel = a.home.relativize(p).toString();
    return rel.isEmpty() ? "~" : "~/" + rel;
  }

  void open(Path p) {
    try {
      Workspace.checked(a.home, p);
    } catch (Exception e) {
      a.error(e.getMessage());
      return;
    }
    if (Files.isDirectory(p)) {
      enter(p);
      return;
    }
    List<String> options =
        new ArrayList<>(
            Arrays.asList(
                "Edit text", "Export a copy", "Share file", "AI edit this file", "Inspect file"));
    String lower = p.getFileName().toString().toLowerCase(Locale.ROOT);
    if (lower.endsWith(".zip")) options.add("Extract ZIP into folder");
    if (lower.endsWith(".apk")) options.add("Decode or sign in APK Studio");
    String runner = runner(p);
    if (runner != null) options.add("Run with " + runner);
    if (a.studio.editableProjectFile(p)) options.add("Replace file from device");
    new AlertDialog.Builder(a)
        .setTitle(p.getFileName().toString())
        .setItems(
            UiLanguage.choices(options.toArray(new String[0])),
            (d, i) -> {
              if (i == 0) edit(p);
              else if (i == 1) {
                exportCopy(p);
              } else if (i == 2) share(p);
              else if (i == 3) a.ai.choose(p);
              else if (i == 4) new LabPanel(a).groups(p, true);
              else if (options.get(i).equals("Extract ZIP into folder")) extract(p);
              else if (options.get(i).equals("Decode or sign in APK Studio"))
                a.studio.result(85, ShareFile.uri(a.home.relativize(p).toString()));
              else if (options.get(i).equals("Replace file from device"))
                a.studio.chooseReplacement(p);
              else
                a.confirm(
                    UiLanguage.text("Run this script?"),
                    display(p) + " will run with " + runner + " and can modify your workspace.",
                    () -> a.tools.execute(runner, p.getParent(), p.toString()));
            })
        .show();
  }

  void archive() {
    Path parent = dir;
    List<Path> sources = new ArrayList<>(selected);
    a.input(UiLanguage.text("New ZIP archive"), "archive.zip", name -> a.work(() -> {
      if (name.trim().isEmpty()) throw new IOException("Enter an archive name");
      Path target = Workspace.child(parent, name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip");
      ZipFiles.create(a.home, sources, target);
      return target;
    }, target -> {
      a.toast(UiLanguage.text("Created ") + target.getFileName());
      if (a.page == 1 && dir.equals(parent)) { selected.clear(); load(); }
    }));
  }

  void extract(Path zip) {
    String name = zip.getFileName().toString();
    a.input(UiLanguage.text("Extract into new folder"), name.length() > 4 ? name.substring(0, name.length()-4) : "extracted",
        folder -> a.work(() -> {
          Path target = Workspace.child(zip.getParent(), folder);
          ZipFiles.extract(a.home, zip, target);
          return target;
        }, target -> { if (a.page == 1 && dir.equals(zip.getParent())) enter(target); }));
  }

  void exportCopy(Path p) {
    exportFile = p;
    a.startActivityForResult(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(ShareFile.mime(p))
            .putExtra(Intent.EXTRA_TITLE, p.getFileName().toString()),
        72);
  }

  String runner(Path p) {
    String name = p.getFileName().toString();
    if (name.endsWith(".sh")) return "bash";
    if (name.endsWith(".py")) return "python";
    if (name.endsWith(".js") || name.endsWith(".mjs")) return "node";
    if (name.endsWith(".rb")) return "ruby";
    if (name.endsWith(".php")) return "php";
    return null;
  }

  void share(Path path) {
    Uri uri = ShareFile.uri(a.home.relativize(path).toString());
    Intent share =
        new Intent(Intent.ACTION_SEND)
            .setType(ShareFile.mime(path))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    share.setClipData(ClipData.newRawUri("File", uri));
    a.startActivity(Intent.createChooser(share, "Share file"));
  }

  void edit(Path p) {
    a.work(
        () -> {
          Workspace.checked(a.home, p);
          return Workspace.readText(p);
        },
        original -> {
          EditText text = new EditText(a);
          text.setTypeface(Typeface.MONOSPACE);
          text.setTextSize(14);
          text.setGravity(Gravity.TOP);
          text.setSingleLine(false);
          text.setInputType(
              android.text.InputType.TYPE_CLASS_TEXT
                  | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                  | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
          text.setTypeface(Typeface.MONOSPACE);
          text.setText(original);
          text.setHorizontallyScrolling(true);
          AlertDialog dlg =
              new AlertDialog.Builder(a)
                  .setTitle(p.getFileName().toString())
                  .setView(text)
                  .setNegativeButton(UiLanguage.text("Cancel"), null)
                  .setPositiveButton(UiLanguage.text("Save"), null)
                  .create();
          dlg.setCanceledOnTouchOutside(false);
          dlg.setOnShowListener(
              ignored -> {
                dlg.getWindow().setLayout(-1, -1);
                Runnable cancel =
                    () -> {
                      if (text.getText().toString().equals(original)) dlg.dismiss();
                      else
                        a.confirm(
                            UiLanguage.text("Discard edits?"),
                            "Your changes to this file will be lost.",
                            dlg::dismiss);
                    };
                dlg.getButton(-2).setOnClickListener(v -> cancel.run());
                dlg.setOnKeyListener(
                    (d, k, e) -> {
                      if (k != KeyEvent.KEYCODE_BACK) return false;
                      if (e.getAction() == KeyEvent.ACTION_UP) cancel.run();
                      return true;
                    });
                dlg.getButton(-1)
                    .setOnClickListener(
                        v -> {
                          String value = text.getText().toString();
                          a.work(
                              () -> {
                                Workspace.checked(a.home, p);
                                Workspace.save(p, value, original);
                                return true;
                              },
                              ok -> {
                                dlg.dismiss();
                                a.toast(UiLanguage.text("Saved"));
                                if (a.page == 1) load();
                              });
                        });
              });
          dlg.show();
        });
  }

  void result(int request, Uri uri) {
    if (request == 74) { new DeviceFiles(a).attach(uri); return; }
    if (request == 72 && exportFile != null) {
      Path file = exportFile;
      exportFile = null;
      a.work(
          () -> {
            Workspace.checked(a.home, file);
            try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null) throw new IOException("Cannot open destination");
              Files.copy(file, out);
            }
            return true;
          },
          ok -> {
            a.toast(UiLanguage.text("Exported"));
            Path project = a.studio.current();
            if (project != null && file.getParent().equals(project.resolve("outputs"))
                && file.toString().endsWith(".apk")) a.ads.finishedExport();
          });
      return;
    }
    if (request != 71 || importDir == null) return;
    Path parent = importDir;
    importDir = null;
    a.work(
        () -> {
          Workspace.checked(a.home, parent);
          String name = null;
          try (Cursor c =
              a.getContentResolver()
                  .query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
          }
          Path dest = Workspace.child(parent, name == null ? "imported-file" : name);
          Path tmp = Files.createTempFile(parent, ".doge-import-", null);
          try (InputStream in = a.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot read selected file");
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, dest);
          } finally {
            Files.deleteIfExists(tmp);
          }
          return true;
        },
        ok -> {
          a.toast(UiLanguage.text("Imported"));
          if (a.page == 1) load();
        });
  }
}
