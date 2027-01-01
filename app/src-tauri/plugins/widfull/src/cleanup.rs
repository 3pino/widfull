//! Removes the settings file of the versions before the unified folder, at a start after the one which moved it.
//! The conditions which hold for every file are `app_paths::old`'s.

use std::ffi::OsString;
use std::path::Path;

use app_paths::old::{self, Earlier, Item, Places, Refused, Removed};
use app_paths::AppPaths;

/// In `filesDir`
pub const OLD_SETTINGS: &str = "widfull-config.json";

/// `data`: Android's `dataDir`. `earlier`: asked before this run's move.
pub fn remove(
    paths: &AppPaths,
    earlier: Earlier,
    data: &Path,
    env: &dyn Fn(&str) -> Option<OsString>,
) -> Result<Removed, Refused> {
    let files = data.join("files");
    // The old file stands in for the settings until they can be read
    let ready = std::fs::read(paths.settings_jsonc()).is_ok_and(|bytes| {
        app_paths::jsonc::parse::<serde_json::Map<String, serde_json::Value>>(&bytes).is_ok()
    });
    let places = Places {
        app: paths,
        earlier,
        home: data,
        overrides: &[],
        env,
    };
    old::remove(
        &places,
        &[Item::file(&files, files.join(OLD_SETTINGS), ready)],
    )
}

#[cfg(test)]
mod tests {
    use super::*;
    use app_paths::WorksHome;
    use std::fs;
    use std::path::PathBuf;

    struct Data {
        dir: PathBuf,
        paths: AppPaths,
    }

    impl Drop for Data {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.dir);
        }
    }

    impl Data {
        /// A `dataDir` whose settings an earlier start moved
        fn moved(name: &str) -> Self {
            let dir = std::env::temp_dir().join(format!("widfull-{name}-{}", std::process::id()));
            let _ = fs::remove_dir_all(&dir);
            let paths = WorksHome::from_android_files_dir(dir.join("files"))
                .unwrap()
                .app("widfull")
                .unwrap();
            let data = Self { dir, paths };
            write(&data.old(), "{}");
            write(&data.paths.settings_jsonc(), "{}");
            data.record();
            data
        }

        fn old(&self) -> PathBuf {
            self.dir.join("files").join(OLD_SETTINGS)
        }

        fn record(&self) {
            write(
                &self.paths.migration_state_json(),
                r#"{"schemaVersion":1,"migratedIds":["settings"]}"#,
            );
        }

        fn earlier(&self) -> Earlier {
            Earlier::read(&self.paths, "settings")
        }

        fn remove(&self) -> Result<Removed, Refused> {
            remove(&self.paths, self.earlier(), &self.dir, &|_| None)
        }
    }

    fn write(path: &Path, text: &str) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, text).unwrap();
    }

    #[test]
    fn the_start_after_the_move_removes_the_old_file() {
        let data = Data::moved("removes");
        assert_eq!(data.remove().unwrap().removed, 1);
        assert!(!data.old().exists());
        assert!(data.paths.settings_jsonc().is_file());
        assert_eq!(data.remove().unwrap(), Removed::default());
    }

    #[test]
    fn nothing_goes_in_the_run_which_moves() {
        let data = Data::moved("moving");
        fs::remove_file(data.paths.migration_state_json()).unwrap();
        let earlier = data.earlier();
        data.record();
        let done = remove(&data.paths, earlier, &data.dir, &|_| None);
        assert_eq!(done, Err(Refused::NotMoved));
        assert!(data.old().is_file());
    }

    #[test]
    fn the_old_file_stays_while_the_settings_cannot_be_read() {
        let data = Data::moved("broken");
        fs::write(data.paths.settings_jsonc(), "{ broken").unwrap();
        assert_eq!(data.remove().unwrap().left, 1);
        fs::remove_file(data.paths.settings_jsonc()).unwrap();
        assert_eq!(data.remove().unwrap().left, 1);
        assert!(data.old().is_file());
    }

    #[test]
    fn nothing_goes_while_the_unified_folder_is_replaced() {
        let data = Data::moved("replaced");
        let env = |name: &str| (name == "THREEPINO_WORKS_HOME").then(|| "elsewhere".into());
        let done = remove(&data.paths, data.earlier(), &data.dir, &env);
        assert_eq!(done, Err(Refused::Replaced));
        assert!(data.old().is_file());
    }

    #[test]
    fn nothing_goes_outside_the_data_folder() {
        let data = Data::moved("outside");
        let other = data.dir.join("other");
        fs::create_dir(&other).unwrap();
        let done = remove(&data.paths, data.earlier(), &other, &|_| None);
        assert_eq!(done, Err(Refused::OutsideHome));
        assert!(data.old().is_file());
    }

    #[cfg(unix)]
    #[test]
    fn a_link_stays() {
        let data = Data::moved("link");
        let target = data.dir.join("target.json");
        fs::rename(data.old(), &target).unwrap();
        std::os::unix::fs::symlink(&target, data.old()).unwrap();
        assert_eq!(data.remove().unwrap().left, 1);
        assert!(target.is_file() && data.old().symlink_metadata().is_ok());
    }

    #[cfg(unix)]
    #[test]
    fn what_cannot_be_removed_goes_at_a_later_start() {
        use std::os::unix::fs::PermissionsExt;
        let data = Data::moved("held");
        let files = data.dir.join("files");
        fs::set_permissions(&files, fs::Permissions::from_mode(0o500)).unwrap();
        let done = data.remove();
        fs::set_permissions(&files, fs::Permissions::from_mode(0o700)).unwrap();
        assert_eq!(done.unwrap().failed.len(), 1);
        assert!(data.old().is_file());
        assert_eq!(data.remove().unwrap().removed, 1);
    }
}
