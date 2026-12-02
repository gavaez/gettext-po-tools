# Demo Shop — playground for the Gettext PO plugin

Things to try:

1. **locale/ru/LC_MESSAGES/messages.po** — highlighting, folding of the multi-line message, Structure (⌘7).
   Switch to the **Translations** tab at the bottom of the editor: filter, edit, toggle fuzzy, plural forms.
2. **locale/de/LC_MESSAGES/messages.po** — a placeholder error (`%(nmae)s`), a fuzzy plural, untranslated messages.
   Filter "Untranslated & fuzzy" in the Translations tab and translate them.
3. Right-click a .po file → **Gettext** → Open in Poedit / Compile to .mo / Export to JSON.
4. **app/views.py** and **web/src/** — Ctrl+Click on `_("…")` / `t("…")`, hover for translations,
   completion inside `_("")`, weak warnings for untranslated and missing messages.
5. In a .po file put the caret on a `msgid` → **Find Usages** (⌥F7) or **Rename** (⇧F6):
   all catalogs, the Python code and the TypeScript code are updated together.
   The same is available by right-clicking a row in the Translations tab.
6. Settings → Tools → **Gettext PO**: compile/export on save, JSON format, gettext function names.
7. **Tools → Gettext → Create Catalog from Code…** (or right-click a folder): scans `_()` / `t()` calls and creates
   e.g. `locale/fr/LC_MESSAGES/messages.po` (language `fr`) or a `.pot` template (empty language).
   Then add `_("New feature")` to `app/views.py` and run **Gettext → Update from Code** on an existing .po:
   the new message is added, translations are kept, messages removed from code go to `#~` (obsolete).
8. **Fuzzy matching.** In `locale/de/.../messages.po` select "%(count)d item in your cart" in the Translations tab:
   the *Previous source text* panel shows what changed since it was translated. Translate it — the fuzzy flag
   and the `#|` lines go away. To see matching in action: change `_("Hello, %(name)s!")` to `_("Hello, %(name)s.")`
   in `app/views.py`, then run **Gettext → Update from Code** on `ru/.../messages.po` — the old translation is kept
   as fuzzy instead of being lost.
