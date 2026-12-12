const COMMANDS: &[&str] = &[
    "status",
    "get_config",
    "set_config",
    "installed_apps",
    "bind_app_widget",
    "remove_app_widget",
    "open_permission_settings",
    "shizuku_status",
    "shizuku_request",
    "shizuku_grant_permissions",
    "open_shizuku",
    "test_lockscreen_preview",
    "run_action",
];

fn main() {
    tauri_plugin::Builder::new(COMMANDS)
        .android_path("android")
        .build();
}
