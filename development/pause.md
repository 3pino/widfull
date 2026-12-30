# 特定のアプリを開いている間の停止

最終更新: v0.0.6

Offsave の「一時停止するアプリ」を開いている間は、Widfull のユーザー補助サービスも無効になります。決済アプリなどは、どのアプリのユーザー補助が有効でも動かないためです。Widfull に設定はありません。

## 分担

| アプリ | すること |
| --- | --- |
| Offsave（v0.3.25 以降） | リストを持ち、前面のアプリを見て、自分のユーザー補助と一緒に Widfull のものを `enabled_accessibility_services` から外し、離れたら戻す |
| Widfull | 停止を受け取り、ユーザー補助の不足を Pinohub に返さない |

- リストは Widfull に渡しません。
- 同じ設定を書き換えるのは Offsave だけです（2 つのアプリが書き換えると、片方の項目が消えることがある）。
- Offsave は、Widfull の署名（3pino/works の `apps.json`）が合うときだけ外します。
- Offsave が無い・一時停止が使えない・リストが空なら、Widfull は変わりません。

## Offsave からの呼び出し（`content://dev.widfull.app.pause`）

| method | 内容 |
| --- | --- |
| `pause` | 権限の一覧（`PermissionWatch`）からユーザー補助を一時的に除く |
| `resume` | 戻す |

呼べるのは、署名の合う Offsave と shell だけです。`resume` が届かなくても、ユーザー補助サービスがつながり直せば戻ります。
