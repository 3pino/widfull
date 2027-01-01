//! widfull's Android native plugin.
//! Commands go directly to Kotlin (`android/`).

use tauri::{
    plugin::{Builder, TauriPlugin},
    Runtime,
};

#[cfg(any(target_os = "android", test))]
mod cleanup;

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

/// Moves the settings to `filesDir/3pino-works/widfull/settings.jsonc`. A later start removes the old file.
#[cfg(target_os = "android")]
fn migrate<R: Runtime>(app: &tauri::AppHandle<R>) -> Result<(), Box<dyn std::error::Error>> {
    use app_paths::{
        migrate::{migrate_files, ItemOutcome, MigrateItem},
        old::{process_env, Earlier},
        WorksHome,
    };
    use tauri::Manager;

    // Tauri's app data directory is Android's `dataDir`; the old files are in `filesDir`.
    let data = app.path().app_data_dir()?;
    let files = data.join("files");
    let paths = WorksHome::from_android_files_dir(&files)?.app("widfull")?;
    let earlier = Earlier::read(&paths, "settings");
    let settings = MigrateItem::new(
        "settings",
        [files.join(cleanup::OLD_SETTINGS)],
        paths.settings_jsonc(),
    );
    for item in migrate_files(&paths, &[settings])?.items {
        if let ItemOutcome::Failed { message } = item.outcome {
            return Err(message.into());
        }
    }
    // A refusal means that it is not the time yet; a failure is tried again at the next start
    if cleanup::remove(&paths, earlier, &data, &process_env)
        .is_ok_and(|done| !done.failed.is_empty())
    {
        eprintln!("widfull: could not remove the old settings file");
    }
    Ok(())
}
