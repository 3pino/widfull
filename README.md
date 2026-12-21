# Widfull

Android のロック画面・通知画面／クイック設定・ランチャーを 1 つの仕組みでカスタマイズするアプリ（[3pino Works](https://github.com/3pino/works)）。

## 主な機能（段階的に実装）

1. **ロック画面のカスタマイズ（Phase 1・実装中）**
   - 日時・通知リスト・カスタムアクションボタン・Android ウィジェット・アプリショートカットを自由に配置
   - **ロック解除なし（パターン A）**: セキュアカメラ起動、配置した Android ウィジェット、内蔵アクション／トグル（フラッシュライト、メディア操作、設定切り替え等）
   - **ロック解除して起動（パターン B）**: 配置したアプリやショートカットをタップし、生体認証・PIN 解除の直後にそのまま起動
   - 指紋センサー位置（UDFPS）のガイド表示・タッチ透過領域の調整
2. **通知画面・クイック設定のカスタマイズ（Phase 2・予定）**
   - 自前の通知リストとクイック設定パネルを、上端・エッジジェスチャーから表示
3. **ランチャー（Phase 3・予定）**
   - ロック画面・クイック設定と同じウィジェットやアクションを共有できるホーム画面

## 前提・権限

- Android 8.0 以降（Pixel / Android 16 を主対象に、他の Android デバイスにも対応）
- 非 root で動作（`SYSTEM_ALERT_WINDOW` / `AccessibilityService` / `NotificationListenerService` を利用）
- 必要な権限は、ホームの「直す」のボタン 1 つで付ける。一部のシステム設定変更とあわせて [Shizuku](https://github.com/RikkaApps/Shizuku) を利用（必須）

開発手順や設計の詳細は [CONTRIBUTING.md](CONTRIBUTING.md) と [development/README.md](development/README.md) を参照してください。

## ライセンス

MIT
