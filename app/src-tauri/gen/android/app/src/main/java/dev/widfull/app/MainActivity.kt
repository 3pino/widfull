package dev.widfull.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge

class MainActivity : TauriActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
  }

  override fun onNewIntent(intent: Intent) {
    // 後から読むプラグインのために残す: プロセスが終了した後に権限の通知を押すと、プラグインを読み込む前にここへ届く
    setIntent(intent)
    super.onNewIntent(intent)
  }
}
