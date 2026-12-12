# Coding on your phone

## Terminal and files

Tap **Terminal** and enter `pwd` to see your current folder. Try this small shell script in your home directory.

```sh
mkdir -p ~/hello-doge
cd ~/hello-doge
printf '%s\n' 'echo "Hello from DogeShell"' > hello.sh
bash hello.sh
```

You should see **Hello from DogeShell**. Open **Files → hello-doge → hello.sh → Edit text**, change the greeting and run the last command again. Use the breadcrumbs to move up and long-press a file to select it for copying, moving or renaming. Import and export use Android’s file picker.

Use **＋** for a new session and **Split** to watch one terminal while typing in another. Long-press a tab to rename or close it. With a hardware keyboard, Ctrl+Shift+T opens a session, Ctrl+Shift+D splits the view and Ctrl+Shift+F opens Files.

In **Style**, set a handle and use `{name}` inside your banner. Open a new session to see it. You can also change the theme, text size, font and extra keys.

## Projects and packages

1. Choose **Tools → Package catalog** and install Python or Node.js. Wait for the package command to finish successfully.
2. Open **Tools → New project**, select the matching starter and give it a folder name.
3. In **Files**, open the starter’s source and test files. Use **Tools → Run project tests** and select that project folder.
4. Read the runner output in its terminal tab. After an edit, rerun the tests against the same folder.

The catalog also includes Git, OpenSSH, curl and other development tools. Check the package log if an install fails. [Package recovery](TROUBLESHOOTING.md)

## AI-assisted coding

Open **Tools → AI provider**. Enter your provider’s full HTTPS Chat Completions endpoint, model ID and API key. Import external files into your workspace first. In Files, select a source file or project folder and open the AI action. Choose **Build code**, **Write tests** or **Review code**. For a first test, ask it to add a unit test for one function.

Review the filenames before sending them to your provider. Inspect proposed replacements and new files before choosing **Write**. Folder requests include up to 32 supported text files and 96 KB of context. Provider usage charges may apply.

## Developer Lab

Open **Tools → Developer lab** to browse 50 offline tools, or use **Files → Inspect file** or **Inspect folder** to start with a selection.

| Category | Try this |
| --- | --- |
| APK and ZIP | List DEX entries, native libraries and large assets. |
| Binary | Check a SHA-256 digest, examine an ELF header or inspect PNG chunks. |
| Text | Find duplicate lines, merge markers or TODO comments. |
| Conversion | Encode and decode Base64, hex and URL strings or convert Unix timestamps. |
| Project inventory | Locate build manifests, test files, repeated filenames and large files. |

Results open in a preview. Save a report to keep a separate copy in the workspace.
