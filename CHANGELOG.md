# Changelog

## [Unreleased]

## [0.1.1]

### Added
- Editing of the plural source text (`msgid_plural`): **Edit Plural Source…** in the Translations tab,
  or Rename (Shift+F6) on `msgid_plural` in a catalog or on the plural argument of `ngettext` in code.
  The change is applied to every catalog and every call; translations are kept.
- **+** toolbar button and **Add Message…** (Alt+Insert / ⌘N) in the Translations tab: a new message with optional
  context and plural form, added to the current catalog or to all catalogs of the project.
- **−** toolbar button and **Delete Message…** (Delete) in the Translations tab: removes the message with its comments
  from the current catalog or from all catalogs that have it.

### Changed
- Switching between the Text and Translations tabs keeps the position: the message under the caret is selected
  and focused in the table, and the caret is moved to the selected message.

### Fixed
- The previous source text of fuzzy messages (the word diff) was not displayed in the Translations tab.

## [0.1.0]

First public release.

### Added
- Gettext `.po` / `.pot` language support: highlighting, folding, structure view, commenter,
  placeholder checks for `python-format`, `python-brace-format` and `c-format` messages.
- **Translations** editor tab: message table with search and filters, plural forms, fuzzy flag,
  "Copy Source", previous-source diff for fuzzy messages, Find Usages / Rename from the context menu.
- **Open in Poedit** action.
- Compilation to `.mo` with a built-in compiler or GNU `msgfmt`, optionally on save.
- Export to JSON: flat, Jed / gettext.js, grouped by context.
- Python and JavaScript / TypeScript integration: navigation, completion and hover for `_("…")`, `gettext`,
  `ngettext`, `pgettext`, `t("…")`…; inspection for missing and untranslated messages;
  Find Usages and Rename of messages across all catalogs and code.
- **Create Catalog from Code** and **Update from Code**: extract messages into `.pot` / `.po`
  (references, format flags, `Translators:` comments), merge keeping translations,
  obsolete entries and fuzzy matching of slightly changed messages.
