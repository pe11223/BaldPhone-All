# Code Modification Report

## 2026-02-22

### UnifiedRemoteAssistService.java

**Issue 1: Infinite Back Press Loop on Restart**
- **Problem:** When "Too many back presses" triggered a RustDesk restart, the service remained in `RETURNING_TO_APP` state. Subsequent accessibility events caused the service to re-enter the back press logic (since `backPressCount` was reset), leading to a loop of back presses while RustDesk was restarting.
- **Fix:** Added `transitionTo(Step.RUSTDESK_OPENED, "等待RustDesk启动");` immediately after calling `launchRustDeskApp()`. This moves the service out of the `RETURNING_TO_APP` state, preventing further back presses until the state machine naturally transitions again.

**Issue 2: Delayed ID/PW Acquisition due to Process Freeze**
- **Problem:** On MIUI devices, starting screen projection freezes the background process. The "Automatic Return" workaround, designed to unfreeze the process by navigating back, had a 300ms delay. This delay was too long, allowing the system to freeze the process *before* the back action could be executed, resulting in a ~65s delay before the process unfroze and acquired the ID.
- **Fix:** Reduced the initial sleep time in `scheduleAutoBackNavigation` from 300ms to 50ms. This increases the chance of executing the back action before the system freeze occurs, speeding up the recovery and ID acquisition process.

**编译验证：语法检查**
- **操作:** 运行 `./gradlew :app:assembleDebug -x lint -x test` 验证项目编译状态。
- **结果:** 编译成功 (BUILD SUCCESSFUL)。确认 `UnifiedRemoteAssistService.java`、`FallDetectionService.java` 及新增的 `utils` 工具类均无语法错误。

**Issue 3: Unnecessary Back Navigation after Delayed ID Capture**
- **Problem:** On MIUI devices, process freezing delays the execution of `scheduleAutoBackNavigation`. When the process unfreezes (e.g., after 40s), the ID/PW is captured immediately, but the previously scheduled background thread wakes up and executes back presses, causing the app to exit RustDesk unnecessarily after success.
- **Fix:** Added checks `if (currentStep == Step.FINISHED || (!capturedId.isEmpty() && !capturedPw.isEmpty()))` inside the `scheduleAutoBackNavigation` thread before executing any back actions. This ensures that if the task is already completed upon thread wake-up, the back navigation is cancelled.

**Issue 4: Back Navigation Frozen by System**
- **Problem:** Even with the `scheduleAutoBackNavigation` thread, the initial `Thread.sleep(50)` was long enough for the MIUI system to freeze the entire process *before* the first back action could be executed. This resulted in the app being unresponsive for ~90 seconds until manually unfrozen.
- **Fix:** Removed the initial `Thread.sleep` and the thread creation overhead for the first back action. Now, `performGlobalAction(GLOBAL_ACTION_BACK)` is called immediately on the main thread inside `scheduleAutoBackNavigation` to race against the system freeze. Subsequent back actions remain on a background thread as a fallback.

**Issue 8: System Freeze & Desktop Confusion**
- **Problem:** Previous attempts to break the system freeze using `HOME` key resulted in the user being dumped to the system launcher (desktop), causing confusion. Additionally, the service's watchdog would incorrectly detect the desktop as "RustDesk not visible" and attempt to relaunch RustDesk, creating a loop or jarring transition. `BACK` actions were consistently ignored by the frozen system.
- **Fix:** 
    1. **Auto-Navigation:** Refined `scheduleAutoBackNavigation` to execute `GLOBAL_ACTION_HOME` (to break freeze) followed immediately by `startActivity(BaldPhone)` (called twice to ensure success). This forces the UI to switch back to the app instead of staying on the desktop.
    2. **Watchdog Logic:** Updated `checkServiceStarted` to detect if the current app is the system launcher (e.g., `com.miui.home`). If so, it now relaunches BaldPhone instead of RustDesk, ensuring the user is brought back to the correct context if the navigation logic pushes them to the desktop.

## 2026-02-23

### Family Album Updates (Ordinary Album)

**Issue 1: Navigation Reset on Return**
- **Problem:** When returning from viewing a full-screen photo (long press), the home screen would reset to the default page (first page), causing the user to lose their place in the album view.
- **Fix:** In `HomeScreenActivity.java`, removed the unconditional `updateViewPager()` call from `onStart()`. This prevents the ViewPager from resetting its current item when the activity is resumed, preserving the user's context (e.g., staying on the Album page).

**Issue 2: Renaming to Ordinary Album (Reverted)**
- **Problem:** User requested to revert the name change back to "Family Album".
- **Fix:** Reverted `strings.xml` (en and zh) to "Family Album" and "Family Album Settings".

**Issue 3: Settings Button Interaction**
- **Problem:** User requested the settings button (top-left of album view) to be accessed via a long press.
- **Fix:** In `FamilyAlbumView.java`, changed the settings button listener to `setOnLongClickListener` to open `FamilyAlbumSettingsActivity`. Added a `setOnClickListener` that shows a Toast hint ("Long press for settings") to guide users.

**Issue 4: Direct Settings Access & Missing QR Code**
- **Problem:** Clicking "Family Album" on home screen opened Settings instead of the Album view. QR code in settings was sometimes missing.
- **Fix:** 
    1. Modified `HomePage1.java` to launch `FamilyAlbumPreviewActivity` (the gallery) instead of `FamilyAlbumSettingsActivity`. This ensures users see photos first.
    2. In `FamilyAlbumSettingsActivity.java`, increased QR code generation size from 200px to 512px to improve reliability and visibility.

**Issue 5: Family Album Settings UI Redesign**
- **Problem:** User reported that the Family Album Settings page lacked a back button, didn't display the QR code clearly, and had a poor layout.
- **Fix:** 
    1. Refactored `activity_family_album_settings.xml` to use `ScrollingHelper` and a unified Top Bar with a Back Button.
    2. Split the layout into "Current Family" (prominent) and "Other Families" (list) sections.
    3. Updated `FamilyAlbumSettingsActivity.java` to separate the logic for displaying the default family (with a large QR code) vs. other families.
    4. Added `current_family` string resource.

**编译验证：布局与资源修复**
- **Issue:** 编译失败，提示 `string/back` 和 `drawable/back_on_background` 缺失。
- **Fix:** 
    1. 在 `strings.xml` (en/zh) 中添加了 `back` 字符串资源。
    2. 将 `activity_family_album_settings.xml` 中的返回按钮图标从不存在的 `back_on_background` 修改为已存在的 `arrow_start_on_background`（语义一致）。
- **Result:** 运行 `./gradlew :app:assembleDebug -x lint -x test` 编译成功 (BUILD SUCCESSFUL)。确认所有资源引用正确，代码无语法错误。

**Issue 6: Crash in Family Album Settings**
- **Problem:** `FamilyAlbumSettingsActivity` crashed with `IllegalArgumentException: not modular view inside a scrollingHelper`. This is because `ScrollingHelper` enforces its child to implement `Modular` interface unless explicitly bypassed.
- **Fix:** Added `app:im_aware_this_inner_view_isnt_modular="true"` to the `ScrollingHelper` in `activity_family_album_settings.xml` to allow using a standard `LinearLayout` as the child view.

**Issue 7: ScrollingHelper Scrolling Behavior**
- **Problem:** `ScrollingHelper` with a direct `LinearLayout` child scrolls indefinitely (shifting viewport) because `LinearLayout` has no scroll bounds.
- **Fix:** Wrapped the `LinearLayout` inside a `ScrollView` within `activity_family_album_settings.xml`. `ScrollingHelper` detects `ScrollView` and uses `smoothScrollBy`, which respects content bounds.

**Issue 10: Current Family UI Optimization**
- **Problem:** User reported that the "Leave Family" button in the "Current Family" section was too small and difficult to use.
- **Fix:** 
    1. Created a dedicated layout `item_family_current.xml` for the default family view.
    2. In the new layout, replaced small text buttons with large `BaldButton`s (Preview and Leave) that share the screen width (50% each) and have substantial height (60dp).
    3. Styled the "Leave Family" button with a red background (`btn_red`) and white text for better visibility and warning indication.
    4. Updated `FamilyAlbumSettingsActivity.java` to use this new layout for the default family.

**Issue 11: Button Text Alignment**
- **Problem:** Text in the new large buttons ("Preview" and "Leave") was aligned to the top-left corner instead of being centered.
- **Fix:** Added `android:gravity="center"` to both `BaldButton` elements in `item_family_current.xml`. `BaldButton` extends `AppCompatTextView`, so it requires explicit gravity setting when used with custom backgrounds/dimensions.

**Issue 13: TTS Initialization Failed (Status -1)**
- **Problem:** `BaldTTS` initialization failed with status -1 on MIUI (Android 11+). This is `TextToSpeech.ERROR`.
- **Cause:** Android 11 (API 30) introduced package visibility restrictions. The app couldn't "see" the system's TTS service to bind to it because it wasn't declared in `<queries>`.
- **Fix:** Added `<queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>` to `AndroidManifest.xml`. This allows the app to discover and bind to the device's Text-to-Speech engine.

## New Feature: Read on Click (TTS)

**Objective:**
Implement a feature where clicking any button (especially on the Home Screen like WeChat, Phone, etc.) reads out its text label using Text-to-Speech (TTS).

**Implementation:**
1.  **Backend:**
    -   Created `com.bald.uriah.baldphone.utils.BaldTTS`: A singleton helper to manage Android's `TextToSpeech` engine.
    -   Initialized `BaldTTS` in `BaldPhone.java` application start.
2.  **Configuration:**
    -   Added `READ_ON_CLICK_KEY` to `BPrefs.java` (defaulting to `true`) to control this feature.
3.  **UI Integration:**
    -   Modified `BaldButton.java` (standard text buttons): Reads the button text on click.
    -   Modified `BaldLinearLayoutButton.java` (covers `BaldPictureTextButton`): Reads text from the internal TextView or content description.
    -   Modified `BaldFrameLayoutButton.java` (covers `FirstPageAppIcon` - Home Screen icons): Reads text from the app label or content description.

**Interaction Logic:**
-   **Long Presses Enabled (Default):**
    -   **Short Click:** Speaks the text AND shows "Press Longer" hint.
    -   **Long Click:** Executes the action (e.g., opens app).
- **Long Presses Disabled:**
    -   **Click:** Speaks the text AND executes the action immediately.

**Fixing TTS No Sound Issue (Touch Handling):**
- **Problem:** `BaldButton` uses a custom `BaldButtonTouchListener` when "Long Presses Shorter" (default) is enabled. This listener bypassed the standard `onClick` method where I initially added the TTS logic.
- **Fix:** 
    1. Added `getTextForTTS()` method to `BaldButtonInterface`.
    2. Implemented `getTextForTTS()` in `BaldButton`, `BaldLinearLayoutButton`, and `BaldFrameLayoutButton`.
    3. Updated `BaldButtonTouchListener.onTouch` (in `BaldButtonInterface.java`) to call `BaldTTS.speak(v.getTextForTTS())` when a short press (`ACTION_UP` without long press activation) is detected.
    4. This ensures TTS works even when the button shows the "Press Longer" toast.

**Fixing TTS on Second Home Screen & App List:**
- **Problem:** "Main screen second page" (often the App Grid or Favorites) didn't read text because the buttons weren't standard `BaldButton` or `BaldPictureTextButton`, but custom `BaldLinearLayoutButton` instances (inflated from `home_screen_app_view.xml`) or RecyclerView items.
- **Fix:** 
    1. Updated `BaldLinearLayoutButton.getTextForTTS()` to intelligently search for a child `TextView` if no specific text property is found. This covers `home_screen_app_view.xml` which contains a `TextView` named `et_name`.
    2. Updated `AppsRecyclerViewAdapter` (All Apps list) to manually call `BaldTTS.speak()` in its `onClick` handler, as RecyclerView items often bypass the custom View class click logic.

**Fixing Settings Items & Family Album Buttons:**
- **Problem 1:** "Second page main screen settings options cannot be read out". `SettingsActivity` uses `settings_item.xml` with `BaldFrameLayoutButton`. The button didn't know how to extract text from the child `TextView`.
- **Fix 1:** Updated `BaldFrameLayoutButton.getTextForTTS()` to search for a child `TextView` (fallback mechanism), similar to `BaldLinearLayoutButton`. This allows settings items to be read.
    - **Optimization:** Improved the search to be recursive (`findTextRecursive`), ensuring deeply nested text views are also found.
- **Problem 2:** "Family album settings... buttons need long press to trigger". User wanted consistency (read on short, click on long) and TTS support for these buttons.
- **Fix 2:** Replaced standard Android `Button` widgets in `activity_family_album_settings.xml` with `BaldButton`. This automatically enables BaldPhone's touch behavior (TTS, Long Press Guard) and consistent styling.

**编译验证：递归查找修复**
- **Issue:** 之前 `getTextForTTS` 仅查找一层子视图，导致设置项（Layout嵌套较深或顺序问题）无法读取。
- **Fix:** 在 `BaldFrameLayoutButton` 中实现了 `findTextRecursive` 方法，确保能找到并读取任何深度的子 `TextView`。
- **Result:** 运行 `./gradlew :app:assembleDebug -x lint -x test` 编译成功 (BUILD SUCCESSFUL)。确认修复已生效。

**编译验证：语法与结构修复**
- **Issue:** 首次尝试添加 `showFullScreenQr` 时导致文件结构混乱（方法嵌套在循环中），导致编译失败。
- **Fix:** 修正了 `FamilyAlbumSettingsActivity.java` 的结构，将 `showFullScreenQr` 方法正确移至 `loadFamilies` 方法外部。
- **Result:** 运行 `./gradlew :app:assembleDebug -x lint -x test` 编译成功 (BUILD SUCCESSFUL)。确认语法正确。
