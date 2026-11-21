# tools

Seven static checks, run from the project root before every package. None of
them is a compiler; each catches a kind of mistake that has broken a build
before, in GlassBook or GlassCast.

```
KOTLINC=/path/to/kotlinc-2.0.21/bin/kotlinc sh tools/syntaxcheck.sh
python3 tools/importcheck.py
python3 tools/argcheck.py
python3 tools/identcheck.py
python3 tools/extcheck.py
python3 tools/owncheck.py
python3 tools/scopecheck.py
```

- **syntaxcheck.sh** parses every Kotlin file with kotlinc 2.0.21 and reports
  syntax errors only (without the Android classpath everything else is an
  unresolved reference). It fails loudly if the compiler is missing, because
  "no output" once read as "no errors".
- **importcheck.py** finds duplicate imports and names with a doubled suffix
  (`SwitchDefaultsDefaults`), the signature of a find-and-replace that hit a
  prefix.
- **argcheck.py** checks every named argument at a call site against the
  function's real parameters.
- **identcheck.py** checks that every `Icons.Style.Name` has its import (an
  icon is an extension property and needs one even when spelled out in full),
  and that a bare assignment in a callback targets something declared.
- **extcheck.py** checks that Compose modifier extensions (`.clickable`,
  `.drawBehind` and the rest) are imported where they're used.
- **owncheck.py** checks that the app's own classes, functions and properties,
  and library classes imported elsewhere in the project, are imported where
  they're used. It caught a missing `Modifier` import in 0.4's MainActivity.
- **scopecheck.py** finds `maxWidth` and `maxHeight` read inside a Row,
  Column, Box or list item nested in BoxWithConstraints. Compose's layout
  scopes hide an outer scope's members from nested ones, so that doesn't
  compile. It broke the first 0.5 build.

What none of them can catch: type and nullability errors. That needs a real
build.
