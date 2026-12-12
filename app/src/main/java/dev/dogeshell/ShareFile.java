package dev.dogeshell;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;

public final class ShareFile extends ContentProvider {
  static Uri uri(String relative) {
    return new Uri.Builder()
        .scheme("content")
        .authority("com.termux.doge.share")
        .appendPath("workspace")
        .appendPath(relative)
        .build();
  }

  public boolean onCreate() {
    return true;
  }

  Path path(Uri u) throws IOException {
    if (u.getPathSegments().size() != 2 || !"workspace".equals(u.getPathSegments().get(0)))
      throw new IOException("Unknown file");
    Path home = Paths.get(Linux.HOME);
    Path p = Workspace.below(home, u.getPathSegments().get(1));
    Workspace.checked(home, p);
    if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("Not a regular file");
    return p;
  }

  static String mime(Path p) {
    String n = p.toString();
    String type =
        MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(n.substring(n.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
    return type == null ? "application/octet-stream" : type;
  }

  public String getType(Uri u) {
    try {
      return mime(path(u));
    } catch (Exception e) {
      return null;
    }
  }

  public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
    try {
      return ParcelFileDescriptor.open(path(u).toFile(), ParcelFileDescriptor.MODE_READ_ONLY);
    } catch (IOException e) {
      throw new FileNotFoundException(e.toString());
    }
  }

  public Cursor query(Uri u, String[] cols, String s, String[] args, String sort) {
    if (cols == null) cols = new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
    MatrixCursor c = new MatrixCursor(cols);
    try {
      Path p = path(u);
      Object[] row = new Object[cols.length];
      for (int i = 0; i < cols.length; i++) {
        if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = p.getFileName().toString();
        if (OpenableColumns.SIZE.equals(cols[i])) row[i] = Files.size(p);
      }
      c.addRow(row);
    } catch (IOException ignored) {
    }
    return c;
  }

  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  public int update(Uri u, ContentValues v, String s, String[] args) {
    throw new UnsupportedOperationException();
  }

  public int delete(Uri u, String s, String[] args) {
    throw new UnsupportedOperationException();
  }
}
