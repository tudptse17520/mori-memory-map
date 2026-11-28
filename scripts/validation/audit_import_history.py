"""Scan the actual draft's reachable objects; write findings without matched values."""

import argparse
from collections import Counter
import io
import json
from pathlib import Path
import re
import subprocess
import zipfile
import zlib

from mori_gate import SECRETS, git, git_text, oid


ASSIGNMENTS = re.compile(rb'''(?ix)["']?(?:client_secret|private_key|service_role_key|access_token|refresh_token|storePassword|keyPassword)["']?\s*[:=]\s*["'][a-z0-9_+/.-]{16,}["']''')
PROTECTED_PATH = re.compile(r'(^|/)(?:local\.properties|google-services\.json|keystore\.properties|\.firebaserc|\.env(?:\.[^/]+)?|settings\.local\.json|evidence|node_modules|build|dist)(?:/|$)|\.(?:jks|aab|apk|keystore|pem|p12|key)$', re.I)
INTERNAL_DOC = re.compile(r'^(?:\.agents/|docs/MORI_REPORT\.md$|MORI-POST-IMPLEMENTATION-REPORT\.md$)|<private>', re.I)
BINARY_STRINGS = (re.compile(rb'(?:[ -~]\x00){16,}'), re.compile(rb'(?:\x00[ -~]){16,}'))


def patterns(payload):
    hits = set()
    for expression, label in [(SECRETS, 'structured-token'), (ASSIGNMENTS, 'secret-assignment')]:
        if expression.search(payload):
            hits.add(label)
        for expr in BINARY_STRINGS:
            if any(expression.search(m.group().replace(b'\0', b'')) for m in expr.finditer(payload)):
                hits.add('utf16-' + label)
    return hits


def png_chunks(payload):
    at = 8
    while at + 12 <= len(payload):
        length = int.from_bytes(payload[at:at + 4], 'big')
        end = at + 12 + length
        if end > len(payload):
            raise ValueError('Malformed PNG chunk')
        kind = payload[at + 4:at + 8]
        if kind in {b'tEXt', b'zTXt', b'iTXt', b'eXIf'}:
            yield kind, payload[at + 8:end - 4]
        at = end


def scan(payload, counters, depth=0):
    hits = patterns(payload)
    unknown = False
    if payload.startswith((b'PK\x03\x04', b'PK\x05\x06')):
        counters['zip_objects'] += 1
        if depth >= 3:
            return hits, True
        try:
            with zipfile.ZipFile(io.BytesIO(payload)) as archive:
                for item in archive.infolist():
                    if item.is_dir():
                        continue
                    if item.flag_bits & 1 or item.file_size > 64 * 1024 * 1024:
                        unknown = True
                        continue
                    with archive.open(item) as entry:
                        member = entry.read()
                    counters['archive_members_scanned'] += 1
                    nested_hits, nested_unknown = scan(member, counters, depth + 1)
                    hits.update(nested_hits)
                    unknown |= nested_unknown
        except (RuntimeError, ValueError, OSError, zipfile.BadZipFile, NotImplementedError):
            unknown = True
    if payload.startswith(b'\x89PNG\r\n\x1a\n'):
        counters['png_metadata_objects'] += 1
        try:
            for kind, data in png_chunks(payload):
                if kind == b'zTXt':
                    _, compressed = data.split(b'\0', 1)
                    data = zlib.decompress(compressed[1:])
                elif kind == b'iTXt':
                    _, metadata = data.split(b'\0', 1)
                    flags, _, text = metadata[:2], *metadata[2:].split(b'\0', 2)[::2]
                    data = zlib.decompress(text) if flags[:1] == b'\x01' else text
                hits.update(patterns(data))
        except (ValueError, zlib.error):
            unknown = True
    return hits, unknown


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--review-repo', type=Path, required=True)
    parser.add_argument('--tip', type=oid, required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    objects = {}
    for record in git(args.review_repo, 'rev-list', '--objects', args.tip).splitlines():
        key, _, name = record.partition(b' ')
        objects[key] = name.decode('utf-8', errors='replace')
    counts = Counter()
    findings, undecoded = [], []
    with subprocess.Popen(['git', 'cat-file', '--batch'], cwd=args.review_repo,
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE) as proc:
        for key, path in objects.items():
            proc.stdin.write(key + b'\n')
            proc.stdin.flush()
            exact, kind, size = proc.stdout.readline().split()
            if exact != key:
                raise ValueError('Wrong Git object read')
            payload = proc.stdout.read(int(size))
            if len(payload) != int(size) or proc.stdout.read(1) != b'\n':
                raise ValueError('Incomplete Git object stream')
            counts[kind.decode()] += 1
            if kind not in {b'blob', b'commit'}:
                continue
            counts['scanned_bytes'] += len(payload)
            if kind == b'blob':
                if b'\0' in payload[:8192]:
                    counts['binary_blobs_fully_read'] += 1
                if len(payload) > 8_000_000:
                    counts['large_blobs_fully_read'] += 1
                if PROTECTED_PATH.search(path):
                    counts['protected_path_objects'] += 1
                if INTERNAL_DOC.search(path):
                    counts['historical_internal_documents'] += 1
            hits, unknown = scan(payload, counts)
            if hits:
                findings.append({'object': key.decode(), 'kind': kind.decode(), 'rules': sorted(hits)})
            if unknown:
                undecoded.append(key.decode())
    if proc.returncode:
        raise ValueError('Git object reader failed')
    report = {'review_tip': args.tip, 'counts': dict(counts), 'findings': findings, 'undecoded_archive_objects': undecoded,
              'scope': 'all objects reachable from the local draft tip; raw full text and binary bytes, UTF-16 strings, ZIP members and PNG metadata',
              'limits': ['Image pixels and arbitrary encoded or encrypted material are not a proof of absence.',
                         'Historical paths are the representative paths provided by Git. Source and asset licensing, identity consent and sharing need owner review.'],
              'public_approval': False}
    args.output.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    print(f'{counts["blob"]} blobs, {counts["binary_blobs_fully_read"]} binary, {counts["scanned_bytes"]} bytes; {len(findings)} redacted findings; {len(undecoded)} undecoded')


if __name__ == '__main__':
    main()
