package dev.dogeshell;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.*;

final class SiteServer implements Closeable {
  private final ServerSocket socket;
  final Path root;
  private final String bindHost, publicHost;
  private final ThreadPoolExecutor workers =
      new ThreadPoolExecutor(0, 6, 15, TimeUnit.SECONDS, new SynchronousQueue<>());
  private final java.util.Set<Socket> clients = ConcurrentHashMap.newKeySet();
  final java.util.concurrent.atomic.AtomicInteger requests =
      new java.util.concurrent.atomic.AtomicInteger();

  SiteServer(Path dir, int port) throws IOException {
    this(dir, port, InetAddress.getByName("127.0.0.1"), "");
  }

  SiteServer(Path dir, int port, InetAddress bind, String host) throws IOException {
    if (bind.isAnyLocalAddress() || !(bind instanceof Inet4Address))
      throw new IOException("Choose a specific IPv4 address");
    bindHost = bind.getHostAddress();
    publicHost = host.toLowerCase(Locale.ROOT);
    root = dir.toAbsolutePath().normalize();
    if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("Choose a site folder");
    socket = new ServerSocket();
    try {
      socket.bind(new InetSocketAddress(bind, port), 12);
    } catch (IOException e) {
      socket.close();
      throw e;
    }
    new Thread(this::accept, "site-listener").start();
  }

  String url() {
    return "http://" + bindHost + ":" + socket.getLocalPort() + "/";
  }

  int preview(String method, String target) throws IOException, URISyntaxException {
    URI uri = new URI(target);
    if (!("GET".equals(method) || "HEAD".equals(method)) || !bindHost.equals("127.0.0.1")
        || !target.startsWith("/") || target.startsWith("//") || target.contains("\\")
        || uri.isAbsolute() || uri.getRawAuthority()!=null || uri.getRawFragment()!=null
        || uri.toASCIIString().length()>2000)
      throw new IOException("Use a local path starting with /");
    try (Socket client = new Socket()) {
      client.connect(socket.getLocalSocketAddress(), 4000);
      client.setSoTimeout(4000);
      String message = method + " " + uri.toASCIIString() + " HTTP/1.1\r\nHost: "
          + bindHost + "\r\nConnection: close\r\n\r\n";
      client.getOutputStream().write(message.getBytes(StandardCharsets.US_ASCII));
      String response = line(client.getInputStream(), 256);
      return Integer.parseInt(response.split(" ", 3)[1]);
    }
  }

  private void accept() {
    while (!socket.isClosed()) {
      try {
        Socket peer = socket.accept();
        clients.add(peer);
        try {
          workers.execute(() -> serve(peer));
        } catch (RejectedExecutionException busy) {
          clients.remove(peer);
          peer.close();
        }
      } catch (IOException e) {
        break;
      }
    }
  }

  private static String line(InputStream in, int limit) throws IOException {
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    while (data.size() < limit) {
      int next = in.read();
      if (next < 0) throw new EOFException();
      if (next == '\n') return data.toString("US-ASCII").replaceFirst("\\r$", "");
      data.write(next);
    }
    throw new IOException("Headers too large");
  }

  private final java.util.ArrayDeque<String> entries = new java.util.ArrayDeque<>();
  synchronized String history() { return String.join("\n", entries); }
  synchronized void clearHistory() { entries.clear(); }
  private synchronized void record(String[] request, String status, long bytes) {
    if (request.length < 2) return;
    String method = request[0].matches("[A-Z]{1,12}") ? request[0] : "?";
    String path = request[1].split("[?#]",2)[0].replaceAll("[^a-zA-Z0-9/_.%~-]", "_");
    if (!path.startsWith("/")) path = "/";
    if (path.length()>160) path=path.substring(0,160)+"…";
    if (entries.size()>=75) entries.removeLast();
    entries.addFirst(method+" "+path+"  →  "+status+"  ·  "+bytes+" B");
  }
  private void headers(String[] request, OutputStream out, String code, String mime, long size)
      throws IOException {
    record(request, code, size);
    String head =
        "HTTP/1.1 "
            + code
            + "\r\nContent-Type: "
            + mime
            + "\r\nContent-Length: "
            + size
            + "\r\n"
            + "Connection: close\r\n"
            + "Cache-Control: no-store\r\n"
            + "X-Content-Type-Options: nosniff\r\n\r\n";
    out.write(head.getBytes(StandardCharsets.US_ASCII));
  }

  private static String mime(Path p) {
    String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
    String ext = name.substring(name.lastIndexOf('.') + 1);
    switch (ext) {
      case "html":
      case "htm":
        return "text/html; charset=utf-8";
      case "css":
        return "text/css";
      case "js":
      case "mjs":
        return "text/javascript";
      case "json":
      case "map":
        return "application/json";
      case "svg":
        return "image/svg+xml";
      case "jpg":
      case "jpeg":
        return "image/jpeg";
      case "png":
      case "gif":
      case "webp":
      case "avif":
        return "image/" + ext;
      case "woff":
      case "woff2":
        return "font/" + ext;
      case "wasm":
        return "application/wasm";
      case "txt":
        return "text/plain; charset=utf-8";
      default:
        return "application/octet-stream";
    }
  }

  private void serve(Socket peer) {
    try (Socket client = peer) {
      client.setSoTimeout(4000);
      InputStream in = new BufferedInputStream(client.getInputStream());
      OutputStream out = client.getOutputStream();
      String[] request = line(in, 4096).split(" ");
      String host = "";
      int total = 0;
      for (; ; ) {
        String header = line(in, 4096);
        if (header.isEmpty()) break;
        if ((total += header.length() + 2) > 16384) {
          headers(request, out, "431 Too Large", "text/plain", 0);
          return;
        }
        if (header.regionMatches(true, 0, "Host:", 0, 5))
          host = header.substring(5).trim().toLowerCase(Locale.ROOT);
      }
      if (request.length != 3) {
        headers(request, out, "400 Bad Request", "text/plain", 0);
        return;
      }
      String hostname = host.replaceFirst(":[0-9]{1,5}$", "");
      if (!(hostname.equals("localhost")
          || hostname.equals(bindHost)
          || (!publicHost.isEmpty() && hostname.equals(publicHost)))) {
        headers(request, out, "403 Forbidden", "text/plain", 0);
        return;
      }
      if (!(request[0].equals("GET") || request[0].equals("HEAD"))) {
        headers(request, out, "405 Method Not Allowed", "text/plain", 0);
        return;
      }
      Path file;
      try {
        URI uri = new URI(request[1]);
        String path = uri.getPath();
        if (uri.isAbsolute()
            || uri.getRawAuthority() != null
            || path == null
            || !path.startsWith("/")) throw new IOException();
        for (String segment : path.split("/")) if (segment.startsWith(".")) throw new IOException();
        file = Workspace.below(root, path.substring(1));
        if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) file = file.resolve("index.html");
        Workspace.checked(root, file);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
      } catch (Exception e) {
        headers(request, out, "404 Not Found", "text/plain", 0);
        return;
      }
      try (InputStream content = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
        headers(request, out, "200 OK", mime(file), Files.size(file));
        if (request[0].equals("GET")) {
          byte[] buf = new byte[32768];
          int n;
          while ((n = content.read(buf)) != -1) out.write(buf, 0, n);
        }
        requests.incrementAndGet();
      }
    } catch (IOException ignored) {
      /* A browser may cancel a request during refresh. */
    } finally {
      clients.remove(peer);
    }
  }

  public void close() throws IOException {
    socket.close();
    workers.shutdownNow();
    for (Socket client : clients) client.close();
  }
}
