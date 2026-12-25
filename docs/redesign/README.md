# What the app's colours and Bangla texts are made from

| File | What it makes |
|---|---|
| `theme-roles.json` | The day themes' colours in `design/Looks.kt`; `Rc25Test` compares the two. Made by `tools/theme_roles.py` |
| `tools/night_palettes.py`, `tools/night_sets.py` | The night themes' colours in `design/Looks.kt` and `design/Tokens.kt` |
| `bangla/bn.tsv` | Every Bangla text: English, a tab, Bangla. `{n}` is a number, `{}` any part, `{=}` a part that keeps its English digits, `{2}` the second part |
| `bangla/tools/lang.py` | Writes `res/raw/lang_bn.tsv` and `assets/hub/words.txt` from `bn.tsv`, and names the texts that have no Bangla. Never edit those two by hand |
| `bangla/tools/tl.py` | `list <files>` prints the texts in the code without Bangla, `apply <files>` wraps the ones that have it; `ignore.txt` holds what isn't for people to read |
| `bangla/tools/cut_*.py`, `metrics.py` | The Bangla fonts, cut to Bangla letters |

To change a Bangla text: edit its line in `bn.tsv`, run `python3 docs/redesign/bangla/tools/lang.py`, then the tests `LangTest` and `WebWordsTest`.
