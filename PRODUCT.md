# Neptube

register: product

## What it is

An ad-free YouTube client for Android. Free software (GPL-3.0), no tracking, no account needed.
Built with Kotlin and Jetpack Compose on top of NewPipe Extractor and Media3.

## Who uses it

People who watch YouTube on their phone and want it without ads, sponsor reads or an
attention-farming home feed. Mostly used in the evening and on the move, so the default look
is dark, with a light theme for daylight.

## Personality

Plain and quiet, so the videos carry the colour. Black or white backgrounds, neutral greys,
and artwork that runs the full width of the phone. Motion is confident and eases out; nothing
bounces.

## Design rules

- Neutral palette. Buttons, switches and text actions use the text colour, not a brand colour.
  Violet appears only on links inside text an uploader wrote. Citron marks playback progress
  and things that are switched on.
- Flat colour only. No gradient washes, glows or colour pools behind content. The one
  exception is the dark fade over video that keeps player controls and captions readable.
- Feeds are rounded cards with a little margin: one column on phones, a grid on wider windows.
- Each tab has a compact frosted app bar with its name and actions. Home's topics are attached
  to the bar. No large page titles.
- The watch page groups things into panels: the channel with its Subscribe button, then one
  row of action tiles that all fit on screen, then description and comments. Up next is a
  dense list of rows.
- The library opens with three shortcut tiles (History, Watch later, Channels).
- Settings is a short first page (account, then one row per area with what it is set to) and
  a page per area. A pick-one setting is a list with a mark on the choice, not a row of chips.
- The player's options sheet is a menu (Quality, Speed, Audio only) that opens a list for each.
  Qualities are named by tier, so a 1920 x 960 video is 1080p.
- A channel page has the channel's name in the bar once its header has scrolled away, tabs
  that stay pinned (Videos, Shorts, Live, Playlists, whichever the channel has), and compact
  rows. It opens on the first tab that has something in it.
- Tapping a tab always shows that tab's first page, whatever was opened on top of it.
- Glass is for chrome that floats over content: top bar buttons and action pills. Content
  itself sits on quiet panels or directly on the background.
- The dock is one full-width frosted bar fixed to the bottom edge. Swiping up through a feed
  lifts it into a floating glass pill; swiping down settles it again. It holds the tabs and,
  when something is playing, the mini player as a row above them. The highlight covers the
  whole selected tab, icon and label. Over video the dock is solid black.
- Shorts are video from the status bar to the dock, with bare icons and text on top.
- Glass falls back to solid surfaces below Android 12 and when "Reduce transparency" is on.
- Bricolage Grotesque for interface titles. System sans for body text and for anything an
  uploader wrote (video titles, comments, descriptions).
- Body text contrast is at least 4.5:1 in both themes.
- No side-stripe borders, gradient text, eyebrow labels or cards inside cards.
- Pages stack like cards and stay solid while they move: a deeper page slides in from the
  right over the one before it, and back slides it off to the right. No cross-fades between
  pages. Tabs only fade.
- A back swipe is followed by the finger: pages slide with it, and the watch page is pulled
  down and shrinks before it drops into the mini player.
- A page opened from a tab keeps that tab marked in the dock.
- Native screens everywhere. The only web page is Google's sign-in form.

## Not this

A copy of the official app's look, or a generic Material template with a red accent.
