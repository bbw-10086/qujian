#!/bin/bash
# 调试包专用：灌一条短信原文，跑完整解析流程
# 用法: bash tools/test_sms.sh "【菜鸟驿站】…取件码8-2-1234…"
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.pickup.qujian

BODY=${1:-"【菜鸟驿站】您的申通快递包裹已放至金茂悦北门菜鸟驿站，取件码8-2-1234，请及时领取。"}

"$ADB" shell am start -n "$PKG/.MainActivity" --es testSms "$BODY" >/dev/null
echo "已灌入：$BODY"
