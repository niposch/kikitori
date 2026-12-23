# Kikitori

<img src="icon.svg" width="112" alt="Kikitori's icon: a blue bird in headphones with き on its belly">

NewTube for learning a language from videos, and the sister app of Yomitori, the dictionary. What it adds over NewTube is the *immersion mode*: tap a word in a subtitle to look it up, go through a video line by line, and make cards with the frame and the line said aloud. In the code it's `immersion`; the app is Kikitori, `de.niposch.kikitori`, so it installs next to NewTube.

## What it does

**Lines.** The learning language's captions, by people if there are any, else YouTube's automatic ones (the panel says which).
- Tap a character to look its word up, hold a line to join it with others for one lookup, tap beside the text in the transcript to play from there.
- In portrait the transcript is under the video; ✕ closes it, *Transcript* opens it.
- A video without lines in the language plays as in NewTube. A small line with the player's buttons says there are none, and opens the settings.
- In full screen, the button with the lines on it opens the transcript beside the video, which makes room. It's off to start with, and stays as you left it. Its button shows with the player's own.
- Previous, again and next line.

**Studying.** The chips over the transcript: pause after each line, repeat a line, the time between lines played, fast (2×) or skipped, and the translation blurred until tapped, shown or off. ⋯ has the languages, the text size and the timing of this video's lines.

**Cards.** With Yomitori, a lookup takes along the frame, the line's sound and a link to the moment. If the sound hasn't played yet, the app plays that line muted behind a still picture while the dictionary is in front, then goes back. Any other dictionary app gets the word (Android's *process text*).

**Ordinary watching.** The bird among the player's buttons, before CC, turns the mode off and on (filled: on), and it stays so for the next videos; held, it opens the settings, which have the switch too. Off, the player is NewTube's but for the bird. In picture-in-picture nothing of it shows.

## How it hangs on NewTube

Everything is in `immersion/`, but for these hooks, each marked `IMMERSION`:

| File | Hook |
|---|---|
| `settings.gradle` | Adds the module. On Windows, `immersion/settings.gradle` also swaps the pinned Linux `protoc` for the Windows one |
| `smarttubetv/build.gradle` | `immersion/app.gradle`: the app's ID, name and icon (`immersion/make-icon.py` draws it), NewTube's updater off |
| `player/Media3PlayerController.java` | `Immersion.open(formatInfo)` in the four ways a video opens |
| `player/Media3PlayerInitializer.java` | `Immersion.tap(…)` round the audio output, which keeps the last sound played |
| `ui/playback/MobilePlaybackActivity.java` | `Immersion.attach(…)` once the player is there, `Immersion.detach(…)` as it goes |
| `ui/settings/SettingsPages.java` | The row in the settings |

Submodules, layouts and strings of NewTube's are as they were. Views are added in code to the areas the activity already has.

What it relies on without a hook, so look here if something breaks after a merge:
- the player's one media item, starting at 1,000,000 s of renderer time (ExoPlayer's constant): that's how a sound is matched to its place in the video;
- the video area taking padding on its right, for the panel beside it;
- the app setting its own speed again whenever a video buffers (`VideoStateController.onBuffering`): the fast mode sets its own again after that, but not while a finger holds the video at 2×.

## Taking in a new NewTube

Merge upstream's release into this branch, don't rebase:

```
git fetch origin --tags
git merge <release tag>
git submodule update --init --recursive
./gradlew :immersion:testDebugUnitTest :smarttubetv:assembleStmobileDebug
```

In a conflict, take upstream's side and put the hook back. `HooksTest` fails if one is missing, as a merge can drop one and still build. Then on a phone: a video with captions, a lookup with a card, full screen with the panel.

Debug builds log what the mode does: `adb logcat -s Immersion`.

## Code

| | |
|---|---|
| `Immersion` | The only class NewTube's code calls |
| `ImmersionSession` | One player screen: which line it is, what shows where, lookups, the sound and frame of a line |
| `Captions`, `CaptionLoader` | YouTube's captions as lines, and which ones to take |
| `LineFollower` | When to pause, repeat, hurry or skip |
| `AudioTap` | The last sound played, and a line of it as an M4A |
| `TranscriptPanel`, `SubtitleOverlay`, `CueTextView` | The transcript, the line over the video, a line whose characters can be tapped |
| `ModeSwitch` | The bird. It finds CC's button (`mobile_player_subtitles`) by its name |
| `Lookup` | The intent to Yomitori (its `docs/lookup-intent.md`) and the provider for the files |
