# ロック画面の仕組み（Phase 1）

状態: 設計・基礎実装中

## 非 root Android での重ね合わせ方針

Android 12〜16 では、通常の `TYPE_APPLICATION_OVERLAY` ウィンドウはシステムロック画面（Keyguard）より背面に置かれます。そのため widfull は次の 2 つを組み合わせます。

1. **`AccessibilityService` による `TYPE_ACCESSIBILITY_OVERLAY`**
   - システムロック画面より前面にレイアウトを重ねて表示する。
   - 画面内指紋センサー（UDFPS）を使うデバイスでは、指定された指紋アイコン領域をオーバーレイに含めない（またはタッチ透過にする）設定を用意し、センサー操作を妨げないようにする。
2. **`showWhenLocked` Activity（補助・認証ハブ）**
   - `KeyguardManager.requestDismissKeyguard()` を呼ぶため、および緊急回避的にロック画面上で専用画面を開くために `LockScreenActivity`（`setShowWhenLocked(true)`）を保持する。

## ロック画面上の動作パターン

| パターン | 用途 | 動作 |
| --- | --- | --- |
| パターン A（解除なし） | セキュアカメラ・内蔵アクション／トグル・Android ウィジェット・通知確認 | オーバーレイ／ロック画面上で直接実行・操作する（カメラは `STILL_IMAGE_CAMERA_SECURE`） |
| パターン B（解除して起動） | 配置した一般アプリ・アプリショートカット | `LockScreenActivity` 経由で `requestDismissKeyguard()` を要求し、指紋または PIN 認証の成功後に対象アプリを起動する |

## Shizuku 連携

- Shizuku（`moe.shizuku.privileged.api` / `af.shizuku.plus.api`）は、tauri-kit の `tauri-plugin-shizuku` を通して使う（必須）。`ShizukuShell` で `settings` コマンドやシステム操作を shell 権限で実行し、ホームの権限の一覧（app-kit-web の `SettingChecks`）は、足りないものを「直す」で付ける（設定画面へは案内しない）。
- アプリ本体の配布・更新や一括セットアップは [pinohub](https://github.com/3pino/pinohub) との連携を想定する。
