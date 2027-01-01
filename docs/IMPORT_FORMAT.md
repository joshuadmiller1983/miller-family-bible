# Note import format

The app reads several kinds of text. All of them land on the same preview, where you choose merge or replace before anything is saved.

## 1. Recommended chat format

This is what `docs/PROMPT.md` asks a chat to produce. A line that is only a reference starts a verse. Labels sit at the start of a line, with the note on that same line and any following lines until the next label. Blocks are separated by a line of `─` characters (also `—`, `-`, `_`, `=`, or `*`). Those separator lines are discarded.

```
Genesis 1:1
Accepted original-language text: בְּרֵאשִׁית בָּרָא אֱלֹהִים אֵת הַשָּׁמַיִם וְאֵת הָאָרֶץ
English translation: In the beginning God created the heavens and the earth.
Notable textual variants: Stable in the Masoretic Text...
Parallels: John 1:1–3 ("In the beginning was the Word..."). Hebrews 11:3 ("By faith...").
Original narrative / historical sense: The verse states that God created the heavens and the earth.
───

Genesis 1:2
Accepted original-language text: ...
```

These labels are recognized, along with the older names below. Matching ignores case, and a colon, bold marks, or a markdown heading are optional.

| Label | Stored as |
| --- | --- |
| Accepted original-language text, Original-language text, Accepted Hebrew text, Hebrew text, Hebrew, Accepted Greek text, Greek text, Greek | Original-language text (JSON key `acceptedGreek`, so older backups still open) |
| English translation, English | English translation |
| Notable textual variants, Notable variants | Variants |
| Parallels, Parallel passages, Comparison with Matthew and Mark, Synoptic parallels | Parallels |
| Original narrative / historical sense, Original narrative sense, Historical sense, First-century narrative sense | Narrative |
| Notes, Free-form notes | Free-form notes |
| Cross-reference, Cross-references | Cross-reference chips |

References inside a Parallels line, including ones in quotation marks such as `John 1:1–3`, `2 Corinthians 4:6`, `1 John 1:5`, and `2 Peter 3:5`, become tappable links. A range opens on the first verse. Manuscript labels such as `4QGen^b` and the words `Masoretic Text` are not treated as verses.

## 2. The earlier markdown format

This still imports. Copy `docs/PROMPT.md` only if you want the recommended shape above. The sample below is the older shape.

```markdown
## Luke 1:37

### Accepted Greek text
ὅτι οὐκ ἀδυνατήσει παρὰ τοῦ θεοῦ πᾶν ῥῆμα.

### English translation
"For no word from God will be impossible."

### Notable variants
the critical text has the genitive τοῦ θεοῦ ("from God")...

### Comparison with Matthew and Mark
none; unique to Luke's infancy narrative.

### First-century narrative sense
Gabriel affirms no word from God is impossible...

### Notes
Anything else you want to keep.

### Cross-references
- Genesis 18:14 LXX
```

Blank sections can be left out. `### Notes` is free-form. A line that is only a reference, or a bullet under Cross-references, becomes a tappable link. Add `LXX` when the link should open the Septuagint.

`docs/note-template.md` is an empty copy of this shape. `docs/sample-luke-1.md` is the Luke 1:37–38 sample in this shape.

## 2. A chat answer with the headings run together

The importer also accepts an answer that lost its line breaks, including a verse glued to the next heading:

`Luke 1:37Accepted Greek textὅτι οὐκ ἀδυνατήσει...`

It recognizes these section names, with or without a colon, bold, or markdown heading marks:

- Accepted Greek text, Greek text, or Greek:
- English translation, or English:
- Notable variants
- Comparison with Matthew and Mark, or Synoptic parallels
- First-century narrative sense
- Notes, or Free-form notes
- Cross-reference or Cross-references

A trailing chat button such as Copy, Regenerate, or "Was this helpful?" is ignored. A line like `Explore Genesis 18:14 LXX` becomes a cross-reference chip and is not stored as another verse. Any Bible reference inside a note, including `Matt 1:20, 24`, `Luke 1:26–38`, `Mk 1:1`, `1 Cor 13:4`, and `Genesis 18:14 LXX` or `Hebrew Masoretic`, is a tappable link. A range opens at the first verse with the whole range highlighted. Pressing back returns to the note you came from. A version suffix opens a text you imported under that name when the verse is there, then the bundled Septuagint for LXX, and otherwise the Hebrew and English.

`docs/sample-luke-1-37-38-chat-paste.txt` is the run-together sample. The app also loads it the first time you open a phone that has no notes yet, so Luke 1:37 already has the sample.

## 3. JSON backup

```json
{
  "format": "miller-family-bible-notes",
  "version": 1,
  "notes": [
    {
      "book": "Luke",
      "bookId": 42,
      "chapter": 1,
      "verse": 37,
      "reference": "Luke 1:37",
      "original": "",
      "english": "",
      "variants": "",
      "parallels": "",
      "historicalSense": "",
      "freeform": "",
      "crossReferences": ["Genesis 18:14 LXX"]
    }
  ]
}
```

Share a backup writes the markdown form, which round-trips through Import. Share JSON writes this form. Restore from a file accepts either, including older version 1 files that used acceptedGreek, englishTranslation, notableVariants, synoptic, narrative, and notes. Single-chapter books are stored with chapter 1, so Jude 8 is book Jude, chapter 1, verse 8.

## Merge and replace

Merge writes only the sections present in the paste and keeps the other sections on that verse. Cross-references are combined. Replace makes the paste the whole note for each verse it contains. A heading that names a range, such as `Luke 2:1-20`, is saved on the first verse unless you choose to copy it onto every verse in the range.
