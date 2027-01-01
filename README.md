# Widfull

最終更新: v0.0.9

Android のロック画面をカスタマイズするアプリ（[3pino Works](https://github.com/3pino/works)）。

## 主な機能

- 時計・日付、通知リスト、アクションのボタン、アプリ、カメラ、Android ウィジェットをグリッドに配置。列と行の数、間隔、角の丸み、余白も変えられる
- 通知は OS と同じカードで表示。タップで解除して開く、横に払って消す、開いて返信や既読など。内容を隠すかは Android の設定に合わせる
- **解除せずに使う**: セキュアカメラの起動、Android ウィジェット、アクション（ライト・着信モード・通知オフ・音量・Wi-Fi・Bluetooth・スクリーンショット・通知パネル・画面オフ・Shizuku コマンド）
- **解除して起動**: アプリは、指紋や PIN でロックを解除した直後に起動
- 画面内指紋センサーの位置は、画面をタップして登録（デバイスから取れる場合は自動）。その場所には何も重ねない
- [Offsave](https://github.com/3pino/offsave) の「一時停止するアプリ」を開いている間は停止（Offsave v0.3.25 以降）
- 操作後・音量キー・電源ボタンの素早いオン/オフで、表示を消して通常のロック画面に戻る
- 表示方式（ユーザー補助のオーバーレイ / Activity）、背景の暗さ、プレビュー

## 入手

[最新のリリース](https://github.com/3pino/widfull/releases/latest)の APK を入れます。[Pinohub](https://github.com/3pino/pinohub) の一覧からも入れられます。

## 前提・権限

- Android 8.0 以降（スクリーンショットと画面オフのアクションは Android 9 以降）。root は不要
- [Shizuku](https://github.com/RikkaApps/Shizuku) が必須
- ロック画面に置いたものに応じて、ユーザー補助サービス・他のアプリの上に重ねて表示・通知へのアクセス・電池の最適化から除外・カメラ・サイレントモードへのアクセスの権限を使う。足りないものは、ホームの「修正」ボタンで Shizuku を通して付ける
- 足りない権限がある間は Home に点が付く。Pinohub が入っていれば、アプリを開いていない間は通知する
- すべてのファイルへのアクセス（Android 11 以降・任意）は、設定ファイルの保存に使う

## 設定ファイル

すべてのファイルへのアクセスを許可すると、内部ストレージの `.3pino-works/widfull/settings.jsonc` にも設定を保存します。ファイルアプリで見る・編集する・コピーすることができます。編集した内容は、Widfull を開いたときと、画面がオフになったときに反映されます。

Pinohub v0.3.20 以降の [Pinohub Sync](https://github.com/3pino/pinohub#pinohub-sync%E3%83%99%E3%83%BC%E3%82%BF) の「アプリの設定」で、他のデバイスと設定をそろえられます（サーバーは pino-works-server v0.3.20 以降）。ウィジェットの選択と指紋センサーの位置は、デバイスごとです。

## 使い方

1. Home で権限を「修正」し、「カスタムロック画面」をオンにする
2. Lockscreen で配置と動作を調整する
3. 画面をオフにして、もう一度オンにする

## 開発

手順は [CONTRIBUTING.md](CONTRIBUTING.md)、設計は [development/README.md](development/README.md) にあります。

## ライセンス

MIT
