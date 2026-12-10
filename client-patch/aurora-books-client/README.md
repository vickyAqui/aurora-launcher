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
  gallery/importer for the page that was focused when `IMG` was clicked. Below
  them, a parchment document row (vanilla book styling) inserts ready-made blocks
  at the cursor — centered title, section heading, letter, minutes and list
  templates — and aligns the current page left/center/right. Templates are plain
  Scholar text, so the normal page flow spreads overflow to following pages.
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
The image behaves like a picture object anchored on the page: choose a position
preset (Cursor, Top, Middle or End) in the picker — the picture is a single
token character in the page text, laid out as its own line with its real image
height, so text flows above and below it coherently (cursor, clicks and
pagination all use the same line geometry). Legacy `[aurora-img:<id>]` markers
still render as anchored bands. Use “Remove image” in the picker to take the
picture out of the page. Newer placements are sidecar objects instead: drag to
move, drag a corner to resize (aspect locked), double-click to crop (drag to
pan the crop window, corners to resize it, click outside to exit).

## SmartBooks bridge (publish a document as a Scholar book)

SmartBooks is the Word-like editor; Aurora Books converts its documents into
Scholar books. Hold a Smart Book in the main hand (after editing and saving it
in the SmartBooks editor) and run:

```
/aurora_books export_scholar
```

You receive an editable writable book with Scholar pages: text keeps its color
(nearest of the 16 palette colors), bold/italic/underline/strikethrough and
size-based headings (large text becomes bold), elements follow reading order
(top-to-bottom, then left-to-right), and images become `[aurora-img:<id>]`
markers imported into the shared gallery above. Sign the book to read it with
fonts, ink and image blocks.

v1 limits: images given by URL are skipped (file-picker/data images work),
canvas positioning/rotation/columns flatten into reading order, and element
fonts are not stored — the reader picks the typeface with the `Aa` button.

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
