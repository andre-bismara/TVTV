#!/bin/bash
PKG=com.andrebismara.tvtv
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml ui.xml >/dev/null; }
texts() { dump; grep -o 'text="[^"]*"' ui.xml | grep -v 'text=""' | head -14 | tr '\n' ' '; echo; }
tap() { dump; adb shell input tap $(python3 .github/tap_tab.py "$@"); }

nohup python3 .github/mock_xtream.py > mock.log 2>&1 &
adb install -r current.apk
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb shell am start -n $PKG/.SplashActivity; sleep 4; adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && echo \"<map><boolean name=\\\"signed_in\\\" value=\\\"true\\\" /><string name=\\\"server\\\">http://10.0.2.2:8099</string><string name=\\\"user\\\">u</string><string name=\\\"pass\\\">p</string><string name=\\\"update_url\\\">http://10.0.2.2:8099/update</string></map>\" > shared_prefs/tvtv.xml'"
adb logcat -c
adb shell am start -n $PKG/.SplashActivity; sleep 20
echo "DIALOG: $(texts)"
tap "update now" "atualizar"; sleep 12
echo "CONFIRM: $(texts)"
tap "install" "update" "instalar"; sleep 20
grep UPDATE mock.log
adb logcat -d | grep -E "TVTV *:|AndroidRuntime" | head -20
V=$(adb shell dumpsys package $PKG | grep -m1 -o "versionCode=[0-9]*")
echo "INSTALLED AFTER UPDATE: $V"
[ "$V" = "versionCode=999" ]
