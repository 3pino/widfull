# ロック画面の仕組み

最終更新: v0.0.9

実装は `app/src-tauri/plugins/widfull/android/`（Kotlin）、設定画面は `app/src/` にあります。

## 非 root Android での重ね合わせ方針

Android では、通常の `TYPE_APPLICATION_OVERLAY` ウィンドウはシステムのロック画面（Keyguard）より背面に置かれます。そのため Widfull は `AccessibilityService`（`WidfullAccessibilityService`）を使います。表示方式は設定で選びます（`overlayMode`）。

| 表示方式 | 描き方 |
| --- | --- |
| `accessibility`（既定） | `TYPE_ACCESSIBILITY_OVERLAY` のウィンドウを、背景 1 枚とアイテムごとに 1 枚、ロック画面の前面に重ねる。背景はタッチを受けず、アイテムの無い場所の操作は下に通る。画面の向きや大きさが変わると並べ直す |
| `activity` | サービスが `showWhenLocked` の `LockScreenActivity` を起動し、全画面で描く |

どちらの方式も、ユーザー補助サービスが画面の点灯を受けて表示します。

画面内指紋センサーが有効で位置が登録されているときは、`overlayMode` に関係なく `accessibility` 方式で表示し、設定に「表示方式」を出しません（`usesActivity`）。ロック画面の上の Activity はシステムのロック画面を隠し、その間、システムは画面内の指紋を受け付けないためです。

## 表示と非表示

- カスタムロック画面が有効で、ロック中のときに表示する。`SCREEN_ON` と設定の保存で描き直す。通知の一覧と音楽は、変化のたびに自分だけ描き直す
- `SCREEN_OFF` と `USER_PRESENT`（解除）で消す。`USER_PRESENT` は SystemUI が送り、SystemUI はシステムの UID ではないので、受信は `RECEIVER_EXPORTED` で登録する
- 次の操作で閉じたあとは、次に画面を消すまで表示しない

| 操作 | 設定（既定はすべてオン） |
| --- | --- |
| 「閉じる」のアイテムか「オーバーレイを閉じる」のアクション | なし（常に閉じる） |
| 解除が必要な操作（アプリ・ショートカット・指紋アイコン、通知や音楽を開く） | なし（常に閉じる。開いたままだと解除の画面が隠れる） |
| カメラ・アクション・ウィジェットの操作 | `dismissOnAction` |
| 表示中の音量キー | `dismissOnVolumeKey` |
| 点灯から 0.15〜3 秒で消灯し、3 秒以内に再点灯（この回は表示しない） | `dismissOnPowerCycle` |

## 配置

- 画面をグリッドに分ける。アイテムは列・行・横幅・縦幅を持つ。置き方の計算は `GridPlacement.kt` と `app/src/lib/grid.ts`
- グリッドの設定は `lockscreen` に持つ。長さは dp で、上限はない

| 項目 | 内容 | 既定 |
| --- | --- | --- |
| `columns` / `rows` | 列と行の数 | 4 / 8 |
| `gap` | アイテムの間隔 | 8 |
| `cornerRadius` | アイテムの角の丸み | 14 |
| `paddingSide` / `paddingTop` / `paddingBottom` | 周りの余白 | 20 / 52 / 40 |

- 設定画面のプレビューでは、長押しで四隅に丸が出て、移動と大きさの変更ができる。他のアイテムには重ねられず、端にアイテムがある列と行は減らせない
- 既定の配置は、時計、通知、閉じる、指紋、ライト、カメラ
- 「プレビュー」は、同じ配置をロックしていない画面に `LockScreenActivity` で表示する

| 種類（`kind`） | 内容 |
| --- | --- |
| `clock` | 時刻と日付。12 時間・24 時間は `hourCycle`（`12h` / `24h`。無ければデバイスの設定） |
| `notifications` | 通知の一覧（下の「通知の一覧」） |
| `music` | 再生中の曲と操作（下の「音楽」） |
| `app` | ランチャーに出るアプリの起動 |
| `shortcut` | アプリのショートカット（下の「ショートカット」） |
| `camera` | セキュアカメラ（`STILL_IMAGE_CAMERA_SECURE`。起動できなければ通常のカメラ） |
| `action` | 下のアクション |
| `app_widget` | Android ウィジェット（`AppWidgetHost`）。選択時に、必要ならウィジェットの設定画面を開く |
| `fingerprint` | 指紋アイコン。タップできる場合はロックの解除を求める |
| `dismiss` | 閉じて通常のロック画面を出す |

アクションは次のとおりです。

| `actionId` | 内容 | 必要なもの |
| --- | --- | --- |
| `flashlight` | ライトの切り替え | カメラ |
| `ringer` | 通常 / バイブ / サイレントの切り替え | サイレントモードへのアクセス |
| `dnd` | 通知オフの切り替え | サイレントモードへのアクセス |
| `volume_up` / `volume_down` | メディア音量 | — |
| `media_prev` / `media_play_pause` / `media_next` | メディアのキーを送る | — |
| `wifi` / `bluetooth` | 切り替え | Shizuku |
| `screenshot` / `lock_now` | 撮影・画面オフ | ユーザー補助（Android 9 以降） |
| `expand_shade` | 通知パネルを開く | ユーザー補助 |
| `dismiss_overlay` | 閉じる | — |
| `shizuku_cmd` | 任意の shell コマンド | Shizuku |

## 通知の一覧

OS の通知と同じカードで表示する（`NotificationListView`）。高さはカードの分だけで、枠に入りきらないときは枠の中でスクロールする。通知がないときは何も出さない。

- 並び順はシステムの順。最小化された通知（`IMPORTANCE_MIN`）は出さない。同じグループは 1 枚にまとめる
- 開くと、本文の全体と通知のボタン（返信・既読など）を出す
- タップは、解除してから通知を開く。横に払うと消す。消せない通知は戻る
- ボタンは、画面を開くもの、入力があるもの、認証が必要なものは解除してから実行し、返信は入力のダイアログを出す（`UnlockActivity`）。その他はそのまま実行する。Android 11 以前は見分けられないため、すべて解除してから実行する
- 出す通知と内容は、Android のロック画面の通知の設定と、通知・アプリ・チャンネルの公開範囲に合わせる。プレビューは解除中なのですべて出す
- `accessibility` 方式では、一覧のウィンドウはカードの高さだけにする。センサーに重なるときは、重ならない側に枠を縮める

## 音楽

通知へのアクセスでメディアセッションを読む（`MusicView`）。再生中のプレーヤー、無ければ一時停止中のプレーヤーを出す。どちらも無いときは何も出さない。

- 画像の置き方は `artwork`（`small` / `background` / `none`）。アイテムに入りきらないものは出さない
- ボタンは解除せずに実行し、ロック画面は閉じない。それ以外の場所のタップは、解除してプレーヤーを開く
- 曲名・アーティスト・画像は、そのプレーヤーの通知を通知の一覧と同じ条件で隠す。通知が無いプレーヤーは、非公開の通知と同じに扱う

## ショートカット

アプリのショートカット（アプリの長押しで出るもの）を読めるのは、Android では既定のランチャーと shell ユーザーだけです。Widfull は Shizuku のユーザーサービス（`ShortcutService`）を shell ユーザーで動かして読みます。使うときだけ起動し、終わったら止めます。

開くときは、サービスが返す `PendingIntent`（`getShortcutIntent`）を Widfull が送ります。shell のプロセスからの `startShortcut` は、バックグラウンドからの起動として拒否されるためです。Shizuku が停止している間は開けません。

## ロックの解除

| 対象 | 動作 |
| --- | --- |
| カメラ・アクション・ウィジェット・通知の確認・音楽のボタン | ロック画面上でそのまま実行する。解除が必要な画面は Android が扱う |
| アプリ、ショートカット、指紋アイコン、通知やプレーヤーを開く操作 | `UnlockActivity` が `requestDismissKeyguard()` を呼び、指紋や PIN の認証に成功したあとで実行する |

`UnlockActivity` は `showWhenLocked` にしない。ロック画面の上に出る画面は、出てきた時点で解除の要求を取り消し、PIN の画面がすぐ消えることがあるためです。

## 画面内指紋センサー（UDFPS）

`udfpsCutout` が有効なとき、センサーの円に重なるアイテムと指紋アイコンは、タッチを受けずに下へ通します。位置が登録されていれば（`sensor`）、円の中には何も描きません（指紋アイコンのアイテムを除く）。光学式のセンサーは画面の光で指を読み、システムの指紋の印もそこにあるためです。この処理は `accessibility` 方式のものです。

### 位置の持ち方

`sensor = { x, y, radius }` は、画面全体（自然な向き。ステータスバー・ナビゲーションバー・カメラの切り欠きを含む）に対する割合です。`radius` は幅に対する割合です。使うときに、いまの画面の大きさと向きからピクセルにします（`SensorSpot`）。向き・解像度・表示サイズ・ナビゲーションバーの有無が変わっても、同じ場所を指します。

`sensor` が無いときは、アプリを開いたときに次の順で決めて保存します（`sensorSpot` コマンド）。どれもできなければ、0.0.5 までの値（`xPct`・`yPct`・`radiusDp`。アプリの表示領域に対する割合と dp）の円を使い、描画は残します。

1. 以前の画面で位置を変えていれば、その円を割合にする（画面が自然な向きのとき）
2. SystemUI の `AuthController` の dump の `udfpsBounds`（Shizuku）。`null` なら画面内センサーは無いので、以下は見ない
3. フレームワークの `config_udfps_sensor_props`
4. Xiaomi の `persist.vendor.sys.fp.fod.*`（Shizuku）

3 と 4 は、パネルの最大の解像度のピクセルです。

### 登録の画面

`SensorSpotActivity` は、全画面でセンサーの場所のタップ・ドラッグを受けます。大きさはピンチと −・＋ で変えます。ロック画面の上には出しません。

### 診断の記録

ログ（`lockscreen`）に、次のものを書きます（`LockScreenLog`）。

| 行 | 内容 |
| --- | --- |
| `shown …` | 画面とセンサーの円、円に重なるウィンドウの位置と、タッチを受けるか |
| `touch went below` | どのアイテムも受けず、下に通ったタッチ（場所は分からない） |
| `touch taken by …` | アイテムが受けたタッチと、センサーの中心からの距離 |
| `screen on` / `screen off` / `unlocked` | 画面とロックの変化 |

## 設定の保存

アプリの内部領域の `filesDir/3pino-works/widfull/settings.jsonc` に保存します。

アプリを起動すると、以前の版の `widfull-config.json` を一度だけコピーします。その後の起動で、新しい設定を読める場合は、元のファイルを削除します。移行するまで（コピーに失敗した場合を含む）は、以前の場所を読み書きします。

常駐サービスはアプリより先に動くことがあるため、読み書きのたびに `local/migration-state.json` を読んで場所を決めます。壊れた設定ファイルは、次に保存するときに `settings.jsonc.broken-<時刻>` として残します。

### 共有ストレージのコピー

全ファイルへのアクセスの許可があるときは、`/storage/emulated/0/.3pino-works/widfull/settings.jsonc` にコピーを置きます（Android 11 以降。tauri-kit の `tauri-plugin-shared-settings`）。アプリが使うのは内部領域のファイルで、両方を項目ごとにそろえます。比べ方は tauri-kit の README にあります。取り込む項目と値の確認は `ConfigStore.sharedSpec` で、設定の項目を足すときはここにも足します。

そろえるのは、画面が設定を読むとき（起動・画面に戻ったとき・保存の前）、保存した後、画面がオフになったときです。

### デバイスごとの値

Pinohub の「アプリの設定」は、このコピーを利用者のデバイスの間でそろえます。このデバイスだけの値は、コピーに入れません。

| 値 | 扱い |
| --- | --- |
| `udfpsCutout` | 設定ファイルに持ち、コピーから除く（`sharedSpec` の `exclude`） |
| ウィジェットの番号（`appWidgetId`） | 設定ファイルに持たず、`local/widgets.json` にアイテムの id ごとに持つ |

`local/widgets.json` が無いときは、設定ファイルにある番号を一度だけ取り込みます。番号はコピーを取り込む前に読むため、他のデバイスの番号は使いません。アイテムの id と `widgetProvider` が合うウィジェットがこのデバイスに無いアイテムは「未選択」で、編集画面で選びます。

## 権限と Shizuku

- Shizuku（`moe.shizuku.privileged.api`。Shizuku+ は `af.shizuku.plus.api`）は、tauri-kit の `tauri-plugin-shizuku` を通して使う（必須）。`ShizukuShell` で `settings` コマンドやシステム操作を shell 権限で実行する
- ホームの権限の一覧（app-kit-web の `SettingChecks`）は、足りないものを「修正」で付ける（設定画面へは案内しない）
- Shizuku の画面では、状態の確認と、コマンドの実行テストができる
