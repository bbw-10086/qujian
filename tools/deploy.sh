#!/bin/bash
# 装到真机。vivo 上 pm install-commit 会挂住不返回，所以只等「包真的更新了」就收工。
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.pickup.qujian
APK=${1:-取件-debug.apk}

SERIAL=$("$ADB" devices | awk '/\tdevice$/{print $1}' | grep -v '^emulator' | head -1)
[ -n "${SERIAL:-}" ] || { echo "没检测到手机（USB 调试开了吗）"; "$ADB" devices -l; exit 1; }
A=("$ADB" -s "$SERIAL")
echo "设备 $SERIAL  装 $APK"

BEFORE=$("${A[@]}" shell dumpsys package "$PKG" 2>/dev/null | grep -m1 lastUpdateTime || echo "none")

SIZE=$(stat -f%z "$APK")
"${A[@]}" push "$APK" /data/local/tmp/q.apk >/dev/null
SID=$("${A[@]}" shell pm install-create -r 2>&1 | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')
[ -n "$SID" ] || { echo "install-create 失败"; exit 1; }
"${A[@]}" shell pm install-write -S "$SIZE" "$SID" base /data/local/tmp/q.apk >/dev/null
echo "写入完成，提交中（这步会挂，等包更新）…"

"${A[@]}" shell pm install-commit "$SID" >/dev/null 2>&1 &
CPID=$!

OK=0
for i in $(seq 1 80); do
  NOW=$("${A[@]}" shell dumpsys package "$PKG" 2>/dev/null | grep -m1 lastUpdateTime || echo "none")
  if [ "$NOW" != "$BEFORE" ] && [ "$NOW" != "none" ]; then OK=1; break; fi
  sleep 1
done
kill $CPID 2>/dev/null || true

if [ "$OK" = "1" ]; then
  echo "装好了（$((i))s）"
else
  echo "超时，包可能没更新，手动看看"
fi

"${A[@]}" shell pm grant "$PKG" android.permission.RECEIVE_SMS 2>/dev/null || true
"${A[@]}" shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
"${A[@]}" shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
