# Third-party notices & attributions

Kikitori is a fork of **NewTube** (https://github.com/aleixrodriala/newtube, MIT). Kikitori is under the GPL-3.0-or-later, and
what's said of NewTube below goes for Kikitori too. The first section is Kikitori's own check of
what its APK contains.

NewTube bundles or depends on third-party software and data. This file collects
the required attributions and license notices. NewTube itself is MIT-licensed
(see [`LICENSE-MIT`](LICENSE-MIT)).

## What the APK contains

| Part | License |
|---|---|
| Kikitori's own part, and the app as a whole (© niposch) | [GPL-3.0-or-later](LICENSE) |
| Yomitori, whose lookup is a part of the app: based on [Hiroi](https://github.com/kvth/hiroi), © Kevin Thomas, changes © niposch. The dictionaries' data, word lists and code of others in it are in [its credits](yomitori/docs/credits.md) | GPL-3.0-or-later, and those in the credits |
| [Sudachi](https://github.com/WorksApplications/Sudachi), © Works Applications, changed: `MMap` written anew, the command line left out; with jdartsclone | Apache-2.0 |
| javax.json (GlassFish), © Oracle | CDDL-1.1 or GPL-2.0 with the Classpath exception |
| NewTube and SmartTube with MediaServiceCore and SharedModules (© yuliskov and contributors) | [MIT](LICENSE-MIT) |
| The proof-of-origin tokens in MediaServiceCore (`potokennp2`, `po_token.html`): largely from [NewPipe](https://github.com/TeamNewPipe/NewPipe), © Team NewPipe | GPL-3.0-or-later |
| `Proxy.java` in `common/`: from OpenJDK, © Oracle | GPL-2.0 with the Classpath exception |
| [J2V8](https://github.com/eclipsesource/J2V8), © EclipseSource, with [V8](https://v8.dev) | EPL-1.0, BSD-3-Clause |
| [Cronet](https://chromium.googlesource.com/chromium/src/+/main/components/cronet), © The Chromium Authors | BSD-3-Clause, and those of what's built into it |
| AndroidX with Media3, Material Components, Kotlin and its coroutines, Guava, Gson, OkHttp, Okio, Retrofit, RxJava, RxAndroid, ZXing, Conscrypt, Commons IO, DiskLruCache, JSpecify | Apache-2.0 |
| [Glide](https://github.com/bumptech/glide), [webpdecoder](https://github.com/zjupure/GlideWebpDecoder) | BSD-2-Clause, Apache-2.0 |
| Protocol Buffers, ASM, dnsjava | BSD-3-Clause |
| [nanojson](https://github.com/mmastrac/nanojson) | MIT or Apache-2.0 |
| SLF4J, Brotli's decoder, Reactive Streams | MIT, MIT, MIT-0 |
| [yt-dlp's ejs](https://github.com/yt-dlp/ejs) | Unlicense |
| [Meriyah](https://github.com/meriyah/meriyah), [Astring](https://github.com/davidbonnet/astring) | ISC, MIT |

## Community data services

NewTube can query the following community services. Their **data** is licensed
separately from their code, and NewTube uses it under those terms:

- **SponsorBlock** — sponsor-segment data © SponsorBlock and its contributors,
  licensed under **CC BY-NC-SA 4.0**
  (https://creativecommons.org/licenses/by-nc-sa/4.0/).
  API: https://sponsor.ajay.app · Project: https://github.com/ajayyy/SponsorBlock
  NewTube uses this data unmodified to skip segments; it does not redistribute
  the database. NewTube is a non-commercial, free, open-source project.
- **DeArrow** — title/thumbnail branding data © DeArrow and its contributors,
  licensed under **CC BY-NC-SA 4.0**.
  API: https://sponsor.ajay.app/api/branding · Project: https://dearrow.ajay.app
  Used unmodified and non-commercially.
- **Return YouTube Dislike** — dislike-count data via
  https://returnyoutubedislikeapi.com (https://returnyoutubedislike.com).
  Used read-only, per the project's public API.

> These services are operated by their respective projects and are **not**
> affiliated with NewTube. NewTube's non-commercial status is a condition of
> using the SponsorBlock/DeArrow data (the NC term); do not add advertising,
> paid tiers, or other commercial monetization without re-evaluating these
> licenses.

## Font

- **Zen Maru Gothic** (`immersion/src/main/res/font/zen_maru_*.ttf`) — Copyright 2021 The Zen Maru Gothic
  Project Authors (https://github.com/googlefonts/zen-marugothic), **SIL Open Font License 1.1**. Changed:
  only its letters, with other line heights and digit widths (`immersion/make-font.py`). The license is in
  the app and in [`ZenMaruGothic.txt`](immersion/src/main/assets/licenses/ZenMaruGothic.txt).

## Bundled / vendored code

- **DoubleTapPlayerView** (`doubletapplayerview-media3/`) — © Vincent Kammerer,
  **MIT** (https://github.com/vkay94/DoubleTapPlayerView). NewTube vendors a
  media3-rebased fork. See [`doubletapplayerview-media3/LICENSE`](doubletapplayerview-media3/LICENSE).
- **Slidr / SlidableActivity** (`slidableactivity/`) — © r0adkll, **Apache-2.0**.
  See [`slidableactivity/LICENSE.md`](slidableactivity/LICENSE.md).
- **filepicker-lib** (`filepicker-lib/`) — **Apache-2.0**.
  See [`filepicker-lib/LICENSE`](filepicker-lib/LICENSE).

## Submodules

- **Yomitori** (`yomitori/`) — **GPL-3.0-or-later**. See [its credits](yomitori/docs/credits.md).
- **MediaServiceCore** and **SharedModules** — © yuliskov, **MIT** (same license
  as SmartTube). NewTube uses its own forks of these repositories.
  - SharedModules bundles **j2v8** (© EclipseSource, **Eclipse Public License
    v1.0**) and **Apache Commons IO** (**Apache-2.0**); their notices are
    preserved inside those directories.

## Upstream

NewTube is an independent, unofficial fork of **SmartTube** (© yuliskov, MIT —
https://github.com/yuliskov/SmartTube). Not affiliated with or endorsed by
SmartTube's developer, Google, or YouTube. "YouTube" and "Android" are
trademarks of Google LLC.
