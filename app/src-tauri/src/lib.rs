use tauri_kit::{
    platform::{PlatformInfo, DEFAULT_GLOBAL_NAME},
    BuilderExt,
};

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let builder = tauri::Builder::default()
        .with_single_instance()
        .with_platform(DEFAULT_GLOBAL_NAME, &PlatformInfo::detect())
        .plugin(tauri_plugin_opener::init())
        .with_updater()
        .invoke_handler(tauri::generate_handler![tauri_kit::commands::open_devtools]);

    #[cfg(target_os = "android")]
    let builder = builder
        .plugin(tauri_plugin_widfull::init())
        .plugin(tauri_plugin_apk_updater::init())
        .plugin(tauri_plugin_haptics::init())
        .plugin(tauri_plugin_shizuku::init());

    builder
        .run(tauri::generate_context!())
        .expect("failed to start widfull");
}
