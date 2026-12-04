# Selfie

App to be used with the "Selfie Mirror", it is made to be used in a tablet.

Allows to take pictures with the available cameras and resolutions.

Select a main screen image to show.

Select a border image to be added to the taken picture as a decoration, it does
not have to be a border, it can be any type of image with some part that is
transparent so the picture taken by the camera can be seen.

Printing support with several templates for the mode of printing.

## Building

```sh
JAVA_HOME=/opt/android-studio/jbr ./gradlew assembleRelease
```

The .apk file is at

`app/build/outputs/apk/release/`

## TODO

- [ ] Add support for use of frontal camera.

- [ ] Probably should update the color theme, think about this.

- [ ] Add toggle for accessing config screen with a pasword, numbers only, ensure there is a way of resetting it.

- [ ] Allow to change the number of taps to enter the config screen, minimum 1.

- [ ] Refactor to allow the use of different languages, move all user facing text to use this system.

- [ ] Add support for other languages, began with english and portugues

- [ ] Add option to go back to welcome screen automatically, allow to set the time.

- [ ] Go through the app and ensure all error toast have their text visible, wrap it if it do not fit, increase the time they are show to 5 seconds more than now

- [x] Change default rotation to portrait

- [ ] Add option to cover or crop cover image like in decoration

- [ ] Add metadata to the pictures and the pdf saved, see normal options, the config used, author

- [ ] **Reflection on hidden APIs.** `PrinterInfoHelper.getPrintServices` and
   `Settings.Secure.getString("enabled_print_services")` (`:288-345`) use hidden APIs /
   restricted settings. They are wrapped in `try/catch`, so the failure mode is "no
   printer list", not a crash — but this can break with any OS update and should not be
   on the critical path. Keep it inside the printer config screen only (it is).

   Get ride of the printer connection part, it do nothing in the app itself.

## Made for use of

[Instagram Mimbi](https://www.instagram.com/mimbi_glitterbar)

WhatsApp: 343-5362802

---

## Vendored Material Icons

The dependency `androidx.compose.material:material-icons-extended` was dropped to improve build times and decrease debug build sizes.
The following icons were vendored locally into `app/src/main/java/ar/mimbi/selfie/ui/icons/AppIcons.kt`:

### Vendored Icons List
- **ArrowBack** (`AutoMirrored.Filled.ArrowBack`)
- **Add** (`Icons.Default.Add`)
- **CheckCircle** (`Icons.Default.CheckCircle`)
- **Delete** (`Icons.Default.Delete`)
- **Info** (`Icons.Default.Info`)
- **MoreVert** (`Icons.Default.MoreVert`)
- **Print** (`Icons.Default.Print`)
- **Refresh** (`Icons.Default.Refresh`)
- **Settings** (`Icons.Default.Settings`)
- **Check** (`Icons.Default.Check`)
- **Close** (`Icons.Default.Close`)
- **Save** (`Icons.Default.Save`)
- **ContentCopy** (`Icons.Default.ContentCopy`)

- **Original Library Version:** `1.7.8` (`androidx.compose.material:material-icons-extended:1.7.8`)
- **Date Vendored:** 2026-11-20

### How to Add or Update Icons
- **Location of Icons:** `app/src/main/java/ar/mimbi/selfie/ui/icons/AppIcons.kt`
- **Upstream Source:** [Google Material Symbols & Icons](https://fonts.google.com/icons) or standard AndroidX Compose Material Icons source definitions (`androidx.compose.material:material-icons-core` / `material-icons-extended`).
- **To add a new icon:**
  1. Find the desired Material Icon vector path data or SVG.
  2. Add a new `val <IconName>: ImageVector` property to `AppIcons` in `AppIcons.kt` using `ImageVector.Builder` (24x24 dp / viewport) with `path(fill = SolidColor(Color.Black))`.
  3. Reference the icon in your Composable as `AppIcons.<IconName>`.

