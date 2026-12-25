---
created_at: 2026-12-25
updated_at: 2026-12-25
topic: bilibili-lsposed-home-feed-empty
status: resolved
affected_modules: [LSPosed module, Bilibili com.bilibili.app.in, Gradle Android build, Vector Xposed runtime]
tags: [LSPosed, Xposed, Bilibili, Android, adb, RecyclerView, Gradle]
---

# Keep the Bilibili Homepage Feed Empty with LSPosed

## 1. Context & Problem
The goal is to keep Bilibili 首页 visible while removing its dynamically loaded recommendation videos. The installed app is `com.bilibili.app.in`, version `3.20.4`, on a rooted Android 14 phone. The module must not hide the homepage tab or change other tabs.

## 2. Pitfalls & Failed Attempts (Gotchas - DO NOT REPEAT)
- **Attempt**: Hook the homepage `RecyclerView` through `IndexFeedFragmentV2.getRecyclerView()` and force adapter `getItemCount()` to `0`.
  - **Failure Reason**: Static JADX showed the getter delegates to `Gx()`, but no runtime caller was proven. The adapter hook could miss the real adapter and could create inconsistent insert notifications.
- **Attempt**: Hook the callback with an exact `l(PegasusFeedResponse)` method and dereference `param.args[0]` without a guard.
  - **Failure Reason**: The target callback accepts a nullable response and explicitly checks `pegasusFeedResponse == null`. The hook needed null and argument-length guards to avoid a crash.
- **Attempt**: Enable the module while it injected into every Bilibili process.
  - **Failure Reason**: The module loaded in `:pushservice`, `:ijkservice`, and `:safemode` too. Bilibili showed repeated crashes, but the stack trace pointed to `com.tencent.bugly.CrashModule.init`, not this module. The broad process scope made diagnosis harder and increased risk.
- **Attempt**: Use normal Gradle with the default home directories.
  - **Failure Reason**: Gradle could not initialize native services or create `/Users/jooooody/.android/debug.keystore` in the sandbox. The project build must use writable `/tmp` locations.
- **Attempt**: Use `./gradlew`.
  - **Failure Reason**: The project has no Gradle wrapper. Use the installed `gradle` command through `build-local.sh` instead.
- **Attempt**: Treat runtime hook installation as proof that the homepage is empty.
  - **Failure Reason**: The phone entered Bilibili `SafeModeActivity`, then ADB disconnected. The normal homepage UI was not observed, so visible empty-feed behavior remains unverified on-device.

## 3. Decision & Verified Solution
- **Chosen Approach**: Hook the homepage-specific response callback before its body runs. Replace only `PegasusFeedResponse.items` with a new empty `ArrayList`. This keeps the homepage shell and navigation and makes the callback take its normal empty-items branch before `DB(...)` inserts feed cards.
- **Key Changes**:
  - `app/src/main/java/com/joooody/bililsposed/ModuleConstants.java` targets `com.bilibili.app.in` and the verified callback class `com.bilibili.pegasus.promo.index.IndexFeedFragmentV2$mIndexCallback$1`.
  - `app/src/main/java/com/joooody/bililsposed/BilibiliHomeEmptyHook.java` filters both `packageName` and `processName`, finds the verified response callback, checks arguments and response type, and clears only `items`.
  - `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/arrays.xml`, and `app/src/main/assets/xposed_init` define the LSPosed module, scope, and entry class.
  - `build-local.sh` sets `GRADLE_USER_HOME=/tmp/bili-lsposed-gradle` and a writable temporary `user.home` for sandbox builds.
- **Minimal Code / Command Reference**:
  ```java
  if (!TARGET_PACKAGE.equals(lpparam.packageName)
          || !TARGET_PACKAGE.equals(lpparam.processName)) {
      return;
  }

  XposedBridge.hookAllMethods(callbackClass, "l", new XC_MethodHook() {
      @Override
      protected void beforeHookedMethod(MethodHookParam param) {
          if (param.args.length == 0 || param.args[0] == null
                  || !FEED_RESPONSE_CLASS.equals(param.args[0].getClass().getName())) {
              return;
          }
          XposedHelpers.setObjectField(param.args[0], "items", new ArrayList<>());
      }
  });
  ```

  ```sh
  ./build-local.sh :app:assembleDebug --no-daemon -Duser.home=/tmp/bili-lsposed-home
  adb install -r /tmp/bili-lsposed-debug.apk
  adb shell su -c '/data/adb/lspd/cli modules enable com.joooody.bililsposed --json'
  adb shell su -c '/data/adb/lspd/cli scope add com.joooody.bililsposed com.bilibili.app.in/0 --json'
  ```

The module was built into `/tmp/bili-lsposed-debug.apk`, installed successfully, enabled, and scoped to Bilibili. Vector logs showed `BiliLsposed: home response hook installed`, proving module loading and callback installation. A temporary JVM harness verified non-empty item clearing, wrong-package isolation, null input safety, and wrong-type input safety. The normal homepage rendering was not verified because Bilibili crashed or entered SafeMode during device testing; the observed crash stack was in Bilibili's Bugly crash module.

## 4. Hard Constraints for Future AI
- **ALWAYS** preserve 首页 UI and navigation. Only clear homepage feed data.
- **ALWAYS** filter both `lpparam.packageName` and `lpparam.processName` so hooks do not run in Bilibili child processes.
- **ALWAYS** guard `param.args.length`, null response, and response class before changing `items`.
- **NEVER** claim the homepage is visibly empty unless the normal `MainActivityV2` homepage is observed after module activation.
- **NEVER** use a global adapter or shared response hook without proving that other tabs are unaffected.
- **NEVER** assume the Bilibili crash is caused by this module from a generic crash log. The recorded crash was `com.tencent.bugly.CrashModule.init(BL:30)` and had no module frame.
- **ALWAYS** use `/tmp` for Gradle caches and Android user-home data in this sandbox.
- **NEVER** run `qmd update` or `qmd embed`; the user owns the index.
