#!/usr/bin/env python3
"""Static audit for Clockrove's native SQLite call sites.

The Android app owns all SQLite access. This audit verifies that every SQL
statement reaches SQLite as a constant/prepared string or is assembled only
from fixed SQL text, compile-time constants, `SqlIdent` allowlisted/quoted
identifiers, and `?` placeholder lists. SQL cannot bind table/column/PRAGMA/
trigger identifiers, so those are the only dynamic parts allowed and must pass
through `SqlIdent`.

It also checks that `query`/`update`/`delete`/`insert` table names are literal,
constant, or `SqlIdent.requireSelected(...)`, and that WHERE clauses are fixed
SQL expressions. The single documented schema-DDL exception (executing the
local `sqlite_master` CREATE TABLE text for an allowlisted portable table) is
explicitly annotated with `sql-audit: allow-schema-ddl`.

Synthetic unit/instrumentation tests under src/test and src/androidTest are not
shipped and are intentionally outside this production-source audit; they use
fixed test fixtures. Run from the repository root:

    python3 tool/sql_audit.py
"""

from __future__ import annotations

import pathlib
import re
import sys
from dataclasses import dataclass

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE_ROOT = ROOT / "android" / "app" / "src" / "main" / "kotlin"

SQL_METHODS = {
    "rawQuery": ("sql",),
    "execSQL": ("sql",),
    "compileStatement": ("sql",),
    "rawQueryWithFactory": (1,),  # (factory, sql, ...)
    "query": ("table", "columns", "where"),
    "update": ("table", "where"),
    "delete": ("table", "where"),
    "insert": ("table",),
    "insertOrThrow": ("table",),
    "insertWithOnConflict": ("table",),
    "replace": ("table",),
    "replaceOrThrow": ("table",),
}
WRAPPER_FUNCTIONS = {"scalarLong", "diagnosticSample"}
SAFE_IDENT_METHODS = {
    "quote",
    "quoteSchema",
    "columns",
    "columnsSchema",
    "columnsWithLengths",
    "assignments",
    "predicates",
    "predicatesSchema",
    "placeholders",
}
TABLE_HELPER_METHODS = {"requireSelected"}
# Methods which collide with non-SQL APIs (MessageDigest.update, File.delete,
# String.replace, Mac.update). Only treat them as SQLite calls on these
# database-owning receivers (including handle.database and readableDatabase).
SQLITE_TABLE_RECEIVERS = {"db", "staging", "database", "readableDatabase", "writableDatabase"}

IDENT_RE = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*$")
CONST_VAL_RE = re.compile(r"\bconst\s+val\s+([A-Za-z_][A-Za-z0-9_]*)")


class AuditError(Exception):
    pass


@dataclass
class Token:
    kind: str  # STRING, IDENT, NUMBER, OP, NEWLINE
    text: str
    line: int
    inner: str = ""
    raw_string: bool = False


def extract_interpolations(inner: str, raw: bool) -> list[str]:
    """Return Kotlin template expressions from a string's inner text."""
    result: list[str] = []
    i = 0
    n = len(inner)
    while i < n:
        c = inner[i]
        if not raw and c == "\\":
            i += 2
            continue
        if c != "$":
            i += 1
            continue
        if i + 1 < n and inner[i + 1] == "{":
            depth = 1
            j = i + 2
            while j < n and depth > 0:
                ch = inner[j]
                if not raw and ch == "\\":
                    j += 2
                    continue
                if ch == '"':
                    triple = inner.startswith('"""', j)
                    quote = '"""' if triple else '"'
                    j += len(quote)
                    while j < n:
                        if not triple and inner[j] == "\\":
                            j += 2
                            continue
                        if inner.startswith(quote, j):
                            j += len(quote)
                            break
                        j += 1
                    continue
                if ch == "'":
                    j += 1
                    while j < n:
                        if inner[j] == "\\":
                            j += 2
                            continue
                        if inner[j] == "'":
                            j += 1
                            break
                        j += 1
                    continue
                if ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        break
                j += 1
            if depth != 0:
                raise AuditError("unterminated string template expression")
            result.append(inner[i + 2 : j].strip())
            i = j + 1
            continue
        m = re.match(r"[A-Za-z_][A-Za-z0-9_]*", inner[i + 1 :])
        if m:
            result.append(m.group(0))
            i += 1 + len(m.group(0))
            continue
        i += 1
    return result


def skip_template(source: str, index: int, line: int) -> tuple[int, int]:
    """Skip a `${...}` template expression; index points at its first `{`."""
    n = len(source)
    depth = 0
    j = index
    while j < n:
        ch = source[j]
        if ch == "\n":
            line += 1
            j += 1
            continue
        if source.startswith("//", j):
            end = source.find("\n", j)
            j = n if end < 0 else end
            continue
        if source.startswith("/*", j):
            comment_depth = 1
            j += 2
            while j < n and comment_depth > 0:
                if source.startswith("/*", j):
                    comment_depth += 1
                    j += 2
                elif source.startswith("*/", j):
                    comment_depth -= 1
                    j += 2
                else:
                    if source[j] == "\n":
                        line += 1
                    j += 1
            continue
        if source.startswith('"""', j):
            j += 3
            while j < n:
                if source.startswith('"""', j):
                    j += 3
                    break
                if source[j] == "\n":
                    line += 1
                j += 1
            continue
        if ch == '"':
            j += 1
            while j < n:
                if source[j] == "\\":
                    j += 2
                    continue
                if source[j] == '"':
                    j += 1
                    break
                if source[j] == "\n":
                    line += 1
                j += 1
            continue
        if ch == "'":
            j += 1
            while j < n:
                if source[j] == "\\":
                    j += 2
                    continue
                if source[j] == "'":
                    j += 1
                    break
                j += 1
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return j + 1, line
        j += 1
    raise AuditError(f"unterminated template expression at line {line}")


def lex(source: str) -> list[Token]:
    tokens: list[Token] = []
    i = 0
    n = len(source)
    line = 1
    while i < n:
        c = source[i]
        if c in " \t\r":
            i += 1
            continue
        if c == "\n":
            tokens.append(Token("NEWLINE", "\n", line))
            line += 1
            i += 1
            continue
        if source.startswith("//", i):
            j = source.find("\n", i)
            i = n if j < 0 else j
            continue
        if source.startswith("/*", i):
            depth = 1
            i += 2
            while i < n and depth > 0:
                if source.startswith("/*", i):
                    depth += 1
                    i += 2
                elif source.startswith("*/", i):
                    depth -= 1
                    i += 2
                else:
                    if source[i] == "\n":
                        line += 1
                    i += 1
            continue
        if source.startswith('"""', i):
            start_line = line
            j = i + 3
            buf: list[str] = []
            while j < n:
                if source.startswith('"""', j):
                    break
                if source[j] == "$" and j + 1 < n and source[j + 1] == "{":
                    end, line = skip_template(source, j + 1, line)
                    buf.append(source[j:end])
                    j = end
                    continue
                if source[j] == "\n":
                    line += 1
                buf.append(source[j])
                j += 1
            if j >= n:
                raise AuditError(f"unterminated raw string at line {start_line}")
            tokens.append(Token("STRING", source[i : j + 3], start_line, "".join(buf), True))
            i = j + 3
            continue
        if c == '"':
            start_line = line
            j = i + 1
            buf = []
            while j < n:
                ch = source[j]
                if ch == "\\":
                    buf.append(ch)
                    if j + 1 < n:
                        buf.append(source[j + 1])
                    j += 2
                    continue
                if ch == '"':
                    break
                if ch == "$" and j + 1 < n and source[j + 1] == "{":
                    end, line = skip_template(source, j + 1, line)
                    buf.append(source[j:end])
                    j = end
                    continue
                if ch == "\n":
                    line += 1
                buf.append(ch)
                j += 1
            if j >= n:
                raise AuditError(f"unterminated string at line {start_line}")
            tokens.append(Token("STRING", source[i : j + 1], start_line, "".join(buf), False))
            i = j + 1
            continue
        if c == "'":
            start = i
            j = i + 1
            while j < n:
                if source[j] == "\\":
                    j += 2
                    continue
                if source[j] == "'":
                    j += 1
                    break
                j += 1
            tokens.append(Token("STRING", source[start:j], line, "", True))
            i = j
            continue
        if c == "`":
            j = source.find("`", i + 1)
            if j < 0:
                raise AuditError(f"unterminated backtick identifier at line {line}")
            tokens.append(Token("IDENT", source[i + 1 : j], line))
            i = j + 1
            continue
        if c.isalpha() or c == "_":
            j = i + 1
            while j < n and (source[j].isalnum() or source[j] == "_"):
                j += 1
            tokens.append(Token("IDENT", source[i:j], line))
            i = j
            continue
        if c.isdigit():
            j = i + 1
            while j < n and (source[j].isalnum() or source[j] in "_."):
                j += 1
            tokens.append(Token("NUMBER", source[i:j], line))
            i = j
            continue
        matched = False
        for op in ("?.", "?:", "==", "!=", "<=", ">=", "&&", "||", "->", "::", "+=", "-="):
            if source.startswith(op, i):
                tokens.append(Token("OP", op, line))
                i += len(op)
                matched = True
                break
        if matched:
            continue
        tokens.append(Token("OP", c, line))
        i += 1
    return tokens


def matching_paren(tokens: list[Token], open_index: int) -> int:
    depth = 0
    for i in range(open_index, len(tokens)):
        if tokens[i].kind == "OP":
            if tokens[i].text in "([{":
                depth += 1
            elif tokens[i].text in ")]}":
                depth -= 1
                if depth == 0:
                    return i
    raise AuditError("unbalanced parentheses")


def split_args(tokens: list[Token], open_index: int, close_index: int) -> list[list[Token]]:
    args: list[list[Token]] = []
    current: list[Token] = []
    depth = 0
    for tok in tokens[open_index + 1 : close_index]:
        if tok.kind == "NEWLINE":
            continue
        if tok.kind == "OP" and tok.text in "([{":
            depth += 1
        elif tok.kind == "OP" and tok.text in ")]}":
            depth -= 1
        if tok.kind == "OP" and tok.text == "," and depth == 0:
            args.append(current)
            current = []
        else:
            current.append(tok)
    if current or args:
        args.append(current)
    return args


def strip_newlines(tokens: list[Token]) -> list[Token]:
    return [t for t in tokens if t.kind != "NEWLINE"]


class ExprChecker:
    def __init__(self, const_vals: set[str]):
        self.const_vals = const_vals

    def check_string(self, token: Token) -> str:
        for expr in extract_interpolations(token.inner, token.raw_string):
            stripped = expr.strip()
            if IDENT_RE.match(stripped):
                if stripped not in self.const_vals:
                    raise AuditError(
                        f"line {token.line}: interpolated string value ${stripped} is not a compile-time constant or SqlIdent helper"
                    )
                continue
            try:
                sub_tokens = strip_newlines(lex(expr))
                kind = self.parse_expression(sub_tokens, 0, len(sub_tokens))[0]
            except AuditError as error:
                raise AuditError(f"line {token.line}: unsafe SQL interpolation ${{{expr}}}: {error}") from error
            if kind != "sql":
                raise AuditError(f"line {token.line}: unsafe SQL interpolation ${{{expr}}}")
        return "sql"

    def parse_expression(self, tokens: list[Token], pos: int, end: int) -> tuple[str, int]:
        kind, pos = self.parse_concat(tokens, pos, end)
        if pos != end:
            tok = tokens[pos]
            raise AuditError(f"line {tok.line}: unsupported SQL expression token {tok.text!r}")
        return kind, pos

    def parse_concat(self, tokens: list[Token], pos: int, end: int) -> tuple[str, int]:
        kind, pos = self.parse_postfix(tokens, pos, end)
        while pos < end and tokens[pos].kind == "OP" and tokens[pos].text == "+":
            pos += 1
            right, pos = self.parse_postfix(tokens, pos, end)
            if kind == "sql" and right == "sql":
                kind = "sql"
            elif kind == "safe_list" and right == "safe_list":
                kind = "safe_list"
            elif kind == "raw" and right == "raw":
                kind = "raw"
            else:
                raise AuditError(f"line {tokens[pos - 1].line}: unsafe mixed SQL concatenation")
        return kind, pos

    def parse_postfix(self, tokens: list[Token], pos: int, end: int) -> tuple[str, int]:
        kind, pos = self.parse_primary(tokens, pos, end)
        while pos + 1 < end and tokens[pos].kind == "OP" and tokens[pos].text in (".", "?."):
            pos += 1
            if pos >= end or tokens[pos].kind != "IDENT":
                raise AuditError("expected member name")
            name = tokens[pos].text
            pos += 1
            if pos < end and tokens[pos].kind == "OP" and tokens[pos].text == "(":
                close = matching_paren(tokens, pos)
                if close >= end:
                    raise AuditError("unbalanced call parentheses")
                args = split_args(tokens, pos, close)
                pos = close + 1
                lambda_tokens: list[Token] | None = None
                if pos < end and tokens[pos].kind == "OP" and tokens[pos].text == "{":
                    close_brace = matching_paren(tokens, pos)
                    lambda_tokens = tokens[pos + 1 : close_brace]
                    pos = close_brace + 1
                kind = self.apply_method(kind, name, args, lambda_tokens)
            elif pos < end and tokens[pos].kind == "OP" and tokens[pos].text == "{":
                close_brace = matching_paren(tokens, pos)
                lambda_tokens = tokens[pos + 1 : close_brace]
                pos = close_brace + 1
                kind = self.apply_method(kind, name, [], lambda_tokens)
            else:
                kind = "raw"
        return kind, pos

    def apply_method(
        self,
        receiver: str,
        name: str,
        args: list[list[Token]],
        lambda_tokens: list[Token] | None,
    ) -> str:
        if name in ("map", "mapIndexed"):
            if lambda_tokens is None:
                raise AuditError(f"unsupported SQL builder .{name} without lambda")
            self.check_lambda_sql(lambda_tokens)
            return "safe_list"
        if name == "joinToString":
            if len(args) > 1:
                raise AuditError("unsupported joinToString overload")
            if args:
                sep_kind, _ = self.parse_expression(args[0], 0, len(args[0]))
                if sep_kind != "sql":
                    raise AuditError("joinToString separator must be a constant")
            if lambda_tokens is not None:
                self.check_lambda_sql(lambda_tokens)
                return "sql"
            if receiver == "safe_list":
                return "sql"
            raise AuditError("joinToString without lambda requires already-safe SQL columns")
        if name == "ifEmpty":
            if lambda_tokens is None or receiver != "sql":
                raise AuditError("unsupported ifEmpty usage in SQL")
            self.check_lambda_sql(lambda_tokens)
            return "sql"
        raise AuditError(f"unsupported SQL builder method .{name}")

    def check_lambda_sql(self, tokens: list[Token]) -> None:
        tokens = strip_newlines(tokens)
        body = tokens
        depth = 0
        for i, tok in enumerate(tokens):
            if tok.kind == "OP" and tok.text in "([{":
                depth += 1
            elif tok.kind == "OP" and tok.text in ")]}":
                depth -= 1
            elif tok.kind == "OP" and tok.text == "->" and depth == 0:
                body = tokens[i + 1 :]
                break
        if not body:
            raise AuditError("empty SQL builder lambda")
        kind, pos = self.parse_concat(body, 0, len(body))
        if pos != len(body) or kind != "sql":
            raise AuditError(f"line {body[0].line}: unsafe expression inside SQL builder lambda")

    def parse_primary(self, tokens: list[Token], pos: int, end: int) -> tuple[str, int]:
        if pos >= end:
            raise AuditError("missing SQL expression")
        tok = tokens[pos]
        if tok.kind == "STRING":
            if tok.text.startswith("'"):
                return "raw", pos + 1
            self.check_string(tok)
            return "sql", pos + 1
        if tok.kind == "OP" and tok.text == "(":
            close = matching_paren(tokens, pos)
            if close >= end:
                raise AuditError("unbalanced parentheses in SQL expression")
            kind, _ = self.parse_expression(tokens, pos + 1, close)
            return kind, close + 1
        if tok.kind == "IDENT":
            name = tok.text
            if name == "SqlIdent":
                if (
                    pos + 3 < end
                    and tokens[pos + 1].text == "."
                    and tokens[pos + 2].kind == "IDENT"
                    and tokens[pos + 3].text == "("
                ):
                    method = tokens[pos + 2].text
                    close = matching_paren(tokens, pos + 3)
                    if close >= end:
                        raise AuditError("unbalanced SqlIdent call")
                    if method in SAFE_IDENT_METHODS:
                        return "sql", close + 1
                    if method in TABLE_HELPER_METHODS:
                        return "table", close + 1
                    raise AuditError(f"line {tok.line}: unapproved SqlIdent helper SqlIdent.{method}")
                raise AuditError(f"line {tok.line}: malformed SqlIdent reference")
            if name in self.const_vals:
                return "sql", pos + 1
            if name == "null":
                return "null", pos + 1
            return "raw", pos + 1
        raise AuditError(f"line {tok.line}: unsupported SQL expression token {tok.text!r}")


def nearest_function_name(tokens: list[Token], index: int) -> str | None:
    for i in range(index - 1, max(-1, index - 160), -1):
        if tokens[i].kind == "IDENT" and tokens[i].text == "fun":
            if i + 1 < len(tokens) and tokens[i + 1].kind == "IDENT":
                return tokens[i + 1].text
            return None
    return None


def check_table_expr(tokens: list[Token], checker: ExprChecker) -> None:
    tokens = strip_newlines(tokens)
    if not tokens:
        raise AuditError("missing table argument")
    if (
        len(tokens) == 1
        and tokens[0].kind == "STRING"
        and not tokens[0].text.startswith("'")
    ):
        checker.check_string(tokens[0])
        return
    if len(tokens) == 1 and tokens[0].kind == "IDENT":
        if tokens[0].text in checker.const_vals:
            return
        raise AuditError(
            f"line {tokens[0].line}: table name {tokens[0].text!r} is not a constant or SqlIdent.requireSelected"
        )
    if (
        len(tokens) >= 4
        and tokens[0].kind == "IDENT"
        and tokens[0].text == "SqlIdent"
        and tokens[1].text == "."
        and tokens[2].text in TABLE_HELPER_METHODS
        and tokens[3].text == "("
    ):
        close = matching_paren(tokens, 3)
        if close == len(tokens) - 1:
            return
    raise AuditError(
        f"line {tokens[0].line}: dynamic table expression must be constant or SqlIdent.requireSelected(...)"
    )


def audit_file(path: pathlib.Path, const_vals: set[str]) -> list[str]:
    source = path.read_text(encoding="utf-8")
    if not (
        "SQLiteDatabase" in source
        or "SQLiteStatement" in source
        or "android.database" in source
        or "SqlIdent" in source
    ):
        return []
    rel = path.relative_to(ROOT)
    try:
        tokens = lex(source)
    except AuditError as error:
        return [f"{rel}: {error}"]
    checker = ExprChecker(const_vals)
    errors: list[str] = []
    source_lines = source.splitlines()

    def scan_call_list(call_tokens: list[Token], depth: int) -> None:
        if depth > 10:
            return
        for tok in call_tokens:
            if tok.kind != "STRING" or tok.text.startswith("'") or not tok.inner:
                continue
            try:
                interpolations = extract_interpolations(tok.inner, tok.raw_string)
            except AuditError:
                continue
            for expr in interpolations:
                if re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", expr):
                    continue
                try:
                    nested = strip_newlines(lex(expr))
                except AuditError:
                    continue
                scan_call_list(nested, depth + 1)

        n = len(call_tokens)
        for i, tok in enumerate(call_tokens):
            try:
                if (
                    tok.kind == "IDENT"
                    and tok.text in WRAPPER_FUNCTIONS
                    and i + 1 < n
                    and call_tokens[i + 1].kind == "OP"
                    and call_tokens[i + 1].text == "("
                    and not (
                        i > 0
                        and call_tokens[i - 1].kind == "IDENT"
                        and call_tokens[i - 1].text == "fun"
                    )
                ):
                    close_idx = matching_paren(call_tokens, i + 1)
                    args = split_args(call_tokens, i + 1, close_idx)
                    if len(args) < 2:
                        raise AuditError("wrapper call missing SQL argument")
                    sql_arg = strip_newlines(args[1])
                    fn = nearest_function_name(call_tokens, i)
                    if fn in WRAPPER_FUNCTIONS and len(sql_arg) == 1 and sql_arg[0].text == "sql":
                        continue
                    expr_kind, _ = checker.parse_expression(sql_arg, 0, len(sql_arg))
                    if expr_kind != "sql":
                        raise AuditError("wrapper SQL argument is not a constant or safe builder expression")
                    continue

                if not (
                    i + 2 < n
                    and tok.kind == "OP"
                    and tok.text == "."
                    and call_tokens[i + 1].kind == "IDENT"
                    and call_tokens[i + 2].kind == "OP"
                    and call_tokens[i + 2].text == "("
                ):
                    continue
                name = call_tokens[i + 1].text
                if name not in SQL_METHODS:
                    continue
                if name in (
                    "query", "update", "delete", "insert", "insertOrThrow",
                    "insertWithOnConflict", "replace", "replaceOrThrow",
                ):
                    receiver = call_tokens[i - 1].text if i > 0 else ""
                    if receiver not in SQLITE_TABLE_RECEIVERS:
                        continue
                close_idx = matching_paren(call_tokens, i + 2)
                args = split_args(call_tokens, i + 2, close_idx)
                marker_line = call_tokens[i + 1].line
                if name in ("rawQuery", "execSQL", "compileStatement"):
                    sql_arg = strip_newlines(args[0] if args else [])
                    annotated = any(
                        "sql-audit: allow-schema-ddl" in source_lines[line - 1]
                        for line in range(max(1, marker_line - 2), min(len(source_lines), marker_line + 2) + 1)
                    )
                    if annotated:
                        continue
                    fn = nearest_function_name(call_tokens, i)
                    if fn in WRAPPER_FUNCTIONS and len(sql_arg) == 1 and sql_arg[0].text == "sql":
                        continue
                    expr_kind, _ = checker.parse_expression(sql_arg, 0, len(sql_arg))
                    if expr_kind != "sql":
                        raise AuditError("SQL statement is not a constant/prepared expression")
                elif name == "rawQueryWithFactory":
                    if len(args) < 2:
                        raise AuditError("rawQueryWithFactory missing SQL argument")
                    sql_arg = strip_newlines(args[1])
                    expr_kind, _ = checker.parse_expression(sql_arg, 0, len(sql_arg))
                    if expr_kind != "sql":
                        raise AuditError("SQL statement is not a constant/prepared expression")
                elif name == "query":
                    if len(args) < 3:
                        raise AuditError("query missing arguments")
                    check_table_expr(args[0], checker)
                    flat = strip_newlines(args[2])
                    if not (len(flat) == 1 and flat[0].text == "null"):
                        expr_kind, _ = checker.parse_expression(flat, 0, len(flat))
                        if expr_kind != "sql":
                            raise AuditError("query WHERE clause is not a fixed SQL expression")
                elif name in ("update", "delete"):
                    if len(args) < (3 if name == "update" else 2):
                        raise AuditError(f"{name} missing arguments")
                    check_table_expr(args[0], checker)
                    where_index = 2 if name == "update" else 1
                    flat = strip_newlines(args[where_index])
                    if not (len(flat) == 1 and flat[0].text == "null"):
                        expr_kind, _ = checker.parse_expression(flat, 0, len(flat))
                        if expr_kind != "sql":
                            raise AuditError(f"{name} WHERE clause is not a fixed SQL expression")
                elif name in (
                    "insert", "insertOrThrow", "insertWithOnConflict", "replace", "replaceOrThrow",
                ):
                    if not args:
                        raise AuditError(f"{name} missing table argument")
                    check_table_expr(args[0], checker)
            except AuditError as error:
                errors.append(f"{rel}:{tok.line}: {error}")

    scan_call_list(tokens, 0)
    return errors


def main() -> int:
    if not SOURCE_ROOT.is_dir():
        print(f"SQL audit failed: source directory not found: {SOURCE_ROOT}", file=sys.stderr)
        return 1
    const_vals: set[str] = set()
    kotlin_files = sorted(SOURCE_ROOT.rglob("*.kt"))
    for path in kotlin_files:
        const_vals.update(CONST_VAL_RE.findall(path.read_text(encoding="utf-8")))
    all_errors: list[str] = []
    for path in kotlin_files:
        all_errors.extend(audit_file(path, const_vals))
    if all_errors:
        print("SQL audit failed:")
        for error in all_errors:
            print(f"  {error}")
        return 1
    print(f"SQL audit passed: {len(kotlin_files)} Kotlin production files checked.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
