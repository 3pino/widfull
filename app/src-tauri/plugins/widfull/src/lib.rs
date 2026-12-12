//! widfull's Android native plugin.
//! Commands go directly to Kotlin (`android/`).

use tauri::{
    plugin::{Builder, TauriPlugin},
    Runtime,
};

pub fn init<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("widfull")
        .setup(|_app, _api| {
            #[cfg(target_os = "android")]
            _api.register_android_plugin("dev.widfull.plugin", "WidfullPlugin")?;
            Ok(())
        })
        .build()
}
