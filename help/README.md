# The Help page

`index.html` is the English page, the original. Each translation is `<lang>/index.html` (da, de, es, fr, it, ja, ko,
nl, pl, zh: the languages of Vassal's own translations and of `data/i18n/ui`). Help > How to use this module opens the
page in the player's Vassal language (java `HelpPage`), and every translation links back to the English.

When the English page changes, change each translation too. The build says which translations have a different
number of sections (`<h2>`) from the English; that catches a new section, not a changed sentence.
