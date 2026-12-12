package dev.dogeshell;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

final class Projects {
  static final String[] TYPES = {
    "Static website", "Python with tests", "Node.js with tests", "Shell script"
  };
  static final String[] FOLDERS = {"my-site", "python-project", "node-project", "shell-project"};

  static Path create(Path home, String name, int kind) throws IOException {
    Path dest = Workspace.child(home, name);
    if (Files.exists(dest, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("A file or directory with this name already exists");
    Path stage = Files.createTempDirectory(home, ".doge-project-");
    try {
      switch (kind) {
        case 0:
          write(
              stage,
              "index.html",
              "<!doctype html>\n"
                  + "<html lang=\"en\">\n"
                  + "<meta charset=\"utf-8\">\n"
                  + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                  + "<link rel=\"stylesheet\" href=\"style.css\">\n"
                  + "<title>My website</title>\n"
                  + "<main><h1>Hello, world.</h1><p>Built on my phone.</p></main>\n"
                  + "</html>\n");
          write(
              stage,
              "style.css",
              "body { background: #101615; color: #dcebe0; font: 18px/1.6 system-ui; }\n"
                  + "main { margin: 12vh auto; max-width: 40rem; padding: 1.5rem; }\n"
                  + "h1 { color: #a7f985; }\n");
          break;
        case 1:
          write(
              stage,
              "main.py",
              "def greeting(name):\n"
                  + "    return f'Hello, {name}!'\n\n\n"
                  + "if __name__ == '__main__':\n"
                  + "    print(greeting('world'))\n");
          write(
              stage,
              "test_main.py",
              "import unittest\n"
                  + "from main import greeting\n\n\n"
                  + "class GreetingTests(unittest.TestCase):\n"
                  + "    def test_greeting(self):\n"
                  + "        self.assertEqual(greeting('coder'), 'Hello, coder!')\n");
          break;
        case 2:
          write(
              stage,
              "main.js",
              "function greeting(name) {\n"
                  + "  return 'Hello, ' + name + '!';\n"
                  + "}\n\n"
                  + "if (require.main === module) console.log(greeting('world'));\n"
                  + "module.exports = { greeting };\n");
          write(
              stage,
              "main.test.js",
              "const test = require('node:test');\n"
                  + "const assert = require('node:assert/strict');\n"
                  + "const { greeting } = require('./main.js');\n\n"
                  + "test('greets the caller', () => assert.equal(greeting('coder'), 'Hello,"
                  + " coder!'));\n");
          write(
              stage,
              "package.json",
              "{\n"
                  + "  \"private\": true,\n"
                  + "  \"scripts\": { \"start\": \"node main.js\", \"test\": \"node --test\" }\n"
                  + "}\n");
          break;
        case 3:
          write(
              stage,
              "main.sh",
              "#!/data/data/com.termux/files/usr/bin/bash\n"
                  + "set -eu\n"
                  + "printf '%s\\n"
                  + "' 'Hello from DogeShell.'\n");
          break;
        default:
          throw new IOException("Unknown project type");
      }
      Files.move(stage, dest);
      return dest;
    } finally {
      Workspace.remove(stage);
    }
  }

  private static void write(Path dir, String name, String content) throws IOException {
    Files.write(
        dir.resolve(name), content.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
  }
}
