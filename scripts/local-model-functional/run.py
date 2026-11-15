#!/usr/bin/env python3
"""Live pinned CPU models + compiled Petu task contracts; never a phone certification.

Requires litert-lm==0.17.1 and jsonschema. Keeps weights, raw synthetic outputs,
logs, typed results and reports in an explicit scratch directory outside Git.
"""
import argparse, base64, hashlib, json, math, os, resource, subprocess, sys, time, tempfile
from contextlib import nullcontext
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CASES = ['captured_message_title', 'spend_text_category', 'rule_analysis',
         'explicit_reanalysis_new_message', 'nutrition_text', 'nutrition_photo',
         'nutrition_ai_edit', 'nutrition_targets', 'nutrition_two_eggs']
PHOTO_SHA = '2ad6b3536f9973baf28594b7ce3f96f641ce962cdf31399558a6d432c8f8c25f'


def sha(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            h.update(chunk)
    return h.hexdigest()


def download(work, models):
    import shutil
    import ssl
    import urllib.request
    directory = work / 'weights'
    directory.mkdir(exist_ok=True)
    # Default platform trust/proxy configuration is retained. A caller may point
    # SSL_CERT_FILE to its managed combined CA bundle; no signed URLs are printed.
    context = ssl.create_default_context()
    for model in models:
        target = directory / (model['id'] + '.litertlm')
        partial = target.with_suffix('.part')
        if target.exists():
            if sha(target) != model['sha256']:
                raise SystemExit('Existing weight checksum mismatch: ' + model['id'])
            print(model['id'], 'verified existing', flush=True)
            continue
        offset = partial.stat().st_size if partial.exists() else 0
        bound = model['size_mb'] * 1024**2 + 64 * 1024**2
        if shutil.disk_usage(work).free < bound - offset + 512 * 1024**2:
            raise SystemExit('Not enough scratch disk for ' + model['id'])
        request = urllib.request.Request(model['url'], headers={'Range': f'bytes={offset}-'} if offset else {})
        with urllib.request.urlopen(request, context=context, timeout=60) as response:
            if offset and (response.status != 206 or not response.headers.get('Content-Range', '').startswith(f'bytes {offset}-')):
                raise SystemExit('Resume rejected; partial retained: ' + model['id'])
            with partial.open('ab' if offset else 'wb') as output:
                for chunk in iter(lambda: response.read(1024**2), b''):
                    output.write(chunk)
                    if output.tell() > bound:
                        raise SystemExit('Oversized download; partial retained: ' + model['id'])
        if sha(partial) != model['sha256']:
            raise SystemExit('Download checksum mismatch; partial retained: ' + model['id'])
        partial.rename(target)
        print(model['id'], 'verified download', target.stat().st_size, flush=True)


def java_setup(work):
    cache = Path(os.environ.get('GRADLE_USER_HOME', str(Path.home() / '.gradle'))) / 'caches/modules-2/files-2.1'
    cp = [str(p) for p in ROOT.glob('*/**/build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes')]
    for group, artifact in [('org.jetbrains.kotlin', 'kotlin-stdlib'),
                            ('org.jetbrains.kotlinx', 'kotlinx-serialization-core-jvm'),
                            ('org.jetbrains.kotlinx', 'kotlinx-serialization-json-jvm')]:
        # Version comes from the checked-in catalog, not a stale cached JAR.
        import re
        version_key = 'kotlin' if artifact == 'kotlin-stdlib' else 'kotlinxSerialization'
        catalog = (ROOT / 'gradle/libs.versions.toml').read_text()
        version = re.search(r'^' + version_key + r'\s*=\s*"([^"]+)"', catalog, re.M).group(1)
        cp.extend(str(p) for p in (cache / group / artifact / version).glob('*/*.jar'))
    java_home = Path(os.environ['JAVA_HOME'])
    classpath = os.pathsep.join([str(work / 'java'), *cp])
    (work / 'java').mkdir(exist_ok=True)
    subprocess.run([str(java_home / 'bin/javac'), '-cp', classpath, '-d', str(work / 'java'),
                    str(Path(__file__).with_name('FunctionalCases.java'))], check=True, capture_output=True)
    return [str(java_home / 'bin/java'), '-cp', classpath, 'FunctionalCases']


def export(work):
    java = java_setup(work)
    output = subprocess.check_output(java, text=True)
    cases = []
    for line in output.splitlines():
        name, schema, system, user, limit = line.split('\t')
        decode = lambda text: base64.b64decode(text).decode()
        cases.append(dict(name=name, schema=json.loads(decode(schema)), system=decode(system),
                          user=decode(user), max_output_tokens=int(limit)))
    models = []
    for line in subprocess.check_output(java + ['catalog'], text=True).splitlines():
        id_, url, digest, size, vision = line.split('\t')
        models.append(dict(id=id_, url=url, sha256=digest, size_mb=int(size), vision=vision == 'true'))
    (work / 'production-cases.json').write_text(json.dumps(cases, indent=2))
    (work / 'catalog-manifest.json').write_text(json.dumps(models, indent=2))
    (work / 'java-command.json').write_text(json.dumps(java))
    inputs = [ROOT / 'core/ai/src/main/java/com/mrperfectlyfine/petu/core/ai/provider/local/LocalLlmProvider.kt',
              ROOT / 'core/ai/src/main/java/com/mrperfectlyfine/petu/core/ai/provider/local/LocalResponseSchema.kt']
    inputs.extend(ROOT.glob('feature/*/src/main/java/com/mrperfectlyfine/petu/feature/*/domain/ai/*.kt'))
    (work / 'source.json').write_text(json.dumps(dict(
        source_sha=subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
        dirty=bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=ROOT, text=True).strip()),
        runtime='LiteRT-LM 0.17.1 Linux x86_64 CPU',
        inputs={str(p.relative_to(ROOT)): sha(p) for p in inputs},
        harness_sha256=sha(Path(__file__).resolve()),
        exporter_sha256=sha(Path(__file__).with_name('FunctionalCases.java'))), indent=2))
    return models, cases


def quality(name, value):
    if name == 'captured_message_title':
        return 'swiggy' in value['title'].casefold()
    if name == 'spend_text_category':
        return value['category'] == 'FOOD_DELIVERY'
    if name in ('rule_analysis', 'explicit_reanalysis_new_message'):
        expected = 15050 if name == 'rule_analysis' else 22575
        return (value['amountMinor'] == expected and value['direction'].strip().upper() == 'DEBIT'
                and value['category'].strip().casefold() in {'food_delivery', 'food delivery'} and 'swiggy' in value['title'].casefold())
    rows = value.get('nutrients', value.get('targets', []))
    a = {row['name']: row['amount'] for row in rows}
    if len(rows) != 26 or len(a) != 26 or any(not math.isfinite(n) or n < 0 for n in a.values()):
        return False
    kcal, protein, fat, carbs = (a[k] for k in ['Calories', 'Protein', 'Fat', 'Carbohydrates'])
    if kcal <= 0 or not .70 * (4 * protein + 4 * carbs + 9 * fat) <= kcal <= 1.4 * (4 * protein + 4 * carbs + 9 * fat):
        return False
    if name == 'nutrition_text':
        return 220 <= kcal <= 400 and 7 <= protein <= 20 and 35 <= carbs <= 65 and 3 <= fat <= 12
    if name in ('nutrition_ai_edit', 'nutrition_two_eggs'):
        return 130 <= kcal <= 180 and 10 <= protein <= 15 and 8 <= fat <= 13
    if name == 'nutrition_targets':
        return 1800 <= kcal <= 3300 and 45 <= protein <= 200 and carbs > 0 and fat > 0
    if name == 'nutrition_photo':
        return 'apple' in value['foodName'].casefold() and 80 <= kcal <= 350 and 20 <= carbs <= 90 and fat <= 4
    raise ValueError('Unknown scenario')


def worker(work, model_id, case_name, cache_root=None):
    import litert_lm as lm
    import jsonschema
    model = next(m for m in json.loads((work / 'catalog-manifest.json').read_text()) if m['id'] == model_id)
    case = next(c for c in json.loads((work / 'production-cases.json').read_text()) if c['name'] == case_name)
    stage, start = 'engine_init', time.monotonic()
    row = dict(model=model_id, case=case_name, scope='live Linux CPU; physical Android acceptance separate')
    try:
        lm.set_min_log_severity(lm.LogSeverity.ERROR)
        schema = dict(case['schema'], **{'x-guidance': {'whitespace_pattern': '[ \\n\\r\\tĠĊ▁]*'}})
        cache = cache_root / model_id if cache_root else ':nocache'
        if cache_root:
            cache.mkdir(parents=True, exist_ok=True, mode=0o700)
        # Optional valid shared cache matches production. Default uncached mode
        # retains weights/results without duplicating the whole catalog on disk.
        with lm.Engine(str(work / 'weights' / (model_id + '.litertlm')),
                       backend=lm.Backend.CPU(thread_count=4),
                       vision_backend=lm.Backend.CPU() if case_name == 'nutrition_photo' else None,
                       cache_dir=str(cache), enable_speculative_decoding=False) as engine:
            stage = 'conversation_init'
            with engine.create_conversation(
                system_message=case['system'] + '\n\nReturn compact JSON only, following the requested structure.',
                sampler_config=lm.SamplerConfig(top_k=1, top_p=1., temperature=0., seed=0),
                thinking_config=lm.ThinkingConfig(enable_thinking=False),
                max_output_tokens=case['max_output_tokens'],
                constrained_decoding_config=lm.ConstrainedDecodingConfig(
                    enable=True, provider=lm.LiteRtLmConstraintProviderType.LL_GUIDANCE)) as conv:
                stage = 'generation'
                message = lm.Contents.of(lm.Content.ImageBytes((work / 'photo.png').read_bytes())) if case_name == 'nutrition_photo' else case['user']
                response = conv.send_message(message, response_format=lm.ResponseFormat.json(schema),
                                             thinking_config=lm.ThinkingConfig(enable_thinking=False),
                                             max_output_tokens=case['max_output_tokens'])
                raw = ''.join(p.get('text', '') for p in response.get('content', []) if p.get('type') == 'text')
                (work / 'raw' / (model_id + '-' + case_name + '.json')).write_text(raw)
                stage = 'schema_validation'
                jsonschema.validate(json.loads(raw), case['schema'])
                row['schema_valid'] = True
                stage = 'production_serializer'
                command = json.loads((work / 'java-command.json').read_text())
                typed = subprocess.check_output(command + [case_name, base64.b64encode(raw.encode()).decode()],
                                                text=True, stderr=subprocess.PIPE)
                value = json.loads(typed)
                (work / 'typed' / (model_id + '-' + case_name + '.json')).write_text(typed)
                row['typed_valid'] = True
                row['quality_valid'] = quality(case_name, value)
                row['status'] = 'pass' if row['quality_valid'] else 'quality_failure'
    except Exception as error:
        row.update(status='failure', stage=stage, error_type=type(error).__name__)
        # Raw diagnostics are restricted to the local synthetic log, never safe reports.
        print('Diagnostic:', str(error), file=sys.stderr)
    row['elapsed_seconds'] = round(time.monotonic() - start, 3)
    row['peak_rss_kib'] = resource.getrusage(resource.RUSAGE_SELF).ru_maxrss
    print(json.dumps(row), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--work-dir', type=Path, required=True)
    parser.add_argument('--export-only', action='store_true')
    parser.add_argument('--download-only', action='store_true')
    parser.add_argument('--models', nargs='+')
    parser.add_argument('--cases', nargs='+', choices=CASES)
    parser.add_argument('--worker', nargs=2)
    parser.add_argument('--timeout', type=int, default=480)
    parser.add_argument('--address-space-gib', type=int, default=13)
    parser.add_argument('--cache-root', type=Path)
    parser.add_argument('--temporary-cache', action='store_true')
    args = parser.parse_args()
    if args.temporary_cache and args.cache_root:
        parser.error('Choose a supplied cache root or a newly owned temporary cache')
    if args.address_space_gib <= 0 or args.timeout <= 0:
        parser.error('Resource limits must be positive')
    if args.cache_root and args.cache_root.resolve().is_relative_to(ROOT):
        parser.error('Cache files must stay outside the source checkout')
    work = args.work_dir.resolve()
    if work.is_relative_to(ROOT):
        raise SystemExit('Use scratch outside the source checkout')
    work.mkdir(parents=True, exist_ok=True)
    if args.worker:
        worker(work, *args.worker, args.cache_root)
        return
    base = work
    if not args.export_only and not args.download_only:
        # Never replace a previous run's outputs, contracts or source receipts.
        run_id = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%S') + '-' + str(time.time_ns())
        work = base / 'runs' / run_id
        work.mkdir(parents=True)
        (work / 'weights').symlink_to(base / 'weights', target_is_directory=True)
        (work / 'photo.png').symlink_to(base / 'photo.png')
        print('Run directory:', work, flush=True)
    models, cases = export(work)
    if args.export_only:
        print('Exported', len(models), 'catalog models and', len(cases), 'compiled scenarios')
        return
    for directory in ('raw', 'typed', 'logs'):
        (work / directory).mkdir(exist_ok=True)
    if args.models:
        unknown = set(args.models) - {m['id'] for m in models}
        if unknown:
            raise SystemExit('Unknown model IDs: ' + ', '.join(sorted(unknown)))
        models = [m for m in models if m['id'] in args.models]
    if args.download_only:
        download(work, models)
        return
    if args.cases:
        cases = [c for c in cases if c['name'] in args.cases]
    for model in models:
        path = work / 'weights' / (model['id'] + '.litertlm')
        if not path.is_file() or sha(path) != model['sha256']:
            raise SystemExit('Missing or unverified weights: ' + model['id'])
        if model['vision'] and any(c['name'] == 'nutrition_photo' for c in cases):
            if not (work / 'photo.png').is_file() or sha(work / 'photo.png') != PHOTO_SHA:
                raise SystemExit('Provide the pinned public apple photo fixture described in FUNCTIONAL-TESTING')
        cache_context = (tempfile.TemporaryDirectory(prefix='petu-functional-cache-')
                         if args.temporary_cache else nullcontext(args.cache_root))
        # Only this newly owned scratch cache is disposed; weights and all results
        # are retained. Existing supplied cache roots are never removed.
        with cache_context as active_cache_root:
            for case in cases:
                row = dict(model=model['id'], case=case['name'])
                if case['name'] == 'nutrition_photo' and not model['vision']:
                    row['status'] = 'expected_text_only_restriction'
                else:
                    log = work / 'logs' / (model['id'] + '-' + case['name'] + '.log')
                    command = ['/usr/bin/prlimit', '--as=' + str(args.address_space_gib * 1024**3), '--core=0', '--',
                               sys.executable, str(Path(__file__).resolve()), '--work-dir', str(work),
                               '--worker', model['id'], case['name']]
                    if active_cache_root:
                        command += ['--cache-root', str(Path(active_cache_root).resolve())]
                    with log.open('w') as stream:
                        try:
                            run = subprocess.run(command, stdout=subprocess.PIPE, stderr=stream,
                                                 text=True, timeout=args.timeout)
                            (log.with_suffix('.stdout')).write_text(run.stdout)
                            rows = [json.loads(s) for s in run.stdout.splitlines() if s.startswith('{')]
                            row = rows[-1] if rows else dict(row, status='native_process_failure', returncode=run.returncode)
                        except subprocess.TimeoutExpired:
                            row.update(status='timeout', limit_seconds=args.timeout)
                row['test_address_space_gib'] = args.address_space_gib
                row['test_cache_mode'] = 'valid_shared' if active_cache_root else 'uncached'
                with (work / 'results.jsonl').open('a') as stream:
                    stream.write(json.dumps(row) + '\n')
                print(row['model'], row['case'], row['status'], flush=True)


if __name__ == '__main__':
    main()
