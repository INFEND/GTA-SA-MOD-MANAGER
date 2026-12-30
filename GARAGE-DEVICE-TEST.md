# Obsidian Garage — manual Android smoke test
- Run on Android 11+ and Android 17 with gesture navigation; verify status/nav bar and keyboard insets.
- Open all four bottom tabs, settings, reserve and catalog. Navigate back. Change accent, rotate, relaunch.
- Confirm stats match actual active/disabled folders, with conflict count updated after audit.
- Test mod quick toggle, long press, yellow conflict icon, active/off/conflict filters, search/category/managed filters and scroll position.
- Open local library, search, sort each of four modes both directions, select across folders, clear selection, leave/reopen and verify last folder. Run explicit recursive scan and verify library opens.
- Install trusted test mods including conflicting mods; verify both choices and warning details, pause/resume/stop at archive boundaries, collapse/expand and input-read speed.
- Verify the IMG tab and standalone IMG bulk replacement/rollback. Install a package containing unsupported APK-only resources: verify the report and that no game APK is changed or installer opened. Confirm prior mod history, save/export tools and OTA remain available.
- Test release OTA using a previous stable signed APK.
- In the All filter, toggle a middle row on/off repeatedly without a screen rebuild, reordering or scroll jump. Verify search/filter retention, pending state, failed toggle and refreshed conflict indicators. In Active/Off filters, only the non-matching row leaves the list.
