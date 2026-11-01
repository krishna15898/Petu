"""Release rejection boundaries; synthetic metadata, no keys or network."""
import unittest
import json
import os
from pathlib import Path
import tempfile
import zipfile
from types import SimpleNamespace
from unittest.mock import patch

import release_delivery as delivery


def manifest():
    return dict(schema=1, repository=delivery.REPO, source_sha="a"*40,
                source_fingerprint="b"*64, tag="v2.19.0-rc.136.1", prerelease=True,
                version_name="2.19.0-rc.136.1", version_code=719,
                package=delivery.PACKAGE, certificate_sha256=delivery.CERT,
                unsigned_sha256="c"*64, build_inputs_sha256="f"*64, unit_reports_sha256="9"*64, baked_inputs_present=True,
                baseline=dict(tag="v2.18.3", apk_sha256="d"*64,
                              certificate_sha256=delivery.CERT, version_code=706),
                verification=dict(scope="local", unit_totals=dict(tests=622,failures=0,errors=0,skipped=0),
                                  **dict.fromkeys(["preflight","units","helpers","lint","debug",
                                      "android_test_sources","release","jni","routes","versions"],"passed")))


class ReleaseGuards(unittest.TestCase):
    def test_staging_is_labelled_unsigned_without_changing_final_release_notes(self):
        m=manifest();notes='Locally verified delivery notes.'
        for tag in (delivery.staging_tag(m['tag']),m['tag']):
            result=SimpleNamespace(returncode=0,stdout=json.dumps(dict(
                draft=True,target_commitish=m['source_sha'],tag_name=tag)))
            with patch.object(delivery,'require_absent_release'),patch.object(delivery.subprocess,'run',return_value=result) as request:
                delivery.create_draft(tag,m,notes)
                body=json.loads(request.call_args.kwargs['input'])
                self.assertEqual(body['body'],notes)
                self.assertEqual('UNSIGNED STAGING — DO NOT INSTALL' in body['name'],tag!=m['tag'])

    def test_blocked_upload_host_fails_before_staging(self):
        with patch.object(delivery.urllib.request,'urlopen',side_effect=OSError('blocked')):
            with self.assertRaisesRegex(ValueError,'no draft created'):delivery.upload_host_guard()

    def test_drafts_are_found_and_block_recreation(self):
        draft=dict(tag_name='petu-staging-v2.19.0-rc.136.1',draft=True,id=7)
        with patch.object(delivery,'api',return_value=[draft]):
            self.assertEqual(delivery.find_release(draft['tag_name']),draft)
            with self.assertRaises(ValueError):delivery.require_absent_release(draft['tag_name'])
        with patch.object(delivery,'api',return_value=[draft,draft]):
            with self.assertRaisesRegex(ValueError,'duplicate'):delivery.find_release(draft['tag_name'])
        with patch.object(delivery,'api',side_effect=RuntimeError('auth failure')):
            with self.assertRaises(RuntimeError):delivery.require_absent_release(draft['tag_name'])

    def test_draft_lookup_includes_later_pages(self):
        first=[dict(tag_name='other') for _ in range(100)]
        draft=dict(tag_name='desired',draft=True,id=9)
        with patch.object(delivery,'api',side_effect=[first,[draft]]) as api:
            self.assertEqual(delivery.find_release('desired'),draft)
            self.assertIn('page=2',api.call_args.args[0])

    def test_private_staging_and_final_assets_cannot_be_confused(self):
        tag='v2.19.0-rc.136.1'
        self.assertEqual(delivery.staging_tag(tag),'petu-staging-'+tag)
        names=[delivery.SIGNED,'signed-build.json','SHA256SUMS',delivery.MANIFEST,delivery.UNIT_REPORTS]
        delivery.final_assets_guard(dict(assets=[dict(name=n) for n in names]))
        for bad in (names+[delivery.UNSIGNED],names+[delivery.SIGNED],names[1:],
                    [delivery.UNSIGNED,delivery.MANIFEST,delivery.UNIT_REPORTS]):
            with self.subTest(bad=bad),self.assertRaises(ValueError):
                delivery.final_assets_guard(dict(assets=[dict(name=n) for n in bad]))

    def test_pinned_signer_rejects_changed_code_nonowner_or_shared_checkout(self):
        args=SimpleNamespace(command='sign',trusted_signer_sha='a'*40,candidate_directory='/tmp/candidate',
                             tag='v2.19.0-rc.136.1',source='b'*40,manifest_sha='c'*64)
        env=dict(GITHUB_REPOSITORY=delivery.REPO,GITHUB_EVENT_NAME='workflow_dispatch',
                 GITHUB_ACTOR='krishna15898',GITHUB_TRIGGERING_ACTOR='krishna15898')
        with patch.dict(os.environ,env),patch.object(delivery,'run',return_value='d'*40),patch.object(delivery,'api') as api:
            with self.assertRaisesRegex(ValueError,'immutable pin'):delivery.sign(args)
            api.assert_not_called()
        for key in ('GITHUB_ACTOR','GITHUB_TRIGGERING_ACTOR'):
            with self.subTest(key=key),patch.dict(os.environ,dict(env,**{key:'collaborator'})), \
                 patch.object(delivery,'run',return_value='a'*40),patch.object(delivery,'api') as api:
                with self.assertRaisesRegex(ValueError,'owner-initiated'):delivery.sign(args)
                api.assert_not_called()
        args.candidate_directory=str(Path(delivery.__file__).resolve().parents[2])
        with patch.dict(os.environ,env),patch.object(delivery,'run',return_value='a'*40),patch.object(delivery,'api') as api:
            with self.assertRaisesRegex(ValueError,'separate'):delivery.sign(args)
            api.assert_not_called()

    def test_signing_requires_owner_approval_and_exact_allowed_branch(self):
        environment=dict(can_admins_bypass=False,
            protection_rules=[dict(type='required_reviewers',reviewers=[dict(reviewer=dict(id=delivery.OWNER_ID))])],
            deployment_branch_policy=dict(protected_branches=False,custom_branch_policies=True))
        policies=dict(branch_policies=[dict(name='main',type='branch')])
        with patch.object(delivery,'api',side_effect=[environment,policies]):
            delivery.signing_policy('main')
        for changes in (dict(can_admins_bypass=True),dict(protection_rules=[]),dict(deployment_branch_policy=None)):
            with self.subTest(changes=changes),patch.object(delivery,'api',return_value=dict(environment,**changes)):
                with self.assertRaises(ValueError):delivery.signing_policy('main')
        for policies in (dict(branch_policies=[]),dict(branch_policies=[dict(name='*',type='branch')]),
                         dict(branch_policies=[dict(name='main',type='tag')])):
            with self.subTest(policies=policies),patch.object(delivery,'api',side_effect=[environment,policies]):
                with self.assertRaises(ValueError):delivery.signing_policy('main')

    def test_missing_environment_fails_before_signing(self):
        with patch.object(delivery,'api',side_effect=RuntimeError('environment absent')):
            with self.assertRaises(RuntimeError):delivery.signing_policy('main')

    def test_unit_evidence_requires_every_owner_and_exact_totals(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / 'feature/finance/src/test/java'
            source.mkdir(parents=True)
            (source / 'OwningTest.kt').write_text('synthetic fixture')
            previous = Path.cwd()
            try:
                os.chdir(root)
                for entries, accepted in (
                    ([('feature/finance/build/test-results/testDebugUnitTest/TEST-a.xml',621),
                      ('build-logic/build/test-results/test/TEST-b.xml',1)],True),
                    ([('feature/finance/build/test-results/testDebugUnitTest/TEST-a.xml',622)],False),
                    ([('feature/finance/build/test-results/testDebugUnitTest/TEST-a.xml',620),
                      ('build-logic/build/test-results/test/TEST-b.xml',1)],False),
                    ([('feature/notes/build/test-results/testDebugUnitTest/TEST-a.xml',621),
                      ('build-logic/build/test-results/test/TEST-b.xml',1)],False)):
                    with self.subTest(entries=entries):
                        archive=root/'reports.zip'
                        with zipfile.ZipFile(archive,'w') as z:
                            for name,count in entries:
                                z.writestr(name,f'<testsuite tests="{count}" failures="0" errors="0" skipped="0"/>')
                        m=manifest();m['unit_reports_sha256']=delivery.digest(archive)
                        if accepted:delivery.unit_reports_guard(archive,m)
                        else:
                            with self.assertRaises(ValueError):delivery.unit_reports_guard(archive,m)
            finally:os.chdir(previous)

    def test_changed_unit_archive_rejected_before_parsing(self):
        with tempfile.TemporaryDirectory() as directory:
            archive=Path(directory)/'reports.zip'
            archive.write_bytes(b'tampered evidence')
            with self.assertRaisesRegex(ValueError,'checksum'):
                delivery.unit_reports_guard(archive,manifest())

    def test_valid_prerelease_and_stable_metadata(self):
        delivery.validate_manifest(manifest())
        m=manifest();m.update(tag="v2.19.0",version_name="2.19.0",prerelease=False)
        delivery.validate_manifest(m)

    def test_prerelease_cannot_be_mislabeled_stable(self):
        m=manifest();m["prerelease"]=False
        with self.assertRaises(ValueError):delivery.validate_manifest(m)

    def test_nonmonotonic_code_and_new_certificate_rejected(self):
        for changes in ({"version_code":706},{"version_code":True},{"certificate_sha256":"e"*64},
                        {"package":"other.app"},{"version_name":"2.18.3"}):
            with self.subTest(changes=changes),self.assertRaises(ValueError):
                delivery.validate_manifest(dict(manifest(),**changes))
        m=manifest();m["baseline"]["version_code"]=719
        with self.assertRaises(ValueError):delivery.validate_manifest(m)

    def test_unknown_provenance_or_missing_inputs_rejected(self):
        for k,v in (("schema",2),("source_sha","main"),("tag","--help"),
                    ("unsigned_sha256","bad"),("repository","someone/fork"),("baked_inputs_present",False)):
            with self.subTest(k=k),self.assertRaises(ValueError):
                delivery.validate_manifest(dict(manifest(),**{k:v}))

    def test_skipped_or_failed_local_checks_rejected(self):
        for key in ("preflight","units","helpers","lint","debug","android_test_sources","release","jni","routes","versions"):
            m=manifest();m["verification"][key]="skipped"
            with self.subTest(key=key),self.assertRaises(ValueError):delivery.validate_manifest(m)
        m=manifest();m["verification"]["scope"]="hosted"
        with self.assertRaises(ValueError):delivery.validate_manifest(m)

    def test_failed_skipped_or_missing_retained_units_rejected(self):
        for key,value in (("tests",621),("failures",1),("errors",1),("skipped",1)):
            m=manifest();m["verification"]["unit_totals"][key]=value
            with self.subTest(key=key),self.assertRaises(ValueError):delivery.validate_manifest(m)

    def test_stable_source_must_be_merged_main(self):
        m=manifest();m.update(tag="v2.19.0",version_name="2.19.0",prerelease=False)
        with patch.object(delivery,"run",side_effect=[m["source_sha"],""]), \
             patch.object(delivery.ci,"source_fingerprint",return_value=m["source_fingerprint"]), \
             patch.object(delivery,"api",return_value={"object":{"sha":"e"*40}}), \
             patch.object(delivery.subprocess,"run") as process:
            process.return_value.returncode=1
            with self.assertRaises(ValueError):delivery.source_guard(m)

    def test_changed_checkout_never_signs(self):
        with patch.object(delivery,"run",return_value="e"*40),patch.object(delivery,"api") as api:
            with self.assertRaises(ValueError):delivery.source_guard(manifest())
            api.assert_not_called()

    def test_changed_fingerprint_never_signs(self):
        m=manifest()
        with patch.object(delivery,"run",return_value=m["source_sha"]), \
             patch.object(delivery.ci,"source_fingerprint",return_value="e"*64),patch.object(delivery,"api") as api:
            with self.assertRaises(ValueError):delivery.source_guard(m)
            api.assert_not_called()

    def test_unmerged_prerelease_can_proceed(self):
        m=manifest()
        with patch.object(delivery,"run",side_effect=[m["source_sha"],""]), \
             patch.object(delivery.ci,"source_fingerprint",return_value=m["source_fingerprint"]), \
             patch.object(delivery,"api",return_value={"object":{"sha":"e"*40}}), \
             patch.object(delivery.subprocess,"run") as process:
            process.return_value.returncode=1
            delivery.source_guard(m)

    def test_signing_certificate_rejects_multiple_or_debug_signers(self):
        for text in ("Signer #1 certificate SHA-256 digest: "+"e"*64,
                     "\n".join(["certificate SHA-256 digest: "+delivery.CERT]*2)):
            with patch.object(delivery,"run",return_value=text),patch.object(delivery,"tools"):
                with self.assertRaises(ValueError):delivery.certificate("synthetic.apk")


if __name__ == "__main__":unittest.main()
