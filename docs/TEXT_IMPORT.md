# Importing another text

More → Import a text version. Give it a name such as `LXX`, then paste or open a file. Importing the same name again adds verses and replaces only the ones in the new batch, so a version can be filled in gradually. Choose “Replace every verse” only when you want to wipe that version first.

A link written as `Genesis 18:14 LXX` opens the verse in the version named LXX. If you have imported that verse, your text is shown. If the name is LXX and you have not imported the verse, the bundled Swete Septuagint is shown when it has the verse. Otherwise the app shows the Hebrew and the English.

## Lines

One verse per line. The reference comes first. Wrapped lines that do not start with a reference are joined to the verse above.

```
Gen 18:14 μὴ ἀδυνατεῖ παρὰ τῷ θεῷ ῥῆμα
Luke 1:37 ὅτι οὐκ ἀδυνατήσει παρὰ τοῦ θεοῦ πᾶν ῥῆμα.
```

`Genesis 18:14 | text` and a tab between the reference and the text also work.

## CSV

```csv
reference,text
Gen 18:14,"μὴ ἀδυνατεῖ παρὰ τῷ θεῷ ῥῆμα"
```

Or `book,chapter,verse,text`.

## JSON

```json
{
  "name": "LXX",
  "verses": [
    {"reference": "Gen 18:14", "text": "μὴ ἀδυνατεῖ παρὰ τῷ θεῷ ῥῆμα"}
  ]
}
```

`book`, `chapter`, and `verse` may be used instead of `reference`.
