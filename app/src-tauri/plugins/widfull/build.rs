const COMMANDS: &[&str] = &[
    "status",
    "get_config",
    "set_config",
    "installed_apps",
    "shortcuts",
    "bind_app_widget",
    "remove_app_widget",
    "test_lockscreen_preview",
    "run_action",
    "sensor_spot",
    "pick_sensor_spot",
];

fn main() {
    tauri_plugin::Builder::new(COMMANDS)
        .android_path("android")
        .build();
}
