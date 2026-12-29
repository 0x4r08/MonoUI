# Android CLI Command Reference

Condensed from Google `android/skills` `devtools/android-cli/SKILL.md` (see
`../../EXTERNAL_SOURCES.md` for commit SHA and license). Use `android help COMMAND`
for version-specific flags.

## Root usage

```text
Usage: android [-Vhv] [--sdk=PARAM] [COMMAND]
  -h, --help       Show help for the specified command
      --sdk=PARAM  Path to the Android SDK
  -v, --verbose    Enable verbose output
  -V, --version    Print version information
```

Commands: `analyze`, `auth`, `build`, `completion`, `create`, `describe`, `docs`,
`emulator`, `help`, `input`, `layout`, `run`, `screen`, `sdk`, `skills`, `update`.

## SDK management

| Command | Effect |
|---|---|
| `android sdk list --all` | List installed and available SDK packages |
| `android sdk install platforms/android-36` | Install a specific platform |
| `android sdk install platforms/android-30@2 platforms/android-34` | Install multiple pinned packages |
| `android sdk update` | Update installed packages |
| `android sdk remove platforms/android-30` | Remove a package |

MonoUI uses `compileSdk = 36`, `targetSdk = 36`, `minSdk = 31`, Java 17.

## Project creation (do not run against MonoUI)

`android create empty-activity --name="My App" --output=./my-app`

## Device inspection

`android layout` returns a JSON tree of UI elements. Properties include `package`,
`text`, `resource-id`, `content-desc`, `interactions` (`CHECKABLE`, `CLICKABLE`,
`FOCUSABLE`, `SCROLLABLE`, `LONG-CLICKABLE`, `PASSWORD`), `state` (`CHECKED`,
`FOCUSED`, `SELECTED`), `bounds`, `center`, `off-screen`, `hidden`, and `disabled`.
By default only elements with content/interactions/state are returned; `--full`
returns all elements.

`android screen capture -o PATH` writes a PNG. `android screen capture --annotate -o PATH`
adds numbered boxes; `android screen resolve --screenshot PATH --string "#3"` returns
the coordinates of region 3. Example:

```bash
android screen capture --annotate -o /tmp/monoui-qa/annotated.png
adb shell input tap $(android screen resolve --screenshot /tmp/monoui-qa/annotated.png --string "#3")
```

Examples:
- `adb shell input tap 152 23`
- `adb shell input swipe 250 400 250 200 500`
- `adb shell input text 'Hello%sworld'`
- `adb shell input keyevent 66` (Enter)

Always confirm a text field is `FOCUSED` before typing. When an element is
`SCROLLABLE`, scroll it to reveal missing nodes. Wait and re-run `layout` after
slow content loads.

## Journey testing contract

A journey is an ordered list of action elements evaluated sequentially by
inspecting `android layout` and `android screen` output.

- Perform actions that specify a UI interaction and verify no crash.
- Check/verify actions inspect the current screen without interaction.
- A single failed action fails the journey; report commands, screenshots,
  PASS/FAIL status, and comments.
- Do not reinterpret the journey text; execute each step independently.

Suggested report format:

```markdown
# Journey: NAME
## Results
### Action: Click the blue button ✅
- Commands:
  - `adb shell input tap 45 920`
- Comment: detail
```

## APK and emulator commands

- `android run` deploys and launches an APK; inspect `android run --help`.
- `android emulator` manages AVDs; inspect `android emulator --help`.
- `android analyze` inspects AAB/APK/JAR/AAR artifacts; inspect `android analyze --help`.
- `android docs search "..."` searches the Android Knowledge Base for up-to-date APIs.
- `android update` updates the CLI itself.

## MonoUI QA note

The project's deterministic device verification remains
`bash scripts/verify_device.sh`. Use Android CLI only as a complementary
inspection/UI automation layer, never as a source generator for this repo.
