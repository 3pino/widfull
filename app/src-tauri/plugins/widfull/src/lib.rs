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
            {
                // Plugin setup runs before the webview exists, so no save can arrive while the
                // files are copied. A failure leaves everything on the old side (Kotlin reads the
                // record on each access) and is retried at the next start.
                if let Err(error) = migrate(_app) {
                    eprintln!("widfull: settings migration failed: {error}");
                }
                _api.register_android_plugin("dev.widfull.plugin", "WidfullPlugin")?;
            }
            Ok(())
        })
        .build()
}

/// Moves the settings to `filesDir/3pino-works/widfull/settings.jsonc`. The old files stay.
#[cfg(target_os = "android")]
fn migrate<R: Runtime>(app: &tauri::AppHandle<R>) -> Result<(), Box<dyn std::error::Error>> {
    use app_paths::{
        migrate::{migrate_files, ItemOutcome, MigrateItem},
        WorksHome,
    };
    use tauri::Manager;

    // Tauri's app data directory is Android's `dataDir`; the old files are in `filesDir`.
    let files = app.path().app_data_dir()?.join("files");
    let paths = WorksHome::from_android_files_dir(&files)?.app("widfull")?;
    let settings = MigrateItem::new(
        "settings",
        [
            files.join("widfull-config.json"),
            files.join("fullwid-config.json"),
        ],
        paths.settings_jsonc(),
    );
    for item in migrate_files(&paths, &[settings])?.items {
        if let ItemOutcome::Failed { message } = item.outcome {
            return Err(message.into());
        }
    }
    Ok(())
}
