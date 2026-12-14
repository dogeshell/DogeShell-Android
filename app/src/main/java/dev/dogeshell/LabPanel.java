package dev.dogeshell;

import android.app.AlertDialog;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

final class LabPanel {
  final Workbench app;

  LabPanel(Workbench app) {
    this.app = app;
  }

  void groups(Path target, boolean selected) {
    boolean directory = Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS);
    if (selected && directory) {
      actions(target, 4, true);
      return;
    }
    String[] groups =
        selected ? java.util.Arrays.copyOf(DeveloperLab.GROUPS, 4) : DeveloperLab.GROUPS;
    new AlertDialog.Builder(app)
        .setTitle(UiLanguage.text("Developer lab"))
        .setItems(UiLanguage.choices(groups), (d, g) -> actions(target, g, selected))
        .setNegativeButton(UiLanguage.text("Close"), null)
        .show();
  }

  void actions(Path target, int group, boolean selected) {
    new AlertDialog.Builder(app)
        .setTitle(UiLanguage.text(DeveloperLab.GROUPS[group]))
        .setItems(
            UiLanguage.choices(DeveloperLab.TOOLS[group]),
            (d, id) -> {
              if (selected || group == 4) {
                run(target, group, id);
                return;
              }
              app.input(
                  UiLanguage.text("Workspace file path"),
                  app.home.relativize(target).toString(),
                  name -> {
                    try {
                      run(Workspace.below(app.home, name.trim()), group, id);
                    } catch (Exception e) {
                      app.error(e.getMessage());
                    }
                  });
            })
        .setNegativeButton(
            UiLanguage.text("Back"),
            (d, w) -> {
              if (!(selected && group == 4)) groups(target, selected);
            })
        .show();
  }

  void run(Path target, int group, int id) {
    String title = DeveloperLab.TOOLS[group][id];
    app.toast(UiLanguage.text("Reading ") + target.getFileName());
    app.work(
        () -> DeveloperLab.run(app.home, target, group, id),
        value -> {
          TextView text =
              app.label(
                  value.length() > 16384
                      ? value.substring(0, 16384)
                          + "\n… Preview ends here. Save for the full result."
                      : value,
                  13,
                  Workbench.TEXT,
                  true);
          text.setTextIsSelectable(true);
          app.pad(text, 16, 12);
          ScrollView view = new ScrollView(app);
          view.addView(text);
          new AlertDialog.Builder(app)
              .setTitle(title)
              .setView(view)
              .setPositiveButton(UiLanguage.text("Close"), null)
              .setNeutralButton(
                  UiLanguage.text("Copy"),
                  (d, w) -> {
                    if (value.length() > 150000) {
                      app.toast(UiLanguage.text("Use Save for this result"));
                      return;
                    }
                    app.copy(value);
                  })
              .setNegativeButton(
                  UiLanguage.text("Save copy"),
                  (d, w) ->
                      app.input(
                          UiLanguage.text("New report filename"),
                          "report.txt",
                          name -> {
                            Path base = group == 4 ? target : target.getParent();
                            app.work(
                                () -> {
                                  Path out = Workspace.child(base, name);
                                  Workspace.checked(app.home, out);
                                  Files.write(
                                      out,
                                      value.getBytes(StandardCharsets.UTF_8),
                                      StandardOpenOption.CREATE_NEW);
                                  return out;
                                },
                                out -> {
                                  app.toast(UiLanguage.text("Saved ") + app.files.display(out));
                                  if (app.page == 1) app.files.load();
                                });
                          }))
              .show();
        });
  }
}
