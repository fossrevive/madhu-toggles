# Madhu Toggles

Minimal Tooler-style custom Quick Settings toggles app (`io.github.fossrevive.toggles`, `GPL-3.0-or-later`).

## Capabilities
- **8 Configurable Quick Settings Tile Slots**: `ToggleSlotTile1`..`ToggleSlotTile8` backed by `BaseCustomToggleTileService` and local JSON/SharedPreferences persistence.
- **Standard Mode (Zero Shizuku Prompt)**: `CAFFEINE`, `FLASHLIGHT`, `RINGER_MODE`, `AUTO_ROTATE`, `APP_LAUNCHER`, `SETTINGS_DEEPLINK`, and `CUSTOM_INTENT` never query or request Shizuku.
- **Shizuku Mode (Only When Requested)**: `PACKAGE_INSTALL_UNINSTALL` (local APK / SAF URI / `pm install-existing` & `pm uninstall --user 0`), `PACKAGE_FREEZE` (`pm enable` / `pm disable-user --user 0`), `SYSTEM_SETTING` (`settings put`/`get`), and `CUSTOM_SHELL` (ON/OFF/Probe), compatible with Shizuku, Shizuku-Next, and Porter.
- **Wrong-State Idempotency & Stealth Hygiene**: `IdempotentToggleRunner` probes state first and turns already-ON / already-OFF requests into clean `NO_OP` tile resyncs. Silent by default (`silent = true`), zero `INTERNET`, zero `AccessibilityService`, zero background polling daemons.
- **Backup & Feedback**: SAF JSON export/import and zero-permission In-App Suggestions Box (`mailto: fossrevive@proton.me`).

## Consuming `madhu-contract`
`madhu-contract` is mounted at `libs/madhu-contract` via Git submodule and Gradle `includeBuild("libs/madhu-contract")`.

## Static Verification
```bash
python tools/check_static_gates.py
python -m unittest discover -s tools -p "test_*.py" -v
```
