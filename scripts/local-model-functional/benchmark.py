#!/usr/bin/env python3
"""Repeated real local CPU requests with compiled Petu contracts; no paid API calls.

Compile production classes first (see FUNCTIONAL-TESTING). Requires the same pinned
Python environment as run.py. Outputs must be outside Git; all samples are retained.
"""
import argparse
from collections import Counter
import importlib.metadata
import json
import os
from pathlib import Path
import platform
import resource
import statistics
import subprocess
import sys
import tempfile
import time

import run as functional

TEXT_TASKS = ['nutrition_text', 'rule_analysis', 'nutrition_targets', 'nutrition_ai_edit']


def summarize(rows):
    models = []
    for model in dict.fromkeys(row['model'] for row in rows):
        selected = [row for row in rows if row['model'] == model]
        tasks = []
        for case in dict.fromkeys(row['case'] for row in selected):
            attempts = [row for row in selected if row['case'] == case]
            valid = [row for row in attempts if row.get('typed_valid')]
            values = [row['elapsed_seconds'] for row in valid]
            tasks.append(dict(case=case, attempts=len(attempts), count=len(values),
                mean_seconds=round(statistics.mean(values), 3) if values else None,
                min_seconds=min(values) if values else None, max_seconds=max(values) if values else None,
                quality_passes=sum(row.get('quality_valid', False) for row in valid)))
        models.append(dict(model=model, attempts=len(selected),
            statuses=dict(Counter(row['status'] for row in selected)), tasks=tasks))
    return models


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--work-dir', type=Path, required=True, help='New output directory, never overwritten')
    parser.add_argument('--weights-dir', type=Path, required=True, help='Verified reusable download directory')
    parser.add_argument('--photo', type=Path, required=True, help='Pinned public apple fixture, see run.py PHOTO_SHA')
    parser.add_argument('--repeats', type=int, default=3, help='Per task; minimum 3 (12 text runs/model)')
    parser.add_argument('--models', nargs='+', help='Optional exact catalog IDs for a focused new-model cohort')
    parser.add_argument('--cache-root', type=Path, help='Optional preserved cache; never removed')
    parser.add_argument('--timeout', type=int, default=480)
    parser.add_argument('--address-space-gib', type=int, default=13)
    args = parser.parse_args()
    if args.repeats < 3 or args.timeout <= 0 or args.address_space_gib <= 0:
        parser.error('Use at least three repeats and positive resource limits')
    if platform.system() != 'Linux' or platform.machine() != 'x86_64':
        parser.error('This reference cohort requires Linux x86_64 CPU')
    if importlib.metadata.version('litert-lm') != '0.17.1':
        parser.error('Use pinned litert-lm==0.17.1')
    work, weights, photo = args.work_dir.resolve(), args.weights_dir.resolve(), args.photo.resolve()
    for path in [work, weights, photo, *([args.cache_root.resolve()] if args.cache_root else [])]:
        if path.is_relative_to(functional.ROOT):
            parser.error('Keep benchmark artifacts, weights and caches outside the source checkout')
    if not photo.is_file() or functional.sha(photo) != functional.PHOTO_SHA:
        parser.error('Photo is missing or does not match the pinned public fixture')
    work.mkdir(parents=True, mode=0o700, exist_ok=False)
    weights.mkdir(parents=True, exist_ok=True)
    (work / 'weights').symlink_to(weights, target_is_directory=True)
    (work / 'photo.png').symlink_to(photo)
    models, _ = functional.export(work)
    if args.models:
        unknown = set(args.models) - {model['id'] for model in models}
        if unknown:
            parser.error('Unknown model IDs: ' + ', '.join(sorted(unknown)))
        models = [model for model in models if model['id'] in args.models]
    functional.download(work, models)  # verifies SHA256 of every reused/downloaded model
    cpu = next((line.split(':', 1)[1].strip() for line in Path('/proc/cpuinfo').read_text().splitlines()
                if line.startswith('model name')), 'unknown')
    metadata = dict(scope='Linux CPU reference; fresh engine per request, shared packed-weight cache; not phone acceptance',
        includes='engine initialization, generation, schema/production typed validation and engine close',
        excludes='Python process startup, downloads and compilation', cpu=cpu, threads=4,
        sdk='0.17.1', repeats_per_task=args.repeats, cases=TEXT_TASKS,
        source=json.loads((work / 'source.json').read_text()),
        photo_sha256=functional.sha(photo), benchmark_sha256=functional.sha(Path(__file__)))
    (work / 'benchmark-environment.json').write_text(json.dumps(metadata, indent=2))
    rows = []
    for model in models:
        # Cleanup is limited to this newly owned temporary cache. Supplied caches,
        # model weights, samples and previous output directories are never removed.
        with tempfile.TemporaryDirectory(prefix='petu-timing-cache-') as owned_cache:
            cache = args.cache_root.resolve() if args.cache_root else Path(owned_cache)
            for case in TEXT_TASKS + (['nutrition_photo'] if model['vision'] else []):
                for repeat in range(1, args.repeats + 1):
                    sample = work / 'samples' / f"{model['id']}-{case}-{repeat}"
                    sample.mkdir(parents=True, mode=0o700)
                    for name in ['catalog-manifest.json', 'production-cases.json', 'java-command.json', 'photo.png', 'weights']:
                        (sample / name).symlink_to(work / name)
                    for name in ['raw', 'typed', 'logs']:
                        (sample / name).mkdir(mode=0o700)
                    command = [sys.executable, str(Path(functional.__file__).resolve()), '--work-dir', str(sample),
                        '--worker', model['id'], case, '--cache-root', str(cache)]
                    def limits():
                        size = args.address_space_gib * 1024**3
                        resource.setrlimit(resource.RLIMIT_AS, (size, size))
                        resource.setrlimit(resource.RLIMIT_CORE, (0, 0))
                    started = time.monotonic()
                    with (sample / 'native.log').open('w') as output:
                        try:
                            process = subprocess.run(command, stdout=output, stderr=subprocess.STDOUT,
                                timeout=args.timeout, preexec_fn=limits, env={**os.environ, 'OMP_NUM_THREADS': '4'})
                            values = [json.loads(line) for line in (sample / 'native.log').read_text().splitlines() if line.startswith('{')]
                            row = values[-1] if process.returncode == 0 and values else dict(
                                model=model['id'], case=case, status='process_failure', exit_code=process.returncode)
                        except subprocess.TimeoutExpired:
                            row = dict(model=model['id'], case=case, status='timeout')
                    row.update(repeat=repeat, wall_seconds=round(time.monotonic() - started, 3))
                    rows.append(row)
                    with (work / 'results.jsonl').open('a') as output:
                        output.write(json.dumps(row) + '\n')
                    print(model['id'], case, repeat, row['status'], row.get('elapsed_seconds'), flush=True)
    (work / 'timing-summary.json').write_text(json.dumps(dict(environment=metadata, models=summarize(rows)), indent=2))
    if any(not row.get('typed_valid') for row in rows):
        raise SystemExit('Some requests failed; inspect retained results and native logs')


if __name__ == '__main__':
    main()
