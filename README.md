# Neptube

An ad-free YouTube client for Android with a liquid glass interface. Free software, no
tracking, and no account needed. It is a native app: nothing in it is the YouTube website in
a wrapper.

<p>
  <img src="docs/screenshots/home.png" width="24%" alt="Discover feed">
  <img src="docs/screenshots/watch.png" width="24%" alt="Watch page">
  <img src="docs/screenshots/shorts.png" width="24%" alt="Shorts">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings">
</p>

The screenshots come from the test suite and use made-up sample data.

## What it does

- Plays YouTube videos without ads. Streams are resolved on the device with
  [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), which talks to YouTube's
  InnerTube API, and played with Media3.
- Skips sponsor reads and other marked segments using [SponsorBlock](https://sponsor.ajay.app).
- Shorts: a full-screen swipeable feed, plus a Shorts tab on channel pages. The next shorts
  are preloaded so a swipe starts playing right away. Double-tap either side to skip 10
  seconds, or drag the progress bar.
- Subscriptions, watch history, Watch later and playlists, all stored on the device.
- Background audio, an audio-only mode and picture-in-picture.
- Optional sign-in for your own "For you" home feed, subscriptions, playlists and liked videos,
  read through YouTube's InnerTube API.
- A plain black or white interface with rounded video cards, a compact app bar, and glass
  buttons that refract what is behind them. The dock is a frosted bar that lifts into a floating glass pill as you
  scroll down a feed and settles back when you scroll up.
- Plays a video's original audio track when it also has dubbed ones.
- Opens youtube.com and youtu.be links, including links shared from other apps.

## Status

This is a first version and it has not been run on a real phone yet. It was built in an
environment without an emulator. What has been checked:

- It compiles, passes Android lint, and builds debug and minified release APKs.
- 69 unit and UI tests pass, including screenshot tests of every screen in both themes.
- Search, trending, channel pages, the Shorts feed and channel Shorts were checked against
  live YouTube.

What has not been checked on a device: video playback itself, picture-in-picture, the media
notification, background audio, Shorts playback and the whole sign-in flow. Expect bugs there.

## Build

You need JDK 21 and the Android SDK with platform 37.2.

```bash
./gradlew :app:assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. Debug builds of Compose apps are slow, so
for everyday use build the optimized one instead:

```bash
./gradlew :app:assembleRelease
```

Until a release key is configured it is signed with the debug key in this repository, which is
fine for installing on your own phone and not for publishing.

To run the tests and regenerate the
screenshots in `app/build/screenshots/`:

```bash
./gradlew :app:recordRoborazziDebug
```

## Signing in

Signing in is optional. Everything except your own home feed, subscriptions list, playlists
and liked videos works without it.

How it works:

1. Settings opens Google's own sign-in page inside the app. The app shows which site the page
   is on the whole time. Nothing is injected into the page and nothing you type is read.
2. When Google hands over to YouTube, the page is hidden and the app takes the YouTube session
   cookies, once. The YouTube website is never shown.
3. The session is encrypted with AES-256-GCM using a key that is generated inside the Android
   Keystore and cannot be exported. Where the phone has a secure element (StrongBox) the key
   lives there. Only the ciphertext is written to disk, and the app is excluded from backups.
4. The page's own cookies and storage are wiped straight after.
5. The session is sent to `www.youtube.com` only, and only to read your home feed,
   subscriptions and playlists. Search, browsing and playback stay signed out.

Signing out deletes the ciphertext and the key.

Things you should know before using it:

- The session is equivalent to being signed in to YouTube in a browser. Anyone who can run code
  as this app on an unlocked, rooted phone could use it.
- Google sometimes refuses sign-in from pages embedded in apps. If that happens the sign-in
  screen will show Google's error and there is nothing the app can do about it.
- Using an unofficial client with your account is against YouTube's terms of service. The app
  only reads lists and never writes to your account, but the risk is yours to weigh. Subscribing
  inside Neptube without signing in is always available and never touches your account.
- The readers for the signed-in pages were written from the public page formats and could not
  be tested against a real account here.

## Known limits

- YouTube changes its site often. When it does, playback or parts of the app can break until
  NewPipe Extractor is updated.
- YouTube blocks some networks (data centres, some VPNs) with a "confirm you're not a bot"
  check. On those networks videos will not load.
- No downloads, no comments posting, no casting.

## Credits

- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0)
- [SponsorBlock](https://sponsor.ajay.app) segment data (CC BY-NC-SA 4.0)
- Backdrop by Kyant (`io.github.kyant0:backdrop`) for the glass effect
- Bricolage Grotesque (SIL Open Font License, see `licenses/`)

## License

GPL-3.0. See [LICENSE](LICENSE).

Neptube is not affiliated with YouTube or Google.
