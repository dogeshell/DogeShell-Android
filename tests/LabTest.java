package dev.dogeshell;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class LabTest {
  static void expect(boolean ok) throws Exception {
    if (!ok) throw new Exception("Unexpected tool output");
  }

  static Path put(Path home, String name, String s) throws Exception {
    Path p = home.resolve(name);
    Files.write(p, s.getBytes(StandardCharsets.UTF_8));
    return p;
  }

  public static void main(String[] args) throws Exception {
    Path h = Files.createTempDirectory("doge-lab");
    try {
      Path sample = put(h, "test_work.py", "TODO one\r\ntwo\n<<<<<<< conflict\n");
      put(h, "LICENSE", "one");
      put(h, "Makefile", "test");
      put(h, "empty", "");
      Files.createDirectory(h.resolve("src"));
      put(h, "src/LICENSE", "two");
      Path archive = h.resolve("sample.apk");
      try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(archive))) {
        z.setComment("sample");
        for (String s :
            new String[] {
              "classes.dex", "lib/arm64-v8a/libx.so", "assets/start", "res/layout/start.xml"
            }) {
          z.putNextEntry(new ZipEntry(s));
          z.write(65);
          z.closeEntry();
        }
      }
      String[] archiveExpected = {
        "4 files",
        "classes.dex",
        "1 B",
        "saved",
        "classes.dex",
        "arm64-v8a",
        "layout",
        "start",
        "No matches",
        "sample"
      };
      for (int i = 0; i < 10; i++)
        expect(DeveloperLab.run(h, archive, 0, i).contains(archiveExpected[i]));
      Path elf = h.resolve("elf");
      byte[] hdr = new byte[64];
      hdr[0] = 127;
      hdr[1] = 69;
      hdr[2] = 76;
      hdr[3] = 70;
      hdr[4] = 2;
      hdr[5] = 1;
      Files.write(elf, hdr);
      Path png = h.resolve("png");
      Files.write(
          png,
          new byte[] {
            (byte) 137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 0, 73, 69, 78, 68, 0, 0, 0, 0
          });
      String[] binaryExpected = {
        "ZIP", "75", "", "00000000", "TODO", "54", "bits per byte", "ELF64", "IEND", "Valid UTF-8"
      };
      for (int i = 0; i < 10; i++) {
        Path p = i == 0 ? archive : i == 7 ? elf : i == 8 ? png : sample;
        String r = DeveloperLab.run(h, p, 1, i);
        if (i == 1) expect(r.matches("[0-9a-f]{64}"));
        else if (i == 2) expect(r.matches("[0-9a-f]{8}"));
        else expect(r.contains(binaryExpected[i]));
      }
      for (int i = 0; i < 10; i++) expect(!DeveloperLab.run(h, sample, 2, i).isEmpty());
      String[] inputs = {
        "A", "QQ==", "A", "41", "a b", "a+b", "<&", "x=one", "0", "1970-01-01T00:00:00Z"
      };
      String[] outputs = {
        "QQ==", "A", "41", "A", "a+b", "a b", "&lt;&amp;", "x = one", "1970-01-01T00:00:00Z", "0"
      };
      for (int i = 0; i < 10; i++)
        expect(DeveloperLab.run(h, put(h, "data", inputs[i]), 3, i).trim().equals(outputs[i]));
      String[] projectExpected = {
        "files",
        "LICENSE",
        " B",
        "LICENSE",
        "empty",
        "py",
        "LICENSE",
        "Makefile",
        "LICENSE",
        "test_work.py"
      };
      for (int i = 0; i < 10; i++)
        expect(DeveloperLab.run(h, h, 4, i).contains(projectExpected[i]));
      Path bad = h.resolve("bad");
      Files.write(bad, new byte[] {65, (byte) 255});
      expect(DeveloperLab.run(h, bad, 1, 9).contains("byte 1"));
      System.out.println("50 developer lab actions passed; invalid UTF-8 offset verified.");
    } finally {
      Workspace.remove(h);
    }
  }
}
