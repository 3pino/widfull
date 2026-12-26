# 開発の手引き

最終更新: v0.0.1-beta.8

Widfull の開発・ビルド・リリースの手順です。利用の概要は [README.md](README.md)、設計の一覧は [development/README.md](development/README.md) にあります。

## 構成

- `app/`: Tauri + Svelte の設定・レイアウトエディタ画面（[@3pino/design-system](https://github.com/3pino/design-system)・[ui-kit-web](https://github.com/3pino/ui-kit-web)・[app-kit-web](https://github.com/3pino/app-kit-web) を利用）
- `app/src-tauri/plugins/widfull/`: Android ネイティブ実装（Kotlin）。ロック画面の表示・`AppWidgetHost`・通知取得・アクション実行
- Shizuku・アプリの更新などは [tauri-kit](https://github.com/3pino/tauri-kit) のプラグインを使う
- 更新の後にタブと設定のサブ画面を戻す（`tauri-plugin-update-restart`）。戻す内容は `app/src/App.svelte` の `updateRestart` に渡す。ユーザー補助と通知の読み取りは、更新の後に OS が再接続する
- 共通のルール・リリース手順は [3pino/works](https://github.com/3pino/works) に従います。

## テスト・検査

```sh
git config core.hooksPath .githooks   # 一度だけ。commit の前に check-typos --staged（誤字・画面の言葉）を動かす
npx --yes -p github:3pino/works#v0.27.0 check-docs
npx --yes -p github:3pino/works#v0.27.0 check-typos
npx --yes -p github:3pino/works#v0.27.0 check-pins --strict
npx --yes -p github:3pino/works#v0.27.0 check-app widfull
npx --yes -p github:3pino/works#v0.27.0 release-version check
cd app && npm ci && npm run check && npm test
```

push の前には、`.githooks/pre-push` が CI の検査のうちコンパイルの要らないものを動かします。

Kotlin の試験は、Android のビルドで Gradle の設定ファイルが生成されたあとに動かします。

```sh
cd app/src-tauri/gen/android
./gradlew :tauri-plugin-widfull:testDebugUnitTest :tauri-plugin-apk-updater:testDebugUnitTest
```

プルリクエストと `main` への push では、CI がこれらの検査（`check-*`・型・試験）と Android のデバッグビルドを動かします。

## ビルド（Android）

Java 21 と、NDK を含む Android SDK が必要です。

```sh
cd app
export ANDROID_HOME=$HOME/Android/Sdk NDK_HOME=$ANDROID_HOME/ndk/29.0.14206865 JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
npx tauri android build --debug --target aarch64 --apk
```

署名鍵（`~/.config/widfull-keys/android.jks` と `android.password`）がある場合は、デバッグ版もリリースと同じ鍵で署名するため、入れ替えてもアンインストールは不要です。

## リリース

```sh
npx --yes -p github:3pino/works#v0.27.0 release-version bump <版>
git commit -am "v<版>" && git push
git tag -a v<版> -m "v<版>" && git push origin v<版>
```

タグの push で、Release ワークフローが署名した APK を GitHub Releases に公開します。ベータ版（`X.Y.Z-beta.N`）はプレリリースになります。
