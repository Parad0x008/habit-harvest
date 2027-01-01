#!/usr/bin/env bash
set -euo pipefail
b="$ANDROID_HOME/build-tools/35.0.0"
android="$ANDROID_HOME/platforms/android-35/android.jar"
o=$(mktemp -d)
mkdir -p "$o/classes" "$o/src" "$o/tests"
node generate-icons.mjs
curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar -o "$o/json.jar"
javac -encoding UTF-8 -cp "$o/json.jar:$android" -d "$o/tests" native/{Rules,Patterns,Checks,Vault,Schedule}.java
java -cp "$o/tests:$o/json.jar:$android" app.mission365.daily.Checks
"$b/aapt2" compile --dir android/res -o "$o/res.zip"
"$b/aapt2" compile --dir .tools/glyphs/res -o "$o/icons.zip"
"$b/aapt2" link -I "$android" --manifest native/AndroidManifest.xml --java "$o/src" -o "$o/base.apk" "$o/res.zip" "$o/icons.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$android:$b/core-lambda-stubs.jar" -d "$o/classes" native/{Main,Widgets,Rules,Schedule,Patterns,Vault,TrendChart}.java "$o/src/app/mission365/daily/R.java"
jar cf "$o/classes.jar" -C "$o/classes" .
"$b/d8" --min-api 26 --lib "$android" --output "$o" "$o/classes.jar"
jar uf "$o/base.apk" -C "$o" classes.dex -C native assets
"$b/zipalign" -f 4 "$o/base.apk" "$o/aligned.apk"
keytool -genkeypair -alias preview -keyalg RSA -validity 365 -keystore "$o/test.jks" -storepass android -keypass android -dname 'CN=Habit Harvest Preview'
"$b/apksigner" sign --ks "$o/test.jks" --ks-pass pass:android --out Habit-Harvest-preview.apk "$o/aligned.apk"
"$b/apksigner" verify Habit-Harvest-preview.apk
