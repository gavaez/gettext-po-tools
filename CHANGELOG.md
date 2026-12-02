# Changelog

## [Unreleased]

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
