#!/usr/bin/env python3
"""Build the offline Android APK with SDK tools and a JDK. No Gradle daemon needed."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main"
RUNTIME = {
    "arm64-v8a": "c8d702b6f742935001c37cda81b8ac69504a95d5cf28f2899532dd8cd4b057eb",
    "x86_64": "1c124ec2396ee70a51b0b0a574f29aa659526aa2b9f558f993b2fb05d1e51855",
}

def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)

def main():
    parser = argparse.ArgumentParser()
    sdk = Path(os.environ.get("ANDROID_HOME", str(Path.home()/"Android/Sdk")))
    parser.add_argument("--platform", type=Path, default=sdk/"platforms/android-35/android.jar")
    parser.add_argument("--tools", type=Path, default=sdk/"build-tools/35.0.0")
    parser.add_argument("--abi", choices=RUNTIME, default="arm64-v8a")
    parser.add_argument("--bootstrap", type=Path, default=MAIN/"assets/bootstrap.zip")
    parser.add_argument("--jni", type=Path)
    parser.add_argument("--out", type=Path, default=ROOT/"build/DogeShell-arm64.apk")
    parser.add_argument("--keystore", type=Path)
    parser.add_argument("--alias", default="doge-preview")
    args = parser.parse_args()
    platform, tools = args.platform.resolve(), args.tools.resolve()
    native = args.jni or MAIN/"jniLibs"/args.abi/"libtermux.so"
    if hashlib.sha256(args.bootstrap.read_bytes()).hexdigest() != RUNTIME[args.abi]:
        parser.error("Bootstrap SHA-256 does not match the pinned ABI")
    tunnel = MAIN/"jniLibs"/args.abi/"libdogetunnel.so"
    if args.abi == "arm64-v8a" and (not tunnel.is_file() or hashlib.sha256(tunnel.read_bytes()).hexdigest() != "965e2f9b92482249e15021346ece9dddf768691bce696b38b64744fac267c671"):
        parser.error("Bundled ARM64 cloudflared SHA-256 does not match")
    if not native.is_file() or not platform.is_file():
        parser.error("Android SDK platform or native PTY library missing")
    args.out.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="doge-apk-") as tmp:
        work = Path(tmp)
        gen, classes, dex = (work/n for n in ("gen","classes","dex"))
        for directory in (gen,classes,dex): directory.mkdir()
        compiled = []
        for i,resource in enumerate([MAIN/"res",ROOT/"vendor/terminal-view/src/main/res"]):
            output=work/f"res-{i}.zip"
            run(tools/"aapt2","compile","--dir",resource,"-o",output)
            compiled.append(output)
        apk=work/"unsigned.apk"
        run(tools/"aapt2","link","-I",platform,"--manifest",MAIN/"AndroidManifest.xml","--java",gen,"-o",apk,*compiled)
        aidl = MAIN/"aidl"
        for definition in sorted(aidl.rglob("I*.aidl")):
            run(tools/"aidl","-p"+str(platform.parent/"framework.aidl"),"-I"+str(aidl),"-o"+str(gen),definition)
        sources = []
        for src in (gen,MAIN/"java",ROOT/"vendor/terminal-emulator/src/main/java",ROOT/"vendor/terminal-view/src/main/java"):
            sources.extend(sorted(src.rglob("*.java")))
        run("java","-m","jdk.compiler/com.sun.tools.javac.Main","-encoding","UTF-8","-source","8","-target","8","-bootclasspath",str(tools/"core-lambda-stubs.jar")+os.pathsep+str(platform),"-d",classes,*sources)
        jclasses=work/"classes.jar"
        with zipfile.ZipFile(jclasses,"w") as z:
            for f in sorted(classes.rglob("*.class")): z.write(f,f.relative_to(classes))
        run("java","-cp",tools/"lib/d8.jar","com.android.tools.r8.D8","--release","--min-api","26","--lib",platform,"--output",dex,jclasses)
        with zipfile.ZipFile(apk,"a",compression=zipfile.ZIP_DEFLATED) as z:
            z.write(dex/"classes.dex","classes.dex")
            z.write(native,f"lib/{args.abi}/libtermux.so")
            if tunnel.exists(): z.write(tunnel,f"lib/{args.abi}/libdogetunnel.so")
            for f in sorted((MAIN/"assets").rglob("*")):
                if f.is_file() and f.name!="bootstrap.zip": z.write(f,"assets/"+f.relative_to(MAIN/"assets").as_posix())
            z.write(args.bootstrap,"assets/bootstrap.zip",compress_type=zipfile.ZIP_STORED)
        aligned=work/"aligned.apk"
        run(tools/"zipalign","-f","-p","4",apk,aligned)
        if args.keystore:
            ks=args.keystore
            if "DOGE_STORE_PASS" not in os.environ: parser.error("Set DOGE_STORE_PASS for the supplied keystore")
        else:
            ks=Path.home()/".android/dogeshell-preview.p12"
            ks.parent.mkdir(exist_ok=True,parents=True)
            os.environ.setdefault("DOGE_STORE_PASS","android")
            if not ks.exists():
                run("keytool","-genkeypair","-keystore",ks,"-storetype","PKCS12","-storepass:env","DOGE_STORE_PASS","-alias",args.alias,"-keyalg","RSA","-keysize","3072","-validity","3650","-dname","CN=DogeShell Local Preview")
                ks.chmod(0o600)
        run(tools/"apksigner","sign","--ks",ks,"--ks-key-alias",args.alias,"--ks-pass","env:DOGE_STORE_PASS","--v4-signing-enabled","false","--out",args.out,aligned)
        run(tools/"apksigner","verify","--verbose",args.out)
        print(hashlib.sha256(args.out.read_bytes()).hexdigest(),args.out)
if __name__ == "__main__":
    main()
