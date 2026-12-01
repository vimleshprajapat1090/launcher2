# iPhone Launcher (launcher2)

## Build
Push to GitHub -> Actions -> "Build APK". Artifacts me do APK milte hain:
- `iphone-launcher-debug-apk`  : debug build (bug dhundhne ke liye pehle isse test karo)
- `iphone-launcher-apk`        : release build

## Naya kya hai
- Widget drag fix: widget ab ungli ke saath poora khiskta hai (consume ke baad positionChange 0 ho jata tha)
- Notification Centre: top-LEFT corner se neeche swipe (apps ke hisaab se group, tap = kholo, X = hatao, Clear all)
- Focus modes: Off / DND / Work / Sleep (Control Center ke "Focus" card se ya Menu > Phone se)
- Smart Stack widget: Widgets chuno me "Smart Stack"; upar-neeche swipe se badlo, music chalu ho to Music aa jata hai
- Spotlight: calculator (12*(3+4), sqrt(144)), unit convert (5 km to miles, 72 f to c), contacts search
- Themed icons: Menu > Home Screen > Icon theme (Normal / Dark / Tinted / Light), Icon tint rang badlo
- Island: screen recording indicator, navigation (Maps) turn info, earbuds / headphones connect popup
- Crash log: app crash ho to CrashActivity khulti hai (Copy / Share), Menu > Phone > Last crash log dekho
- App icon, uninstall permission, stale root files hata diye

## Permissions jo dene padenge
Notification access, Display over other apps, Contacts (sirf search ke liye), Policy access (system DND ke liye, optional)

## Naye iPhone features
- Lock Screen: unlock ke baad bada clock, date, weather, notifications, torch + camera. Upar swipe karke kholo. (Menu > iPhone Features me ON/OFF)
- App Switcher: bilkul neeche beech me upar swipe karo (ya menu se). Card tap = app, card upar swipe = band + background process kill. Asli recents ke liye Usage access do.
- StandBy: charging + landscape + 30 sec kuch na chhuo -> bada clock, date, weather, music. Raat me lal rang. Tap karke hatao.
- Home animation: app khulte waqt home zoom + fade, wapas aane par zoom-in.
- Quick Actions: app icon dabake rakho -> app ke shortcuts (default launcher ho tab), Share, baaki options.
- Awaaz + haptic: page badalna, app kholna, menu, lock/unlock par halki awaaz aur vibration. Silent mode me sirf haptic.

