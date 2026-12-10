# Aurora Books (Scholar client/server addon)

Client/server addon for Minecraft 1.20.1 + Forge 47.4, targeting Scholar 1.1.9.
It keeps Scholar's own textures and layout intact (no custom book art) and adds a
title header, selectable Minecraft/serif/gothic fonts, an ink palette, automatic
overflow onto following book pages, and shared page illustrations.

For Word-like documents (headings, paragraphs, templates, in-game canvas editor)
the pack uses **Smart Books** alongside Scholar; see the main server-patch KubeJS
README. Aurora Books stays focused on reading/editing vanilla and Scholar books.

## What the player sees

- Reading screen: the written book title is shown above the book, and two small
  buttons sit above the pages at the top of the spread.
  - `Aa …` cycles the book typeface (Minecraft, Serif, Gótica).
  - The ink button cycles the text color used for unformatted text.
- Editing screen: the same two buttons plus `IMG`, which opens the shared image
  gallery/importer for the page that was focused when `IMG` was clicked.
- Scholar's own formatting toolbar (color codes, bold, italic, etc.) still works
  and overrides the selected ink color per span.
- The chosen font and ink apply while editing and while reading.

## Page text

A continuous entry can contain up to 4096 characters. The editor flows the text
into visible page-sized chunks, keeping each stored page below Minecraft's
vanilla packet limit. Scholar's 100-page item cap remains in place. Text that
does not fit is moved to the next pages instead of being clipped or scrolled.

## Shared images

The `IMG` button in Scholar's edit screen opens the shared gallery and PNG
importer. Imported images are saved by the server under
`config/aurora_books/images/`; pages store an image ID marker and readers request
the image from the server on demand. The server validates PNG signature and
metadata, limits images to 256×256 and 256 KiB, allows at most 128 images / 16
MiB total, and rate-limits uploads per player. Each page renders one image block
below its text; if a legacy page has too much text for the block, the whole text
is shown and the image is skipped rather than losing content.

The mod must be installed on both client and server for gallery uploads and
image sync. Replacing/adding the jar on the server requires a server restart.

## Build

Use Java 17 and run `gradlew.bat build`. The compile-only Scholar dependency is
read from `../../modpack/mods/scholar-1.20.1-1.1.9-forge.jar`.

`client-patch/tools/sync_aurora_books_assets.py` copies the addon's fonts,
languages and default Scholar configuration into the local modpack folder before
running `npm run modpack:build`. The generated Scholar book atlas and theme
textures were removed; Scholar's own art is used so books no longer look broken.

## Mixin smoke test

`selftest.ps1` launches the dev client with `AURORA_BOOKS_SELFTEST=1`, which
forces every mixed-in Scholar screen/widget class to load at startup. Mixin apply
errors then appear in `run/logs/latest.log` instead of only when a book is
opened. Scholar must be present in `run/mods/` (the script assumes the modpack
copy is there).
