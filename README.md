# Selfie

App to be used with the "Selfie Mirror", it is made to be used in a tablet.

Allows to take pictures with the available cameras and resolutions.

Select a main screen image to show.

Select a border image to be added to the taken picture as a decoration, it does
not have to be a border, it can be any type of image with some part that is
transparent so the picture taken by the camera can be seen.

Printing support with several templates for the mode of printing.

## Building

The .apk file is at

`app/build/outputs/apk/release/`

Without signing credentials the release build falls back to the debug key, which
is fine for local testing but cannot be published or used to upgrade a
production install.

### Release signing with KeePassXC

```sh
KEEPASS_DB=~/Documents/other/Security/Passwords.kdbx scripts/build-release.sh
```

`KEEPASS_ENTRY` defaults to `Study/selfie-release` and `KEEPASS_ATTACHMENT` to
`release.jks`; override them if your entry is named differently. Entry paths are
relative to the database root group, so omit the `Root/` prefix shown in the
KeePassXC GUI.

The script prompts for the database password once, exports the attachment to a
private temp file, runs `assembleRelease`, and removes the temp file on exit.
Any gradle tasks can be passed instead of the default `assembleRelease`.

For CI, export `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`,
`RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` instead; the script then skips
KeePassXC.

## TODO

- [ ] Add support for use of frontal camera.

- [ ] Probably should update the color theme, think about this.

- [ ] Add toggle for accessing config screen with a pasword, numbers only, ensure there is a way of resetting it.

- [ ] Add an option to directly send to print only one copy without user input, just a toast indicating that it was send

- [ ] Allow to change the number of taps to enter the config screen, minimum 1.

- [ ] Refactor to allow the use of different languages, move all user facing text to use this system.

- [ ] Add support for other languages, began with english and portugues

- [ ] Add option to go back to welcome screen automatically, allow to set the time.

- [ ] Add option to cover or crop cover image like in decoration

- [x] Add metadata to the pictures and the pdf saved, see normal options, the config used, author

- [x] Change the default "Vista previa" to "Rellenar"

- [x] In version, if the tag do not point to the current commit, do not show the tag, only the commit

- [x] Manually move "Rellenar" from "Vista previa" to be the first option.

- [x] Show the full image in the previews of the print queue, do not deform them, just leave empty space if they are not of the aspect ratio of the miniature

- [x] Show the name of the actual file in the config screen, can show a uri path, but do not show some random number

- [x] the print template keep changing on its own, in print queue it reports template 3, in the template selection screen, show template 1 selected, when sending to print, the template 3 is used, so the selection of template is lying

- [ ] Add to the config screen the following
Author / Organization Name: Add an author field to AppConfig so owners can customize the author name in app settings.
Event / Session Label: Optionally allow adding an event title embedded into photo descriptions and PDF subjects.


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
