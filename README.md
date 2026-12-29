# Bose Panel

LSPosed module that adds a gear next to the (i) in the ColorOS Bluetooth list.
It only appears on connected Bose headphones and opens their settings.

![The gear next to the Bose earbuds in the Bluetooth list](docs/bluetooth-list.png)

| Modes and battery | Name and color | Equalizer | Controls |
|---|---|---|---|
| ![Battery, modes, immersive audio and multipoint](docs/panel.png) | ![Renaming the earbuds and choosing their color](docs/customize.png) | ![Equalizer with presets and three bands](docs/equalizer.png) | ![Shortcuts, auto pause, touch controls and voice prompts](docs/controls.png) |

- **Sound:** noise cancellation, immersive audio, equalizer and self voice.
- **Modes:** switch between them and choose the favorites to cycle through on the headphones.
- **Multipoint:** see, connect and disconnect the other devices.
- **Controls:** shortcuts, touch controls, auto pause and auto answer.
- **Live updates:** changes made on the headphones appear right away.
- **Languages:** 77, following the system language.

What you see depends on what your headphones support.

## Build and install

```bash
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. In LSPosed, enable **Bose Panel** with the scopes `com.oplus.wirelesssettings` and `com.android.settings`.
2. Restart the phone, or force stop both apps.
3. Tap the gear next to your headphones and grant the "Nearby devices" permission.

The app has no launcher icon. You can also open it from the module's settings in LSPosed, without going through the hook.

## If the gear doesn't appear

```bash
adb logcat -d | grep BosePanel
```

The log messages are in Italian:

- No lines: the module isn't enabled or the scope is wrong.
- `metodi agganciati` (methods hooked) but no `righe Bluetooth` (Bluetooth rows): the list doesn't use AndroidX preferences.
- `icona (i) non trovata` ((i) icon not found): the log contains the structure of the row, without device names.

## Structure

| Folder | Contents |
|---|---|
| `hook/` | Code that runs inside Settings: list, gear, system actions |
| `bmap/` | Bose protocol: packets, RFCOMM connection, state |
| `ui/` | Compose screen, Material 3 Expressive |

There is no per-model feature table: when it opens, the app queries the headphones and shows only
the sections they respond to. The message formats follow the public documentation of
[bosectl](https://github.com/aaronsb/bosectl).

The app follows the system language. The strings are in `app/src/main/res/values*/strings.xml`: English is the base
(`values/`) and is used for any missing language. A new string must be added to every folder.

The bundled font is [Google Sans Flex](https://github.com/googlefonts/googlesans-flex), licensed under the SIL Open Font License 1.1.
`install.sh` builds, installs, and saves logs and screenshots in `build/`.
