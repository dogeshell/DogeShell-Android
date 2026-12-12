# Edit and test your own APK

Start with a standalone APK you own or have permission to modify. Use a test device for installation. Save your original APK so you can compare the result.

The Studio groups buttons under **Set up**, **Decode and edit**, and **Build and test**. After decoding, shortcuts appear for the manifest and available resource, asset and smali folders. **Quick guide** reopens the walkthrough.

1. In **Tools → APK Studio**, choose **Install or repair tools** and wait for the package operation to finish. This downloads the build dependencies.
2. Choose **Import APK**, pick the file and name the project. Open **Decode APK → Full project (resources + smali)** for a decoded project. Resources-only decoding keeps the original compiled DEX.
3. Choose **Edit project files**. For a first edit, change a visible string in a resource XML file and save. The name and launcher icon shortcuts handle common changes. To swap an image, open its file action and choose **Replace file from device**.
4. Choose **Build edited project and sign**. Select the reusable project test key if you plan to install future builds over this test copy. DogeShell rebuilds, aligns and signs the result.
5. Choose **Install or export a signed APK** and select the newest file starting with `rebuilt-`. Install it on a test device, launch the app and check the string or icon you changed. **Export a copy** saves the APK through Android’s file picker.

**Sign original APK** signs the imported input; use the build action for edits. Android checks the signing identity and version when updating an installed package. Keep the same test key for successive builds. Split APK sets and apps that depend on the publisher’s original signature have additional requirements.

If AAPT2 or zipalign fails before the build starts, follow the [runtime repair steps](TROUBLESHOOTING.md).
