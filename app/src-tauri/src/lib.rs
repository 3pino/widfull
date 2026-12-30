use tauri_kit::{
    platform::{PlatformInfo, DEFAULT_GLOBAL_NAME},
    BuilderExt,
};
use tauri_plugin_diag::DiagConfig;

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let diag = DiagConfig::new("widfull", "Widfull", env!("CARGO_PKG_VERSION"));
    let builder = tauri::Builder::default()
        .with_single_instance()
        .with_platform(DEFAULT_GLOBAL_NAME, &PlatformInfo::detect())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_diag::init(diag))
        .plugin(tauri_plugin_theme::init("widfull"))
        .invoke_handler(tauri::generate_handler![tauri_kit::commands::open_devtools]);

    #[cfg(target_os = "android")]
    let builder = builder
        // Saves before an update replaces the app and restores the screen at the next start (after single-instance)
        .plugin(tauri_plugin_update_restart::init("widfull"))
        .plugin(tauri_plugin_widfull::init())
        .plugin(tauri_plugin_apk_updater::init())
        .plugin(tauri_plugin_haptics::init())
        .plugin(tauri_plugin_shizuku::init());

    builder
        .run(tauri::generate_context!())
        .expect("failed to start widfull");
}
