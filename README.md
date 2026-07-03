# ClipVault

A clipboard history manager with a custom keyboard (IME) integration for
Android, similar to Samsung Keyboard's clipboard tab.

## Open this project

Open the `ClipVault/` folder directly in Android Studio (File > Open). It will
sync Gradle automatically. Requires Android Studio with AGP 8.5+ support.

## Structure

- `data/` — Room entity (`ClipboardItem`), DAO, database, and `ClipboardRepository`
  (the single place retention policy — max item count, optional expiry — is enforced).
- `service/ClipboardListenerService` — foreground service listening for clipboard
  changes via `OnPrimaryClipChangedListener`. Started by the IME while it's active.
- `ime/ClipVaultKeyboardService` — the custom keyboard itself (`InputMethodService`).
  Has a toggle button that swaps between the standard keyboard and a clipboard
  history panel (RecyclerView), tap-to-paste.
- `ui/MainActivity` — full history browser + button to deep-link into Android's
  "enable keyboards" settings screen (required — there's no way to enable an IME
  programmatically).

## Known gaps in this scaffold (intentional — by design, not bugs)

1. **No QWERTY key layout yet.** `standard_keyboard_container` in
   `keyboard_view.xml` is an empty placeholder. You'll want to either hand-roll key
   rows or adapt an existing open layout (e.g. port logic from a Latin keyboard
   sample) and call `currentInputConnection.commitText(...)` per key.
2. **Image clipboard support is stubbed.** `ClipboardListenerService.handleClipChange()`
   only handles text/link content. Capturing images means reading `item.uri`,
   copying the bitmap into app-internal storage *before* the source app's URI
   grant expires, then storing the file path as `ClipboardItem.content` with
   `type = ClipType.IMAGE`.
3. **No settings screen for retention policy.** `ClipboardRepository.maxUnpinnedItems`
   and `defaultRetentionMillis` are hardcoded fields — wire these to
   DataStore/SharedPreferences and a settings UI.
4. **Android 10+ background clipboard restriction**: this app can only reliably
   read the clipboard while the IME is the focused input (i.e. while the user is
   actively typing/pasting somewhere). It is not a 24/7 background clipboard
   monitor — that's an OS-level privacy restriction, not a missing feature here.

## Suggested next steps

1. Build and run on a device/emulator, confirm `MainActivity` launches.
2. Enable the keyboard via the button (deep-links to system IME settings), then
   switch to it in any text field to confirm `onCreateInputView` renders.
3. Copy some text elsewhere on the device, switch to the ClipVault keyboard, tap
   the clipboard toggle — confirm it shows up (validates the listener service).
4. Flesh out the QWERTY layout, then image support, then settings.
