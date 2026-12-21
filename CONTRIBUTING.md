# 開発の手引き

Widfull の開発・ビルド・リリースの手順です。利用の概要は [README.md](README.md)、設計の一覧は [development/README.md](development/README.md) にあります。

## 構成

- `app/`: Tauri + Svelte の設定・レイアウトエディタ画面（[@3pino/design-system](https://github.com/3pino/design-system)・[ui-kit-web](https://github.com/3pino/ui-kit-web)・[app-kit-web](https://github.com/3pino/app-kit-web) を利用）
- `app/src-tauri/plugins/widfull/`: Android ネイティブ実装（Kotlin）
  - ロック画面のオーバーレイ／`showWhenLocked` Activity・`AppWidgetHost`・Shizuku 連携・通知取得・アクション実行
- 共通のルール・リリース手順は [3pino/works](https://github.com/3pino/works) に従います。

## テスト・検査

```sh
git config core.hooksPath .githooks   # 一度だけ。commit の前に check-typos --staged（誤字・画面の言葉）を動かす
npx --yes -p github:3pino/works#v0.19.0 check-docs
npx --yes -p github:3pino/works#v0.19.0 check-typos
cd app && npm install && npm run check && npm test
cd app/src-tauri && cargo check
cd app/src-tauri/gen/android && ./gradlew :tauri-plugin-widfull:testDebugUnitTest
```

## ビルド（Android）

```sh
cd app
export ANDROID_HOME=$HOME/Android/Sdk NDK_HOME=$ANDROID_HOME/ndk/29.0.14206865 JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
npx tauri android build --debug --target aarch64 --apk
```

デバッグ版もリリースと同じ署名鍵（`~/.config/widfull-keys/android.jks`）がある場合は同じ鍵で署名するため、入れ替えてもアンインストールは不要です。

## リリース

```sh
npx --yes -p github:3pino/works#v0.19.0 release-version bump 0.1.0
git commit -am "v0.1.0" && git push
git tag -a v0.1.0 -m "v0.1.0" && git push origin v0.1.0
```
