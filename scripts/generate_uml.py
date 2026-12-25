#!/usr/bin/env python3
"""Generate PlantUML diagrams for the major modules of IntelliStove.

The generator scans the Java sources of each module and emits PlantUML class
diagrams. Modules without implementation classes produce a component diagram
that marks the planned module explicitly. The generated `.puml` files are
rendered to SVG by the PlantUML Maven profile (`mvn -Puml plantuml:generate`).
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE_ROOT = ROOT / "src/main/java"
OUTPUT_DIR = ROOT / "docs/uml"

MODULES = {
    "server": {
        "title": "Central Server",
        "packages": (
            "org.ull.esit.model",
            "org.ull.esit.observer",
            "org.ull.esit.repository",
            "org.ull.esit.service",
            "org.ull.esit.server",
        ),
        "extra_sources": ("src/main/java/org/ull/esit/Main.java",),
        "fallback": None,
    },
    "appliances": {
        "title": "Appliance Controllers",
        "packages": ("org.ull.esit.appliances",),
        "extra_sources": (),
        "fallback": {
            "status": "planned, not yet implemented",
            "component": "Appliance Controller",
            "note": "No implementation classes found in org.ull.esit.appliances yet.",
            "relation": "HTTP/JSON telemetry and commands",
        },
    },
    "clients": {
        "title": "Clients (User Interface)",
        "packages": ("org.ull.esit.clients", "org.ull.esit.ui"),
        "extra_sources": (),
        "fallback": {
            "status": "planned, not yet implemented",
            "component": "User Interface",
            "note": "No implementation classes found in org.ull.esit.clients or org.ull.esit.ui yet.",
            "relation": "HTTP/JSON queries and configuration",
        },
    },
}

MODIFIERS = {
    "public",
    "protected",
    "private",
    "static",
    "final",
    "abstract",
    "synchronized",
    "native",
    "default",
    "strictfp",
    "transient",
    "volatile",
    "sealed",
    "non-sealed",
}

VISIBILITY = {"public": "+", "protected": "#", "private": "-"}

TYPE_DECLARATION = re.compile(r"\b(class|interface|enum|record)\s+([A-Za-z_]\w*)")


@dataclass
class Field:
    name: str
    field_type: str
    visibility: str = "~"
    static: bool = False


@dataclass
class Method:
    name: str
    params: list[tuple[str, str]] = field(default_factory=list)
    return_type: str | None = None
    visibility: str = "~"
    static: bool = False
    constructor: bool = False


@dataclass
class JavaType:
    name: str
    kind: str
    package: str
    alias: str = ""
    label: str = ""
    outer: "JavaType | None" = field(default=None, repr=False)
    fields: list[Field] = field(default_factory=list)
    methods: list[Method] = field(default_factory=list)
    enum_values: list[str] = field(default_factory=list)
    extends: list[str] = field(default_factory=list)
    implements: list[str] = field(default_factory=list)
    nested: list["JavaType"] = field(default_factory=list)
    start: int = 0
    body_start: int = 0
    body_end: int = 0
    body_text: str = ""


def strip_java_comments_and_literals(source: str) -> str:
    """Remove comments and replace string/char literals to simplify parsing."""
    result: list[str] = []
    index = 0
    length = len(source)
    state = "code"

    while index < length:
        char = source[index]
        following = source[index + 1] if index + 1 < length else ""

        if state == "code":
            if char == "/" and following == "/":
                index += 2
                state = "line_comment"
            elif char == "/" and following == "*":
                index += 2
                state = "block_comment"
            elif char == '"':
                result.append('""')
                index += 1
                state = "string"
            elif char == "'":
                result.append("''")
                index += 1
                state = "char"
            else:
                result.append(char)
                index += 1
        elif state == "line_comment":
            if char == "\n":
                result.append("\n")
                state = "code"
            index += 1
        elif state == "block_comment":
            if char == "*" and following == "/":
                index += 2
                state = "code"
            else:
                if char == "\n":
                    result.append("\n")
                index += 1
        elif state == "string":
            if char == "\\":
                index += 2
            elif char == '"':
                state = "code"
                index += 1
            else:
                index += 1
        else:  # char
            if char == "\\":
                index += 2
            elif char == "'":
                state = "code"
                index += 1
            else:
                index += 1

    return "".join(result)


def strip_annotations(source: str) -> str:
    """Remove annotation usages while preserving source positions/newlines."""
    result = list(source)
    index = 0
    length = len(source)

    while index < length:
        if source[index] != "@":
            index += 1
            continue
        if source.startswith("@interface", index):
            index += len("@interface")
            continue

        match = re.match(r"@[A-Za-z_][\w.]*", source[index:])
        if not match:
            index += 1
            continue

        end = index + match.end()
        cursor = end
        while cursor < length and source[cursor].isspace():
            cursor += 1
        if cursor < length and source[cursor] == "(":
            depth = 0
            while cursor < length:
                if source[cursor] == "(":
                    depth += 1
                elif source[cursor] == ")":
                    depth -= 1
                    if depth == 0:
                        cursor += 1
                        break
                cursor += 1
            end = cursor

        for position in range(index, end):
            if result[position] != "\n":
                result[position] = " "
        index = end

    return "".join(result)


def matching_brace(source: str, opening: int) -> int:
    depth = 0
    for index in range(opening, len(source)):
        if source[index] == "{":
            depth += 1
        elif source[index] == "}":
            depth -= 1
            if depth == 0:
                return index
    raise ValueError("Unbalanced braces in Java source")


def matching_paren(source: str, opening: int) -> int:
    depth = 0
    for index in range(opening, len(source)):
        if source[index] == "(":
            depth += 1
        elif source[index] == ")":
            depth -= 1
            if depth == 0:
                return index
    raise ValueError("Unbalanced parentheses in Java source")


def split_top_level(source: str, delimiter: str = ",") -> list[str]:
    parts: list[str] = []
    current: list[str] = []
    depth = 0

    for char in source:
        if char in "<([{":
            depth += 1
        elif char in ">)]}":
            depth = max(0, depth - 1)

        if char == delimiter and depth == 0:
            parts.append("".join(current).strip())
            current = []
        else:
            current.append(char)

    tail = "".join(current).strip()
    if tail:
        parts.append(tail)
    return [part for part in parts if part]


def normalize_type(type_name: str) -> str:
    return re.sub(r"\s+", " ", type_name.strip())


def blank_span(text: str, start: int, end: int) -> str:
    if start >= end:
        return text
    blanked = "".join("\n" if char == "\n" else " " for char in text[start:end])
    return text[:start] + blanked + text[end:]


def extract_modifiers(text: str, default_visibility: str) -> tuple[str, str, bool]:
    remaining = text.strip()
    visibility = default_visibility
    static = False

    while True:
        match = re.match(r"([A-Za-z-]+)\s+", remaining)
        if not match or match.group(1) not in MODIFIERS:
            break
        modifier = match.group(1)
        if modifier in VISIBILITY:
            visibility = VISIBILITY[modifier]
        if modifier == "static":
            static = True
        remaining = remaining[match.end():].lstrip()

    return remaining, visibility, static


def parse_parameters(raw_params: str) -> list[tuple[str, str]]:
    params: list[tuple[str, str]] = []
    for raw_param in split_top_level(raw_params):
        param = re.sub(r"\bfinal\b", "", raw_param).strip()
        match = re.match(r"(.+?)\s+([A-Za-z_]\w*)$", param)
        if not match:
            continue
        params.append((normalize_type(match.group(2)), normalize_type(match.group(1))))
    return params


def is_method_declaration(statement: str) -> bool:
    remaining, _, _ = extract_modifiers(statement, "~")
    open_paren = remaining.find("(")
    if open_paren == -1:
        return False
    equals = remaining.find("=")
    return equals == -1 or open_paren < equals


def parse_method_header(
    header: str, container: JavaType
) -> Method | None:
    default_visibility = "+" if container.kind == "interface" else "~"
    remaining, visibility, static = extract_modifiers(header, default_visibility)

    if "(" not in remaining:
        return None

    open_paren = remaining.find("(")
    close_paren = matching_paren(remaining, open_paren)
    before_paren = remaining[:open_paren].strip()
    name_match = re.search(r"([A-Za-z_]\w*)$", before_paren)
    if not name_match:
        return None
    name = name_match.group(1)
    return_type = before_paren[:name_match.start()].strip()
    return_type = re.sub(r"^<[^>]*>\s*", "", return_type).strip()
    constructor = name == container.name and not return_type
    if not constructor and not return_type:
        return None

    after = remaining[close_paren + 1:].strip()
    if after and not after.startswith("throws"):
        return None

    return Method(
        name=name,
        params=parse_parameters(remaining[open_paren + 1:close_paren]),
        return_type=None if constructor else normalize_type(return_type),
        visibility=visibility,
        static=static,
        constructor=constructor,
    )


def parse_field_statement(
    statement: str, container: JavaType
) -> list[Field]:
    default_visibility = "+" if container.kind == "interface" else "~"
    remaining, visibility, static = extract_modifiers(statement, default_visibility)

    declaration = remaining
    depth = 0
    for index, char in enumerate(remaining):
        if char in "<([":
            depth += 1
        elif char in ">)]":
            depth = max(0, depth - 1)
        elif char == "=" and depth == 0:
            declaration = remaining[:index]
            break

    declarators = split_top_level(declaration)
    if not declarators:
        return []

    first = re.match(r"(.+?)\s+([A-Za-z_]\w*)$", declarators[0])
    if not first:
        return []

    field_type = normalize_type(first.group(1))
    fields = [Field(first.group(2), field_type, visibility, static)]
    for declarator in declarators[1:]:
        name_match = re.fullmatch(r"([A-Za-z_]\w*)", declarator)
        if name_match:
            fields.append(Field(name_match.group(1), field_type, visibility, static))
    return fields


def parse_enum_body(body: str) -> tuple[list[str], str]:
    depth = 0
    semicolon_index = -1
    for index, char in enumerate(body):
        if char in "<([{":
            depth += 1
        elif char in ">)]}":
            depth = max(0, depth - 1)
        elif char == ";" and depth == 0:
            semicolon_index = index
            break

    constants_text = body if semicolon_index == -1 else body[:semicolon_index]
    members_text = "" if semicolon_index == -1 else body[semicolon_index + 1:]

    values: list[str] = []
    for constant in split_top_level(constants_text):
        name_match = re.match(r"([A-Za-z_]\w*)", constant.strip())
        if name_match:
            values.append(name_match.group(1))
    return values, members_text


def parse_members(body: str, container: JavaType) -> None:
    index = 0
    start = 0
    length = len(body)
    paren_depth = 0
    bracket_depth = 0

    while index < length:
        char = body[index]
        if char == "(":
            paren_depth += 1
        elif char == ")":
            paren_depth = max(0, paren_depth - 1)
        elif char == "[":
            bracket_depth += 1
        elif char == "]":
            bracket_depth = max(0, bracket_depth - 1)
        elif char == "{" and paren_depth == 0 and bracket_depth == 0:
            header = body[start:index].strip()
            close_brace = matching_brace(body, index)
            if header:
                method = parse_method_header(header, container)
                if method is not None:
                    container.methods.append(method)
            index = close_brace + 1
            start = index
            continue
        elif char == ";" and paren_depth == 0 and bracket_depth == 0:
            statement = body[start:index].strip()
            if statement:
                if is_method_declaration(statement):
                    method = parse_method_header(statement, container)
                    if method is not None:
                        container.methods.append(method)
                else:
                    container.fields.extend(parse_field_statement(statement, container))
            index += 1
            start = index
            continue

        index += 1


def clause_type_names(clause: str) -> list[str]:
    names: list[str] = []
    for raw_name in split_top_level(clause):
        without_generics = re.sub(r"<.*>", "", raw_name).strip()
        name = without_generics.split(".")[-1].strip()
        if re.fullmatch(r"[A-Za-z_]\w*", name):
            names.append(name)
    return names


def parse_header(header: str, kind: str) -> tuple[list[Field], list[str], list[str]]:
    record_fields: list[Field] = []
    header_rest = header

    if kind == "record":
        open_paren = header.find("(")
        if open_paren != -1:
            close_paren = matching_paren(header, open_paren)
            components = header[open_paren + 1:close_paren]
            for name, component_type in parse_parameters(components):
                record_fields.append(Field(name, component_type, "-"))
            header_rest = header[close_paren + 1:]

    extends_match = re.search(r"\bextends\s+(.+?)(?:\bimplements\b|$)", header_rest, re.S)
    extends = clause_type_names(extends_match.group(1)) if extends_match else []

    implements_match = re.search(r"\bimplements\s+(.+)$", header_rest, re.S)
    implements = clause_type_names(implements_match.group(1)) if implements_match else []

    return record_fields, extends, implements


def parse_file(path: Path) -> list[JavaType]:
    raw_source = path.read_text(encoding="utf-8")
    source = strip_annotations(strip_java_comments_and_literals(raw_source))

    package_match = re.search(r"\bpackage\s+([\w.]+)\s*;", source)
    package = package_match.group(1) if package_match else ""

    types: list[JavaType] = []
    for match in TYPE_DECLARATION.finditer(source):
        kind = match.group(1)
        name = match.group(2)
        brace = source.find("{", match.end())
        if brace == -1:
            continue
        close_brace = matching_brace(source, brace)
        header = source[match.end():brace]
        record_fields, extends, implements = parse_header(header, kind)

        java_type = JavaType(
            name=name,
            kind=kind,
            package=package,
            extends=extends,
            implements=implements,
            fields=record_fields,
            start=match.start(),
            body_start=brace + 1,
            body_end=close_brace,
            body_text=source[brace + 1:close_brace],
        )
        types.append(java_type)

    for child in types:
        parent_candidates = [
            candidate
            for candidate in types
            if candidate is not child
            and candidate.body_start <= child.start < candidate.body_end
        ]
        if parent_candidates:
            child.outer = max(parent_candidates, key=lambda candidate: candidate.start)

    for java_type in types:
        body_without_nested = java_type.body_text
        nested = [child for child in types if child.outer is java_type]
        for child in sorted(nested, key=lambda item: item.start, reverse=True):
            relative_start = child.start - java_type.body_start
            relative_end = child.body_end + 1 - java_type.body_start
            body_without_nested = blank_span(
                body_without_nested, relative_start, relative_end
            )

        if java_type.kind == "enum":
            java_type.enum_values, body_without_nested = parse_enum_body(body_without_nested)

        parse_members(body_without_nested, java_type)
        java_type.body_text = body_without_nested

    return types


def assign_aliases(types: list[JavaType]) -> None:
    by_name: dict[str, list[JavaType]] = {}
    for java_type in types:
        by_name.setdefault(java_type.name, []).append(java_type)

    def assign(java_type: JavaType, parent: JavaType | None) -> None:
        if parent is None:
            same_name = by_name.get(java_type.name, [])
            if len(same_name) > 1:
                prefix = java_type.package.replace(".", "_")
                java_type.alias = f"{prefix}_{java_type.name}"
            else:
                java_type.alias = java_type.name
            java_type.label = java_type.name
        else:
            java_type.alias = f"{parent.alias}_{java_type.name}"
            java_type.label = f"{parent.label}.{java_type.name}"
            parent.nested.append(java_type)

        for child in sorted(
            (item for item in types if item.outer is java_type),
            key=lambda item: item.name,
        ):
            assign(child, java_type)

    for java_type in sorted(
        (item for item in types if item.outer is None), key=lambda item: item.name
    ):
        assign(java_type, None)


def resolve_type(
    name: str, context: JavaType, index: dict[str, list[JavaType]]
) -> JavaType | None:
    ancestor: JavaType | None = context
    while ancestor is not None:
        if ancestor.name == name:
            return ancestor
        for child in ancestor.nested:
            if child.name == name:
                return child
        ancestor = ancestor.outer

    candidates = index.get(name, [])
    if not candidates:
        return None
    if len(candidates) == 1:
        return candidates[0]

    for candidate in candidates:
        if candidate.package == context.package:
            return candidate
    return candidates[0]


def referenced_type_names(text: str) -> set[str]:
    return set(re.findall(r"\b[A-Z][A-Za-z0-9_]*\b", text))


def collect_relationships(
    types: list[JavaType],
) -> tuple[
    list[tuple[str, str, str]],
    list[tuple[str, str, str]],
    list[tuple[str, str]],
]:
    index: dict[str, list[JavaType]] = {}
    for java_type in types:
        index.setdefault(java_type.name, []).append(java_type)

    hierarchy: list[tuple[str, str, str]] = []
    for java_type in sorted(types, key=lambda item: item.alias):
        if java_type.outer is not None:
            hierarchy.append(("nested", java_type.alias, java_type.outer.alias))

        for parent_name in java_type.extends + java_type.implements:
            parent = resolve_type(parent_name, java_type, index)
            if parent is None or parent is java_type:
                continue
            relation = (
                "implements"
                if parent.kind == "interface" and java_type.kind != "interface"
                else "extends"
            )
            hierarchy.append((relation, java_type.alias, parent.alias))

    associations: list[tuple[str, str, str]] = []
    seen_associations: set[tuple[str, str, str]] = set()
    association_pairs: set[tuple[str, str]] = set()
    dependency_pairs: set[tuple[str, str]] = set()

    for java_type in sorted(types, key=lambda item: item.alias):
        for field in java_type.fields:
            for target_name in referenced_type_names(field.field_type):
                target = resolve_type(target_name, java_type, index)
                if target is None or target is java_type:
                    continue
                key = (java_type.alias, target.alias, field.name)
                if key not in seen_associations:
                    associations.append(key)
                    seen_associations.add(key)
                association_pairs.add((java_type.alias, target.alias))

        signature_targets: set[str] = set()
        for method in java_type.methods:
            signature_texts = [parameter_type for _, parameter_type in method.params]
            if method.return_type:
                signature_texts.append(method.return_type)
            for signature_text in signature_texts:
                for target_name in referenced_type_names(signature_text):
                    target = resolve_type(target_name, java_type, index)
                    if target is not None and target is not java_type:
                        signature_targets.add(target.alias)

        body_targets: set[str] = set()
        for target_name in referenced_type_names(java_type.body_text):
            target = resolve_type(target_name, java_type, index)
            if target is not None and target is not java_type:
                body_targets.add(target.alias)

        for target_alias in signature_targets | body_targets:
            if (java_type.alias, target_alias) not in association_pairs:
                dependency_pairs.add((java_type.alias, target_alias))

    dependencies = sorted(dependency_pairs)
    return hierarchy, associations, dependencies


def format_method(method: Method) -> str:
    params = ", ".join(f"{name} : {param_type}" for name, param_type in method.params)
    prefix = "{static} " if method.static else ""
    signature = f"{prefix}{method.visibility} {method.name}({params})"
    if not method.constructor and method.return_type:
        signature += f" : {method.return_type}"
    return signature


def render_class_type(java_type: JavaType, indent: str) -> list[str]:
    keyword = "class" if java_type.kind == "record" else java_type.kind
    if java_type.alias == java_type.name:
        declaration = f"{indent}{keyword} {java_type.name}"
    else:
        declaration = (
            f'{indent}{keyword} "{java_type.label}" as {java_type.alias}'
        )
    if java_type.kind == "record":
        declaration += " <<record>>"

    members: list[str] = []
    if java_type.kind == "enum":
        members.extend(java_type.enum_values)
    else:
        for field_member in java_type.fields:
            prefix = "{static} " if field_member.static else ""
            members.append(
                f"{prefix}{field_member.visibility} {field_member.name} : {field_member.field_type}"
            )
        for method in java_type.methods:
            members.append(format_method(method))

    if not members:
        return [declaration]
    lines = [declaration + " {"]
    for member in members:
        lines.append(f"{indent}  {member}")
    lines.append(f"{indent}}}")
    return lines


def render_relationships(
    hierarchy: list[tuple[str, str, str]],
    associations: list[tuple[str, str, str]],
    dependencies: list[tuple[str, str]],
) -> list[str]:
    lines: list[str] = []
    seen: set[str] = set()

    for relation, source, target in sorted(hierarchy):
        if relation == "nested":
            line = f"{target} +-- {source} : nested"
        elif relation == "implements":
            line = f"{source} ..|> {target}"
        else:
            line = f"{source} --|> {target}"
        if line not in seen:
            lines.append(line)
            seen.add(line)

    for source, target, field_name in sorted(associations):
        line = f"{source} --> {target} : {field_name}"
        if line not in seen:
            lines.append(line)
            seen.add(line)

    for source, target in sorted(dependencies):
        line = f"{source} ..> {target}"
        if line not in seen:
            lines.append(line)
            seen.add(line)

    return lines


def render_class_diagram(module_name: str, title: str, types: list[JavaType]) -> str:
    assign_aliases(types)
    hierarchy, associations, dependencies = collect_relationships(types)

    lines = [
        f"@startuml {module_name}",
        "' Generated by scripts/generate_uml.py. Do not edit manually.",
        f"title {title} - Class Diagram",
        "hide empty members",
        "skinparam shadowing false",
        "skinparam classAttributeIconSize 0",
        "skinparam packageStyle rectangle",
        "",
    ]

    packages: dict[str, list[JavaType]] = {}
    for java_type in types:
        packages.setdefault(java_type.package, []).append(java_type)

    for package in sorted(packages):
        lines.append(f'package "{package}" {{')
        for java_type in sorted(packages[package], key=lambda item: item.label):
            if java_type.outer is not None and java_type.outer.package == package:
                continue
            lines.extend(render_class_type(java_type, "  "))
            for nested in sorted(java_type.nested, key=lambda item: item.label):
                lines.extend(render_class_type(nested, "  "))
        lines.append("}")
        lines.append("")

    lines.extend(render_relationships(hierarchy, associations, dependencies))
    lines.append("")
    lines.append("@enduml")
    lines.append("")
    return "\n".join(lines)


def render_fallback_diagram(
    module_name: str, title: str, packages: tuple[str, ...], fallback: dict[str, str]
) -> str:
    package_list = ", ".join(packages)
    component_alias = "".join(
        part for part in re.split(r"[^A-Za-z0-9]+", fallback["component"]) if part
    )
    lines = [
        f"@startuml {module_name}",
        "' Generated by scripts/generate_uml.py. Do not edit manually.",
        f"title {title} - Module Diagram ({fallback['status']})",
        "skinparam shadowing false",
        "skinparam componentStyle uml2",
        "left to right direction",
        "",
        f'component "{fallback["component"]}" as {component_alias} <<planned>>',
        'component "Central Server" as CentralServer',
        "",
        f"{component_alias} --> CentralServer : {fallback['relation']}",
        f"note bottom of {component_alias}",
        f"  {fallback['note']}",
        f"  Expected package: {package_list}",
        "end note",
        "",
        "@enduml",
        "",
    ]
    return "\n".join(lines)


def selected_source_files(module: dict) -> list[Path]:
    files: list[Path] = []
    if SOURCE_ROOT.exists():
        for path in sorted(SOURCE_ROOT.rglob("*.java")):
            relative = path.relative_to(ROOT).as_posix()
            if relative in module["extra_sources"]:
                files.append(path)
                continue
            source = strip_annotations(
                strip_java_comments_and_literals(path.read_text(encoding="utf-8"))
            )
            package_match = re.search(r"\bpackage\s+([\w.]+)\s*;", source)
            if not package_match:
                continue
            package = package_match.group(1)
            if any(package == prefix or package.startswith(prefix + ".") for prefix in module["packages"]):
                files.append(path)
    return files


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

    for module_name, module in MODULES.items():
        types: list[JavaType] = []
        for path in selected_source_files(module):
            types.extend(parse_file(path))

        if types:
            diagram = render_class_diagram(module_name, module["title"], types)
        elif module["fallback"] is not None:
            diagram = render_fallback_diagram(
                module_name,
                module["title"],
                module["packages"],
                module["fallback"],
            )
        else:
            raise RuntimeError(f"No classes found for module {module_name}")

        output_path = OUTPUT_DIR / f"{module_name}.puml"
        output_path.write_text(diagram, encoding="utf-8")
        print(f"Generated {output_path.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
