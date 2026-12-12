package dev.dogeshell;

import java.io.*;

final class Streams {
  static byte[] read(InputStream in, int max) throws IOException {
    if (in == null) throw new IOException("Could not open input");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] block = new byte[8192];
    int count;
    while ((count = in.read(block)) != -1) {
      if (out.size() + count > max)
        throw new IOException("File or response exceeds the size limit");
      out.write(block, 0, count);
    }
    return out.toByteArray();
  }
}
