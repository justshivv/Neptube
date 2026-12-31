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

Vivid and playful. The interface takes its colour from whatever is playing: the background
carries soft pools of colour sampled from the current thumbnail. Motion is confident and
eases out; nothing bounces.

## Design rules

- Glass is for chrome that floats over content: the tab bar, the mini player, top bar buttons,
  action pills. Content itself sits on quiet tinted panels or directly on the background.
- Glass falls back to solid surfaces below Android 12 and when "Reduce transparency" is on.
- Brand colours: violet `oklch(0.45 0.18 270)` and citron `oklch(0.90 0.17 122)`. Citron marks
  things that are on or playing; it is never used for body text on light surfaces.
- Bricolage Grotesque for interface titles. System sans for body text and for anything an
  uploader wrote (video titles, comments, descriptions).
- Body text contrast is at least 4.5:1 in both themes.
- No side-stripe borders, gradient text, eyebrow labels or cards inside cards.

## Not this

A copy of the official app's look, or a generic Material template with a red accent.
