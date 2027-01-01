# Miller Family Bible

An offline Bible for Joshua Miller and his family. It is meant to be installed from an APK, not from the Play Store. Scripture, original-language text, family notes, and any extra versions you import stay on the phone.

## Install

1. Copy `dist/MillerFamilyBible-1.4.2.apk` onto the phone, or download it from this repo. Installing it over 1.4.1 keeps your notes.
2. Open the file. If Android asks, allow installation from this source.
3. Tap Install, then Open. The app does not request a network connection.
4. To update, install a newer APK over this one. Notes and imported texts stay if the update is signed with the same key. Export a backup from More before you uninstall.

The first launch copies the Bible onto the phone. That can take a few seconds. Sample notes for Luke 1:37–38 are added once, on an empty notes database, so you can see the shape. Replace them with your own.

## Read, search, and notes

The default English text is the Berean Standard Bible. World English Bible and the King James Version are included and can be switched from the chapter screen or from More. Type a reference such as `Luke 1:37` in the search box to jump there, or search the wording in English, Greek, or Hebrew.

Tap a verse for the Greek (New Testament) or Hebrew (Old Testament), the Septuagint where it is available, the English, and the family’s notes. A dot beside a verse number means a note is saved.

Paste a chat answer with **Paste notes from clipboard**. The preview lists the verses and sections it found. Merge keeps sections you did not paste. Replace overwrites those verses. More also shares a markdown or JSON backup and can restore either file.

References inside a note are links. `Matt 1:20, 24`, `Mk 1:1`, `1 Cor 13:4`, `Luke 1:26-38` (hyphen or en dash), and `Genesis 18:14 LXX` all work. A range opens at the first verse and highlights the rest. Back returns to the note.

## Adding another text

More → **Import a text version**. Name it (for example `LXX`) and paste lines, or open a CSV or JSON file. Importing that name again adds verses, so the version can be filled in over time. A link whose suffix matches the name opens your text when that verse has been imported. `LXX` also falls back to the bundled Septuagint, and otherwise to the Hebrew and English.

See `docs/TEXT_IMPORT.md` for the line, CSV, and JSON shapes, and `docs/IMPORT_FORMAT.md` plus `docs/PROMPT.md` for study notes. The same pages are in the app under More → Help.

## Build

The Android SDK must be installed and `local.properties` must point at it (`sdk.dir=...`).

```bash
python3 tools/build_scripture_db.py   # only if you need to rebuild the bundled text
./gradlew :app:assembleRelease
```

The release APK is signed with a local keystore that is not published in this repository.

## Texts and licenses

| Text | License |
| --- | --- |
| Berean Standard Bible, release v5.24 | Public domain (dedicated 30 April 2023). https://berean.bible/terms.htm |
| World English Bible, 2020 classic edition via eBible.org | Public domain. “World English Bible” is a trademark of eBible.org. |
| King James Version, 1769 text via eBible.org and Crosswire | Public domain outside the United Kingdom. UK printing is still covered by letters patent. |
| SBL Greek New Testament, text and apparatus (Faithlife/SBLGNT `1c804c4`) | CC BY 4.0. Copyright 2010 Society of Biblical Literature and Logos Bible Software. Edited by Michael W. Holmes. https://sblgnt.com |
| Westminster Leningrad Codex, words from the Open Scriptures Hebrew Bible (`db6c5c9`) | Codex text public domain (Groves Center). The project’s morphology markup is CC BY 4.0; this app keeps the words, shows qere, and drops cantillation. https://github.com/openscriptures/morphhb |
| Septuagint, Swete, digital text from eliranwong/LXX-Swete-1930 (`1d3efc3c63`) | Swete’s printed edition (1909–1930) is public domain. This transcription is GPL-3.0. See `third_party/GPL-3.0.txt`. |
| Cardo, by David J. Perry | SIL Open Font License 1.1. See `third_party/OFL-Cardo.txt`. |

Greek psalm numbers are mapped onto the English psalms. Swete’s verse numbers are kept in other books, so Jeremiah’s Greek order, the additions in Daniel 3, and Proverbs after chapter 29 can differ from the English. Daniel is Theodotion’s version. Deuterocanonical books are not included. The in-app About screen repeats these credits.

A cleaner public-domain scan of Swete exists, but the OCR is too damaged to ship (Genesis 18:14 was missing words). The bundled text is the GPL transcription above. You can still import your own Septuagint under the name LXX and it will be preferred for the verses you add.
