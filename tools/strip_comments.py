#!/usr/bin/env python3
import sys
import io
from pathlib import Path

# Simple Java comment stripper preserving string literals.
# Usage: python strip_comments.py <root_dir> [<glob>]

def strip_comments_from_text(s: str) -> str:
    out = []
    i = 0
    n = len(s)
    in_str = False
    str_char = ''
    escape = False
    in_line_comment = False
    in_block_comment = False
    while i < n:
        ch = s[i]
        nxt = s[i+1] if i+1 < n else ''
        if in_line_comment:
            if ch == '\n':
                in_line_comment = False
                out.append(ch)
            # else skip
            i += 1
            continue
        if in_block_comment:
            if ch == '*' and nxt == '/':
                in_block_comment = False
                i += 2
                continue
            else:
                i += 1
                continue
        if in_str:
            out.append(ch)
            if escape:
                escape = False
            else:
                if ch == '\\':
                    escape = True
                elif ch == str_char:
                    in_str = False
            i += 1
            continue
        # not in string or comment
        if ch == '/' and nxt == '/':
            in_line_comment = True
            i += 2
            continue
        if ch == '/' and nxt == '*':
            in_block_comment = True
            i += 2
            continue
        if ch == '"' or ch == "'":
            in_str = True
            str_char = ch
            out.append(ch)
            i += 1
            continue
        out.append(ch)
        i += 1
    return ''.join(out)


def process_file(p: Path):
    try:
        text = p.read_text(encoding='utf-8')
    except Exception:
        try:
            text = p.read_text(encoding='latin-1')
        except Exception as e:
            print(f"Skipping {p}: cannot read ({e})")
            return False
    stripped = strip_comments_from_text(text)
    if stripped != text:
        p.write_text(stripped, encoding='utf-8')
        print(f"Stripped comments: {p}")
        return True
    else:
        return False


def main():
    if len(sys.argv) < 2:
        print("Usage: strip_comments.py <root_dir>")
        return
    root = Path(sys.argv[1])
    if not root.exists():
        print("Root not found:", root)
        return
    modified = []
    for p in root.rglob('*.java'):
        ok = process_file(p)
        if ok:
            modified.append(p)
    print(f"Done. Modified {len(modified)} files.")

if __name__ == '__main__':
    main()
