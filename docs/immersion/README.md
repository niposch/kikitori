# Kikitori

<img src="icon.svg" width="112" alt="Kikitori's icon: a blue bird in headphones with き on its belly">

NewTube for learning a language from videos, and the sister app of Yomitori, the dictionary. What it adds over NewTube is the *immersion mode*: tap a word in a subtitle to look it up, go through a video line by line, and make cards with the frame and the line said aloud. In the code it's `immersion`; the app is Kikitori, `de.niposch.kikitori`, so it installs next to NewTube.

## What it does

**Lines.** The learning language's captions, by people if there are any, else YouTube's automatic ones (the panel says which).
- Tap a character to look its word up, hold a line to join it with others for one lookup, tap beside the text in the transcript to play from there.
- Under the video are tabs with its lines and NewTube's page about it. Every video starts with the lines.
- A video without lines in the language plays as in NewTube. A small line with the player's buttons says there are none, and opens the settings.
- If the lines don't load, that's said over the video too, and a tap tries again.
- In full screen, the button with the lines on it opens the transcript beside the video, which makes room. An upright screen has none, so there it's only the line over the video. It's off to start with, and stays as you left it.
- Previous and next go by lines: back is the start of this line first, then the line before. Held, they go to the previous and next video. Headphones and the notification do the same while the player is in front, else they go by videos.
- After a lookup, the line starts again.
- The screen stays on for five minutes after a pause.

**Studying.** At the transcript's foot are the player's buttons, and on either side of them one that switches through what comes after a line (play on, pause, repeat it) and one for the translation (blurred until tapped, shown, off). ⋯, or the bird held, has both too, and the rest: the languages, whether the time between lines is played, fast (2×) or skipped, the text size and the timing of this video's lines. They're on a page of their own, for which the video waits. At its top is whether Kikitori uses Yomitori or works standalone.

**Before a video.** A third tab, *Get ready*, is there when Yomitori, or Kikitori's own dictionary, can say what words and grammar are in the lines (Yomitori from 6.8.0 on for Japanese, from 6.9.0 on for the other languages). Opening it pauses the video and shows words and constructions that may be new, the most helpful first, each with a line to hear: ten words and five constructions, and up to a hundred of each below.
- Which words: not those with studied cards in Anki, nor, without a card, the most common ones (1,500, or 500 if there's Anki to go by). Of the rest, those said most in this video, then the more common ones. The numbers are in `GetReady`.
- Which grammar: for Japanese N4 to N1 and for Chinese HSK 2 to 6, the middle levels first. Korean has its verb endings, and the other languages the tenses past the basics (the Spanish subjunctive), without levels.
- ✓ says it's known: it goes, also before other videos, and the next one takes its place.
- *Watch*, or another tab, goes back to where the video was; to its start, if it had only just begun.
- Nothing is looked for until the tab is opened.

**Each button once.** While the transcript is open under the video, previous, play and next are at its foot and not on the video too. Beside it in full screen they're in both places, as one taps the video to pause it. While there are lines, CC is gone, as it would only show the same ones.

**From line to line.** While Yomitori is over the lines, it hands a tap on another one back, and that one is looked up in its place, with its own frame and sound (`MORE_BOUNDS` and `ON_MORE` in Yomitori's `docs/lookup-intent.md`).

**Cards.** With Yomitori, a lookup takes along the frame, the line's sound and a link to the moment. If the sound hasn't played yet, the app plays that line muted behind a still picture while the dictionary is in front, then goes back. Any other dictionary app gets the word (Android's *process text*).

**The first start.** Once, before the home screen: the language learned and the one spoken, then whether Yomitori is there, fits and has dictionaries, with the button for what's missing and a sentence to try it on. Without Yomitori it says what that is, and has both ways as cards: *Just Kikitori*, which stands out, and *With Yomitori*. The second step also comes alone, as a screen on start, when Yomitori was uninstalled. In the settings, *Set up again* brings it back. If a newer Yomitori knows a language and the one installed doesn't, it asks for the update. A language no Yomitori knows goes to any other dictionary app, there and in videos.

**Ordinary watching.** The bird among the player's buttons, before CC, turns the mode off and on (filled: on), and it stays so for the next videos; held, it opens the settings, which have the switch too. Off, the player is NewTube's but for the bird. In picture-in-picture nothing of it shows.

## How it hangs on NewTube

Everything is in `immersion/`, but for these hooks, each marked `IMMERSION`:

| File | Hook |
|---|---|
| `settings.gradle` | Adds the module. On Windows, `immersion/settings.gradle` also swaps the pinned Linux `protoc` for the Windows one |
| `smarttubetv/build.gradle` | `immersion/app.gradle`: the app's ID, version, name, links and icon (`immersion/make-icon.py` draws it), and NewTube's strings with Kikitori's name in them |
| `player/Media3PlayerController.java` | `Immersion.open(formatInfo)` in the four ways a video opens |
| `player/Media3PlayerInitializer.java` | `Immersion.tap(…)` round the audio output, which keeps the last sound played |
| `ui/playback/MobilePlaybackActivity.java` | `Immersion.attach(…)` once the player is there, `Immersion.detach(…)` as it goes |
| `ui/playback/MobilePlaybackActivity.java` | `Immersion.step(…)` in the clicks on previous and next, which go to another video only if it says no |
| `ui/playback/MobilePlaybackActivity.java` | `Immersion.recolour(…)` as the theme changes: the page only takes new colours with nothing added to it |
| `ui/playback/MobilePlaybackService.java` | `Immersion.stepInFront(…)`, the same for headphones and the notification |
| `ui/playback/PlayerTimeBar.java` | Two colours |
| `ui/browse/MobileBrowseActivity.java`, `BrowseTopBar.java`, `res/layout/activity_mobile_browse.xml` | The home screen's band with the bird, `Immersion.colourStatusBar(…)`, and the lower bar at the bottom without words |
| `ui/browse/MobileBrowseActivity.java` | `Immersion.firstStart(…)` once the home screen is in front, `Immersion.firstStartDue(…)` before it asks for notifications, which the first start does then |
| `ui/browse/MobileBrowseActivity.java`, `res/layout/activity_mobile_browse.xml` | The line under the top bar that there's an update (`ui/browse/UpdateHint.java`, a file of Kikitori's own), over which the feed starts lower |
| `res/layout/sheet_mobile_update.xml` | One colour |
| `ui/settings/SettingsPages.java` | The row in the settings |
| `update/AppUpdates.java` | Where the update sheet's release notes are |

Submodules, strings and all other layouts of NewTube's are as they were. In the player, views are added in code to the areas the activity already has.

**The look** is in `immersion/app-res`, which wins over NewTube's resources of the same names: `values*/kikitori_look.xml` gives its colours, sizes and styles Kikitori's values, `drawable/` has its shapes. The font is Zen Maru Gothic, `immersion/make-font.py` cuts it down to letters; `android:fontFamily` in `Theme.NewTube` (marked) sets it, and the task `ownFont…` in `immersion/app.gradle` puts it where NewTube's layouts and styles name Android's. The colours themselves are in `immersion/src/main/res/values*/colors.xml`. A style there replaces NewTube's whole, so compare the two when upstream changes one. A new colour of NewTube's shows in its own until it's added there. `MobileThemeTest` has the main ones too, as NewTube's test of its light, dark and pure black sides checks for them.

What it relies on without a hook, so look here if something breaks after a merge:
- the player's one media item, starting at 1,000,000 s of renderer time (ExoPlayer's constant): that's how a sound is matched to its place in the video;
- the video area taking padding on its right, for the panel beside it, and the area under it on its top, for the tabs;
- the video area being `MATCH_PARENT` high in full screen and picture-in-picture, and only then;
- the app letting the screen go off in its own player listener, added before this one's;
- the app setting its own speed again whenever a video buffers (`VideoStateController.onBuffering`): the fast mode sets its own again after that, but not while a finger holds the video at 2×.

## Taking in a new NewTube

Merge upstream's release into this branch, don't rebase:

```
git remote add upstream https://github.com/aleixrodriala/newtube   # once
git fetch upstream --tags
git merge <release tag>
git submodule update --init --recursive
./gradlew :immersion:testDebugUnitTest :smarttubetv:assembleStmobileDebug
```

In a conflict, take upstream's side and put the hook back. This fork's own are `README.md`, `PRIVACY.md`, `LICENSE` (upstream's MIT license is `LICENSE-MIT`) and `.github/`: keep ours there, and keep upstream's workflows deleted, as they're for NewTube's own website, feed and store builds. `HooksTest` fails if one is missing, as a merge can drop one and still build. Then on a phone: a video with captions, a lookup with a card, full screen with the panel.

Debug builds log what the mode does: `adb logcat -s Immersion`.

## Versions and releases

The version is in `immersion/version.properties`, NewTube's own isn't used. To release:

1. Set the version, and put what's new at the top of `immersion/CHANGELOG.md`: a list, as the app shows its lines before an update.
2. `git tag kikitori-1.2.3 && git push origin kikitori-1.2.3`

`.github/workflows/kikitori-release.yml` does the rest: it builds the APKs, signs them in a job of its own, checks them and publishes the release with `kikitori.json`, which the app's updater reads. NewTube's tags are `v…`, so the two don't mix.

The signing key is in the secrets of the GitHub environment `release`. It isn't in the repository, and there's no getting it back from GitHub: without a backup of it, no installed Kikitori could ever be updated.

The updater is NewTube's (`AppUpdates`, `MobileUpdateActivity`), pointed at this repository. Debug builds (`de.niposch.kikitori.debug`) have none, as a release can't replace them.

## Kikitori and Yomitori

[dictionaries.md](dictionaries.md) says when Kikitori asks Yomitori and when it looks words up itself.

Yomitori's `docs/lookup-intent.md` has the intent a lookup is sent with, and its version. `Yomitori.kt` has the versions this app can send, `NEWEST` and `OLDEST`, which come from Yomitori's source:

- Yomitori says in its manifest which versions it knows. The lookup goes out in the newest one both know.
- With none in common, a dialog says which app is too old, and its button opens that app's update page: the activity for `de.niposch.action.CHECK_UPDATE`, which both have.
- Only a breaking change raises the version. A new extra that may be missing doesn't.

After a breaking change, keep sending the old version too for a while (`OLDEST` below `NEWEST`), as people don't update both apps at once.

## Code

| | |
|---|---|
| `Immersion` | The only class NewTube's code calls |
| `ImmersionSession` | One player screen: which line it is, what shows where, lookups, the sound and frame of a line |
| `Captions`, `CaptionLoader` | YouTube's captions as lines, and which ones to take |
| `LineFollower` | When to pause, repeat, hurry or skip |
| `AudioTap` | The last sound played, and a line of it as an M4A |
| `TranscriptPanel`, `WatchTabs`, `SubtitleOverlay`, `CueTextView` | The transcript, the tabs above it, the line over the video, a line whose characters can be tapped |
| `PlayerButtons` | The bird, and what becomes of the player's own buttons, which it finds by name |
| `GetReady`, `ReadyPanel` | Which words and constructions to show before a video, and the tab with them |
| `Lookup` | The intent to Yomitori (its `docs/lookup-intent.md`) and the provider for the files |
| `Yomitori` | The Yomitori installed, and whether it and this app understand each other |
| `ImmersionActivity` | The settings, from the app's own and from the player |
| `FirstStartActivity` | The first start's two steps |
| `Dictionaries`, `DictionariesActivity` | Whether Yomitori's dictionaries are used or Kikitori's own ([dictionaries.md](dictionaries.md)) |
| `Updates` | The dialog when they don't, and the ways to a newer version of either |
