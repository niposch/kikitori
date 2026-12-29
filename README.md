<div align="center">

<img src="docs/immersion/icon.svg" width="112" alt="Kikitori's icon: a blue bird in headphones with き on its belly">

# Kikitori 聞き取り

**Learn a language from YouTube videos. Tap a word in the subtitles, get its meaning.**

</div>

Kikitori is a video app for immersion learning: you learn a language by watching things made for people who speak it, and look up what you don't understand as you go. Any YouTube app can show subtitles. In Kikitori you can tap them, go through a video line by line, and keep a sentence as a flashcard with its picture and its sound.

<div align="center">

| Read along | At night |
|:---:|:---:|
| <img src="docs/immersion/screenshots/transcript.png" width="260" alt="A film playing with its Japanese transcript below it. The line being said is highlighted, its translation blurred"> | <img src="docs/immersion/screenshots/dark.png" width="260" alt="The same in dark colours, with the player's buttons showing"> |

**Full screen**

<img src="docs/immersion/screenshots/fullscreen.png" width="640" alt="The film in full screen with the transcript beside it">

<sub>The film is <a href="https://durian.blender.org">Sintel</a>, © Blender Foundation, <a href="https://creativecommons.org/licenses/by/3.0/">CC BY 3.0</a>.</sub>

</div>

## What it does

- **Every word can be tapped.** Its meaning opens over the video. When you close it, the video plays on.
- **The transcript is always there.** It runs along under the video, or beside it in full screen. Tap next to a line to hear it.
- **Line by line.** Pause after every line, repeat one until you've got it, go back one with a tap.
- **Less silence.** Skip the gaps between lines, or play them at double speed.
- **Translations that wait.** They're blurred until you tap them, so you try to understand first. You can also show or hide them all.
- **Cards from the video.** A word becomes an Anki card with the sentence, the video's frame, the line said aloud and a link to the moment.
- **An ordinary video app too.** Tap the bird in the player and all of this is gone until you want it back.
- **Get ready for a video.** A tab shows the words and grammar you may not know yet, before you watch.
- **Works by itself, or with [Yomitori](https://github.com/niposch/yomitori)**, its sister app, which looks words up in all your other apps. The two share dictionaries, settings and Anki setup.

You can learn 21 languages with it, several at once if you like. It looks words up in 18 of them, explained in your main language; for Vietnamese, Arabic and Hindi, words go to another dictionary app. If a video has no subtitles by people, it takes YouTube's automatic ones and tells you, as they have mistakes. A video with no subtitles in your language just plays.

Everything else comes from [NewTube](https://github.com/aleixrodriala/newtube), which Kikitori is built on: your subscriptions and playlists, background playback, picture-in-picture, saving videos, casting, SponsorBlock and more.

## Get started

You need Android 7 or newer.

1. **Install Kikitori** from the [latest release](https://github.com/niposch/kikitori/releases/latest). Most phones need the file ending in `arm64-v8a.apk`; `universal.apk` is for when you aren't sure.
2. **Open Kikitori.** It asks which languages you're learning and which you speak. *Settings → Immersion* changes both later.
3. **Pick where the dictionaries are** (Android 11 or newer). Kikitori downloads them itself, or you get Yomitori and both use the same ones. If you have Yomitori already, there's nothing to do. *Settings → Immersion → Dictionaries and Anki* shows which it is, and changes it. On an older Android, or for a language without a dictionary here, words go to any dictionary app that takes text from Android's selection menu.
4. **Open a video** that has subtitles in the language you're learning, and tap a word.

Signing in to YouTube is optional.

## Updates

Kikitori looks for new versions on GitHub and offers them in the app; nothing is downloaded until you say so. *Settings → About* has the switch for it, and a button to check now.

Kikitori and Yomitori also tell each other which version of their connection they speak. If one of them gets too old for the other, you're told which one to update, with a button that takes you there.

Every release is built and signed on GitHub from the source you see here. To check a file yourself:

```bash
gh attestation verify Kikitori_<version>_arm64-v8a.apk -R niposch/kikitori
```

The signing certificate's SHA-256 is `f6c41a825f8309b934265c5e59a6efd6aed7e29492047a4f4092ae8c02dfa8c9`.

## What leaves your phone

Kikitori has no server and collects nothing. It talks to YouTube, to the community services you leave on (SponsorBlock, DeArrow, Return YouTube Dislike) and to GitHub for updates. When you look a word up with Yomitori, the line, the video's title and link, the frame and the line's sound go to it, on the same phone. Kikitori's own dictionary works on the phone too; it asks the internet about single words for example sentences and recordings, which its settings turn off, and gets dictionaries and grammar texts from where they're published. If YouTube doesn't give a translation, Yomitori translates the lines, on the phone too. [More](PRIVACY.md)

## Build it

You need JDK 17 or newer and the Android SDK.

```bash
git clone --recurse-submodules https://github.com/niposch/kikitori.git
cd kikitori
./gradlew :smarttubetv:assembleStmobileDebug
```

The APKs land in `smarttubetv/build/outputs/renamed_apks/stmobileDebug`. The debug build is an app of its own, *Kikitori Debug*, and installs next to the release. [How it works inside](docs/immersion/README.md) covers the code, taking in a new NewTube, and making a release.

## Based on NewTube

Kikitori is a fork of **[NewTube](https://github.com/aleixrodriala/newtube) by Aleix Rodríguez Alameda**, the phone version of **[SmartTube](https://github.com/yuliskov/SmartTube) by Yuriy Liskov**. Nearly everything that plays a video comes from them; the immersion mode is what this fork adds. It isn't made or endorsed by either, so please report problems with Kikitori [here](https://github.com/niposch/kikitori/issues), not there. If you'd like to give something back, [support SmartTube](https://github.com/yuliskov/SmartTube#donation).

Looking for a YouTube app without the learning part? Take NewTube.

## License

[GPL-3.0-or-later](LICENSE), like Yomitori. Copyright (C) 2026 niposch for what Kikitori adds. NewTube and SmartTube, which it's built on, are under the [MIT license](LICENSE-MIT), copyright (c) 2020-present yuliskov and contributors. Some of the code that gets videos from YouTube comes from [NewPipe](https://github.com/TeamNewPipe/NewPipe) (GPL-3.0). All parts and services with licenses of their own are in the [third-party notices](THIRD_PARTY_NOTICES.md). Some of that data may only be used non-commercially, and Kikitori is free and without ads.

*Kikitori is an unofficial project, not affiliated with or endorsed by Google or YouTube. YouTube and Android are trademarks of Google LLC.*
