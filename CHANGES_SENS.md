# SENS's changes to Element X

This is [Element X Android](https://github.com/element-hq/element-x-android) with a few changes for SENS members. Branch
`sens` starts from an Element release and takes in the next one about once a month. Plan and tasks: `it-cusens/sens-chat`.
The iPhone app has the same changes: `CHANGES_SENS.md` in `it-cusens/element-x-ios`.

| Change | Where |
|---|---|
| Name, app ID, links, the way back from the sign-in page | `BuildTimeConfig.kt`, `ApplicationConfig.kt`, `LearnMoreConfig.kt` |
| Icon, logo and green background | `sens/res`, one line in `app/build.gradle.kts`, one in `OnBoardingView.kt` |
| Signs in to SENS only, without "Create account" and "Report a problem" | `SensEnterpriseService.kt` |
| "We can't reach SENS" with "Try again" instead of a bare "Error" at sign-in | `ServerUnreachableDialog.kt`, `OnBoardingView.kt` |
| A new phone confirms itself with the recovery key that SENS keeps, and a member without one gets one | `sens/impl/.../keys`, `SensClientEnterpriseHook.kt`, `SensSessionEnterpriseService.kt` |
| No analytics, crash reports or maps from Element's services | `ModulesConfig.kt`; maps need a key that we don't set |
| No error about missing notification services | `LoggedInView.kt` |

Our code lives in `sens/`. In Element's files, look for `SENS:`.

| Folder | What |
|---|---|
| `sens/api` | Our addresses, texts, rules and small pieces of screens. Element's modules may use it |
| `sens/impl` | What plugs into Element's extension points (`features/enterprise/api`). Only the app uses it |
| `sens/res` | Pictures and texts that replace those with the same name in Element's modules |

## Build

JDK 21 and the Android SDK, then:

```bash
./gradlew :app:assembleGplayDebug
adb install -r app/build/outputs/apk/gplay/debug/app-gplay-arm64-v8a-debug.apk
```

GitHub builds the same file for each pull request into `sens` (workflow "SENS", file `sens-chat-debug`). The debug app is
called "SENS Chat dbg" and has the app ID `eu.cusens.chat.local.debug`, so it can stand beside the real one later.

## Take in a new Element release

```bash
git fetch https://github.com/element-hq/element-x-android tag v<version>
git merge v<version>
```

Then check what our code relies on:

- `ClientEnterpriseHook` is still called right after a sign-in and before the first sync, and `SessionEnterpriseService.init()`
  each time the app opens with a session.
- `RustMatrixClient.innerClient` is still public. `SensMemberSessionFactory.kt` needs it for what Element's own types leave out.

## Not there yet

- Notifications: they need SENS's own Firebase project and our push server (`push.cusens.eu`).
- The final app ID. `eu.cusens.chat.local` is temporary, until SENS has a Google Play account.
