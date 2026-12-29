# Privacy Policy for Kikitori

**Last updated:** December 29, 2026

This Privacy Policy applies to **Kikitori**, an open-source app for learning
languages from YouTube videos on Android (package ID `de.niposch.kikitori`).
Kikitori is an independent, unofficial fork of NewTube, which is a fork of
SmartTube. It is not affiliated with Google, YouTube, or the developers of
NewTube and SmartTube.

## 1. Summary

Kikitori has **no backend of its own** and its developer collects **no personal
data**. The app talks only to YouTube/Google, a small set of community services
you can disable, and (for update checks) GitHub. There are no analytics, no
trackers, no advertising, and no crash reporting.

## 2. Data the developer collects

**None.** Kikitori has no developer-controlled server, no account system of its
own, and no telemetry or analytics frameworks (no Firebase, no Crashlytics, no
Sentry, no ad SDKs). The developer does not receive, store, or have access to
any information about you or your usage.

## 3. YouTube / Google

- **Sign-in is optional.** You can use Kikitori fully signed out. If you choose to
  sign in, Kikitori uses Google's official OAuth 2.0 **device-code flow** — you
  authorize the app on Google's own page; your password is never seen by, or
  shared with, the developer.
- **Tokens stay on your device.** Authentication tokens are stored in the
  app's local storage on your device. They are never transmitted to, or stored
  by, the developer. Neither Android's own device backup and
  phone-to-phone transfer nor the app's own Backup & restore include them, so
  a new install restored or moved that way starts signed out.
- **Direct connection.** Video streams, search, and account data are fetched
  directly from YouTube/Google servers to your device. Your use of YouTube's
  services through Kikitori is also subject to Google's and YouTube's own terms
  and privacy policies.

## 4. Community services (optional, per-feature)

When the corresponding feature is enabled, Kikitori sends **only the ID of the
video you are viewing** to these community-run services to retrieve crowd-sourced
data. These requests are read-only and contain no account tokens, names, emails,
or other personal identifiers:

- **SponsorBlock** (`sponsor.ajay.app`) — sponsor-segment timestamps.
- **DeArrow** (`sponsor.ajay.app`, `dearrow-thumb.ajay.app`) — de-clickbait
  titles and thumbnails.
- **Return YouTube Dislike** (`returnyoutubedislikeapi.com`) — estimated dislike
  counts. Off by default (Settings → Player → Dislike counts).

Each of these can be turned off in Settings. They are operated by their
respective projects under their own privacy policies, not by Kikitori.

## 5. Update checks

The app periodically checks Kikitori's **GitHub
Releases** for a newer version. This is a normal web request to `github.com`;
like any web request it exposes your IP address to GitHub, but it sends no
account data or personal identifiers, and no data goes to the developer. You can
turn the automatic checks off in Settings → About.

## 6. Dictionaries

Kikitori can look words up itself, on the device. If you set that up, it downloads
the dictionaries you pick from where they are published, and looks on GitHub about
once a day for newer grammar texts. For example sentences and recordings it asks
Immersion Kit, Tatoeba and JapanesePod101 about the single word you looked up; you
can turn that off in the dictionary's settings under Anki and Audio. Cards go to
AnkiDroid on the same device, or to Anki on a computer if you set that up. Online
translation services get text only if you set one up.

Otherwise, when you tap a word in a subtitle, Kikitori hands it to a dictionary app
on the same device. Yomitori (`de.niposch.yomitori`) gets the subtitle line, the video's
title, link and position, the picture on screen and the sound of that line, for a
flashcard. Any other dictionary app you choose gets only the word. If YouTube doesn't give
a translation, the subtitles go to Yomitori too, which translates them on the
device. What that app
does with it is up to that app and its own policy.

If Yomitori and Kikitori are both installed, they can share dictionaries, settings,
the Anki setup and the history of words looked up. That stays on the device, and
each checks by its signature that the other is genuine.

Kikitori keeps the last few
seconds of sound in memory for this, and doesn't record the microphone.

## 7. No profiling, no advertising, no monetization

Kikitori does not profile you, does not use analytics or automated
decision-making about you, and shows no ads. Kikitori is a free, non-commercial
project: it does **not** solicit donations or payments and contains no in-app
purchases.

## 8. Your rights (GDPR / CCPA)

Because Kikitori stores and transmits no personal data to the developer, the
developer holds no identifiable records associated with you, and therefore has
nothing to export or delete on request. Data held by Google/YouTube or the
community services above is governed by their respective policies.

## 9. Contact

For questions about this policy or Kikitori's privacy design, please open an issue
on the project's GitHub repository.
