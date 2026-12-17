#!/bin/sh
# Builds TeddyGallary.apk on Ubuntu/Debian without Android Studio. Install the tools first:
#   sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -e
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
M=app/src/main
rm -rf build && mkdir -p build/classes build/gen
sed 's|<manifest \(.*\)>|<manifest \1 package="com.mygallery.app" android:versionCode="4" android:versionName="4.0">\n  <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34"/>|' $M/AndroidManifest.xml > build/AndroidManifest.xml
aapt package -f -m -M build/AndroidManifest.xml -S $M/res -I $SDK -J build/gen -F build/unsigned.apk
javac -nowarn -source 8 -target 8 -bootclasspath $SDK -d build/classes build/gen/com/mygallery/app/R.java $M/java/com/mygallery/app/*.java
dalvik-exchange --dex --min-sdk-version=24 --output=build/classes.dex build/classes
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks release.keystore --ks-pass pass:android --out build/TeddyGallary.apk build/aligned.apk
apksigner verify build/TeddyGallary.apk
