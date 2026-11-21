"""
BoxWithConstraints' maxWidth and maxHeight read from inside a nested layout.

Compose's layout scopes (Row, Column, Box, list items...) carry a DSL marker,
and a marker hides the members of an outer scope with the same marker. So
`maxWidth` written inside a Row inside BoxWithConstraints doesn't compile:
"cannot be called in this context with an implicit receiver". That broke the
0.5 build. Read the size into a val at the top of BoxWithConstraints instead.
"""
import os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/java/com/glassbook/app"
SCOPES = {"Row", "Column", "Box", "BoxWithConstraints", "FlowRow", "FlowColumn", "LazyColumn",
          "LazyRow", "LazyVerticalGrid", "item", "items", "itemsIndexed", "ButtonGroup"}
MEMBERS = re.compile(r"(?<![\w.])(maxWidth|maxHeight|minWidth|minHeight|constraints)\b")

def strip(s):
    s = re.sub(r"/\*.*?\*/", lambda m: re.sub(r"[^\n]", " ", m.group()), s, flags=re.S)
    s = re.sub(r"//[^\n]*", lambda m: " " * len(m.group()), s)
    return re.sub(r'"(?:\\.|[^"\\\n])*"', lambda m: '"' + " " * (len(m.group()) - 2) + '"', s)

def caller(src, brace):
    """The name of the call a lambda brace belongs to: `Row(...) {` or `item {`."""
    i = brace - 1
    while i >= 0 and src[i].isspace(): i -= 1
    if i >= 0 and src[i] == ")":
        depth = 0
        while i >= 0:
            if src[i] == ")": depth += 1
            elif src[i] == "(":
                depth -= 1
                if depth == 0: break
            i -= 1
        i -= 1
        while i >= 0 and src[i].isspace(): i -= 1
    j = i
    while j >= 0 and (src[j].isalnum() or src[j] == "_"): j -= 1
    return src[j + 1:i + 1]

problems = 0
files = 0
for dp, _, names in os.walk(root):
    for n in names:
        if not n.endswith(".kt"): continue
        files += 1
        path = os.path.join(dp, n)
        src = strip(open(path).read())
        stack = []
        for i, ch in enumerate(src):
            if ch == "{":
                stack.append(caller(src, i))
            elif ch == "}":
                if stack: stack.pop()
            else:
                m = MEMBERS.match(src, i) if (i == 0 or not (src[i-1].isalnum() or src[i-1] in "._")) else None
                if not m or "BoxWithConstraints" not in stack: continue
                k = len(stack) - 1 - stack[::-1].index("BoxWithConstraints")
                inner = [s for s in stack[k + 1:] if s in SCOPES]
                if inner:
                    line = src.count("\n", 0, i) + 1
                    print(f"{path.replace(root + '/', '')}:{line}: {m.group(1)} inside {inner[-1]} inside BoxWithConstraints")
                    problems += 1
print(f"files: {files} | problems: {problems}")
sys.exit(1 if problems else 0)
