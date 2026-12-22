# Widfull

最終更新: v0.0.1-beta.8

Android のロック画面をカスタマイズするアプリ（[3pino Works](https://github.com/3pino/works)）。ベータ版です。

## 主な機能

- 時計・日付、通知リスト、アクションのボタン、アプリ、カメラ、Android ウィジェットをグリッドに配置
- **解除せずに使う**: セキュアカメラの起動、Android ウィジェット、アクション（ライト・着信モード・通知オフ・音量・Wi-Fi・Bluetooth・スクリーンショット・通知パネル・画面オフ・Shizuku コマンド）
- **解除して起動**: アプリは、指紋や PIN でロックを解除した直後に起動。カメラとアクションも、解除を要求する設定にできる
- 画面内指紋センサー（UDFPS）の位置に重なる部分は、タッチを下に通す
- 操作後・音量キー・電源ボタンの素早いオン/オフで、表示を消して通常のロック画面に戻る
- 表示方式（ユーザー補助のオーバーレイ / Activity）、背景の暗さ、プレビュー

## 入手

[GitHub Releases](https://github.com/3pino/widfull/releases) の APK を入れます。[Pinohub](https://github.com/3pino/pinohub) では、「ベータ版」をオンにすると一覧に出ます。

## 前提・権限

- Android 8.0 以降（スクリーンショットと画面オフのアクションは Android 9 以降）。root は不要
- [Shizuku](https://github.com/RikkaApps/Shizuku) が必須
- ユーザー補助サービス・他のアプリの上に重ねて表示・通知へのアクセス・電池の最適化から除外・カメラの権限を使う。足りないものは、ホームの「修正」ボタンで Shizuku を通して付ける

## 使い方

1. Home で権限を「修正」し、「カスタムロック画面」をオンにする
2. Lockscreen で配置と動作を調整する
3. 画面をオフにして、もう一度オンにする

## 開発

手順は [CONTRIBUTING.md](CONTRIBUTING.md)、設計は [development/README.md](development/README.md) にあります。

## ライセンス

MIT
