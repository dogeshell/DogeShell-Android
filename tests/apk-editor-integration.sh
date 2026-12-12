#!/usr/bin/env bash
# Requires a JDK, apktool 3.x, Android SDK tools on PATH and ANDROID_JAR.
# ANDROID_SERIAL optionally selects a test device to install and launch the unique fixture.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
script=$root/app/src/main/assets/apk-studio.sh
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp"/{project,res/values,assets,classes,dex}
cd "$tmp"
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.dogeshell.qa.editfixture"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="28"/><application android:label="@string/label"><activity android:name=".Main" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity></application></manifest>
XML
printf '<resources><string name="label">BeforeLabel</string></resources>' >res/values/strings.xml
printf 'BeforeAsset' >assets/content.txt
cat >Main.java <<'JAVA'
package dev.dogeshell.qa.editfixture;
public class Main extends android.app.Activity {
  public void onCreate(android.os.Bundle state) {
    super.onCreate(state);
    try(java.util.Scanner data = new java.util.Scanner(getAssets().open("content.txt"),"UTF-8")) {
      android.widget.TextView text = new android.widget.TextView(this);
      text.setText("BeforeCode "+getApplicationInfo().loadLabel(getPackageManager())+" "+data.next());
      setContentView(text);
    } catch(java.io.IOException e){throw new IllegalStateException(e);}
  }
}
JAVA
aapt2 compile --dir res -o res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o project/input.apk res.zip
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d classes Main.java
d8 --min-api 26 --lib "$ANDROID_JAR" --output dex classes/dev/dogeshell/qa/editfixture/Main.class
(cd dex && zip -q ../project/input.apk classes.dex)
input_hash=$(sha256sum project/input.apk)
bash "$script" decode "$PWD/project" "$PWD/keys" full
sed -i 's/BeforeCode/EditedCode/g' project/decoded/smali/dev/dogeshell/qa/editfixture/Main.smali
sed -i 's/BeforeLabel/EditedLabel/g' project/decoded/res/values/strings.xml
printf 'EditedAsset' >project/decoded/assets/content.txt
bash "$script" build "$PWD/project" "$PWD/keys" reuse
apk=$(ls project/outputs/rebuilt-*.apk)
apksigner verify --verbose "$apk"
zipalign -c -P 16 4 "$apk"
test "$(aapt dump badging "$apk" | sed -n "s/^application-label:'\(.*\)'/\1/p")" = EditedLabel
test "$(unzip -p "$apk" assets/content.txt)" = EditedAsset
apktool d -j 2 -o checked "$apk"
grep -q EditedCode checked/smali/dev/dogeshell/qa/editfixture/Main.smali
test "$(sha256sum project/input.apk)" = "$input_hash"
bash "$script" sign "$PWD/project" "$PWD/keys" reuse
original=$(ls project/outputs/signed-original-*.apk)
test "$(unzip -p "$original" assets/content.txt)" = BeforeAsset
if [[ -n ${ANDROID_SERIAL:-} ]]; then
    adb install -r "$apk"
    adb shell am start -W -n dev.dogeshell.qa.editfixture/.Main
    adb shell uiautomator dump /data/local/tmp/dogeshell-edit-check.xml
    adb shell cat /data/local/tmp/dogeshell-edit-check.xml | grep -F 'EditedCode EditedLabel EditedAsset' > /dev/null
fi
echo 'PASS decoded smali, resource and asset changes survived rebuild, alignment and verified signing.'
