# Quest Hz (Quest 2)

**Not built or tested.** Expect you may need a fix on the first build.

## Build (pick one)
- **GitHub, nothing to install:** create a repository, upload the contents of this folder
  (make sure `.github/workflows/build.yml` is there; hidden folders are easy to miss),
  open Actions, run "Build APK", download the `QuestHz-apk` artifact and unzip it.
- **Android Studio:** open the folder, then Build > Build APK(s).
  The APK is in `app/build/outputs/apk/debug/`.

## Install
Connect the headset by USB, allow debugging, then drag the APK into SideQuest
(or `adb install -r app-debug.apk`). Open it from Library > Unknown Sources.

## Pair (once)
1. Join Wi-Fi. In Quest Hz press **Open settings**.
2. Turn **Wireless debugging** on, then tap the words to open it.
3. Tap **Pair device with pairing code**. Keep it open.
4. Enter the code and port (after the colon) in Quest Hz, press **Pair**.
5. Press **Apply**. If it can't connect, enter the port from the main
   Wireless debugging screen (different from the pairing port).

If your software blocks that screen, this app can't connect on its own.

## Notes
- A reboot clears the rate and may turn Wireless debugging off. Turn it on and Apply again.
- "Verified" means the property was stored, not that the display changed. Games may override it,
  and newer firmware may ignore it. Check with OVR Metrics Tool.
- Low Hz can flicker and cause headaches or nausea. Press Reset or restart if it does.
- Turn Wireless debugging off when you're done; it is a powerful access route.
- A GitHub rebuild has a new signing key: uninstall the old app first, then pair again.
