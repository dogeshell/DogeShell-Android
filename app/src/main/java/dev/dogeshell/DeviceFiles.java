package dev.dogeshell;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class DeviceFiles {
  final Workbench a;
  DeviceFiles(Workbench activity) { a = activity; }

  void pick() {
    a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                  Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), 74);
  }

  void open() {
    String saved = a.prefs.getString("deviceTree", "");
    if (saved.isEmpty()) pick();
    else root(Uri.parse(saved));
  }

  void attach(Uri tree) {
    try {
      a.getContentResolver().takePersistableUriPermission(tree,
          Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      a.prefs.edit().putString("deviceTree", tree.toString()).apply();
    } catch (SecurityException ignored) { /* The current picker grant can still be used. */ }
    root(tree);
  }

  void root(Uri tree) {
    browse(tree, DocumentsContract.getTreeDocumentId(tree), "Device folder", this::pick);
  }

  void browse(Uri tree, String id, String title, Runnable up) {
    Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
    Runnable refresh = () -> browse(tree, id, title, up);
    a.work(() -> {
      List<String[]> rows = new ArrayList<>();
      String[] columns = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE};
      try (Cursor c = a.getContentResolver().query(children, columns, null, null, null)) {
        if (c == null) throw new IOException("Folder unavailable");
        while (c.moveToNext()) rows.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
      } catch (SecurityException e) {
        a.runOnUiThread(() -> { a.prefs.edit().remove("deviceTree").apply(); pick(); });
        throw new IOException("Choose the device folder again");
      }
      rows.sort((x,y) -> {
        int folders = Boolean.compare(Document.MIME_TYPE_DIR.equals(y[2]), Document.MIME_TYPE_DIR.equals(x[2]));
        return folders == 0 ? x[1].compareToIgnoreCase(y[1]) : folders;
      });
      return rows;
    }, rows -> {
      String[] labels = new String[rows.size()];
      for (int i=0; i<labels.length; i++)
        labels[i] = (Document.MIME_TYPE_DIR.equals(rows.get(i)[2]) ? "📁 " : "") + rows.get(i)[1];
      new AlertDialog.Builder(a).setTitle(title).setItems(labels, (dialog,index) -> {
        String[] item = rows.get(index);
        if (Document.MIME_TYPE_DIR.equals(item[2])) browse(tree,item[0],item[1],refresh);
        else actions(DocumentsContract.buildDocumentUriUsingTree(tree,item[0]),item[1],item[2],refresh);
      }).setPositiveButton(UiLanguage.text("New folder"), (d,i) -> a.input(UiLanguage.text("Folder name"),"New folder",name ->
          a.work(() -> {
            if (name.trim().isEmpty()) throw new IOException("Enter a folder name");
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree,id);
            if (DocumentsContract.createDocument(a.getContentResolver(),parent,Document.MIME_TYPE_DIR,name)==null)
              throw new IOException("Folder was not created");
            return true;
          }, ok -> refresh.run())))
        .setNeutralButton(UiLanguage.text("Up / choose folder"),(d,i)->up.run()).setNegativeButton(UiLanguage.text("Close"),null).show();
    });
  }

  void actions(Uri uri, String name, String mime, Runnable refresh) {
    new AlertDialog.Builder(a).setTitle(name).setItems(UiLanguage.choices(new String[]{"Open with","Copy to workspace","Rename","Delete"}),
        (dialog,i)->{
          if (i==0) {
            Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { a.startActivity(Intent.createChooser(view,"Open file")); }
            catch (android.content.ActivityNotFoundException e) { a.error(UiLanguage.text("No app can open this file")); }
          } else if (i==1) { a.files.importDir=a.files.dir; a.files.result(71,uri); }
          else if (i==2) a.input(UiLanguage.text("Rename device file"),name,next->a.work(()->{
            if (next.trim().isEmpty() || DocumentsContract.renameDocument(a.getContentResolver(),uri,next)==null)
              throw new IOException("Rename failed");
            return true;
          },ok->refresh.run()));
          else a.confirm(UiLanguage.text("Delete device file?"),name,()->a.work(()->{
            if (!DocumentsContract.deleteDocument(a.getContentResolver(),uri)) throw new IOException("Delete failed");
            return true;
          },ok->refresh.run()));
        }).setNegativeButton(UiLanguage.text("Back"),(d,i)->refresh.run()).show();
  }
}
