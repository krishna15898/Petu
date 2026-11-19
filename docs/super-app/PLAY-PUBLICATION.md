# Google Play distribution

Technical preparation for the private Petu repository. Launch decisions, acceptance
results and the remaining publication work belong in the
[Notion project](https://app.notion.com/p/3f3c522b1f6881aeb585d5f404fbe6c9).
This procedure does not publish or change repository visibility.

## Identity and signing

The installed application ID and current source namespace are `com.mrperfectlyfine.petu`.
Use that exact package when creating the Play app. Previous sideloaded installs are
separate Android apps; transfer data with encrypted export/import as described in
[Data and backup](02-data-and-backup.md#publication-identity-and-transfer). Do not
promise an in-place Play update from an earlier package.

Confirm Play App Signing enrollment and the app-signing certificate before the
first upload. The Play upload key and app-signing key have different roles; never
generate/replace either implicitly or retrieve private keys from CI. The current
GitHub release path retains its approved certificate. A package rename does not
change names inside existing public signing certificates or Git history; review
those separately if the publication identity needs a pseudonymous signer. Follow
[Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756).

## APK releases and Play bundles

The [normal release procedure](SDLC.md#release-procedure) builds APKs on a ready PR
and promotes the saved APK after merge without running Gradle. Keep that flow intact.
All tests and lint run locally, before pushing.

The same trusted PR build now assembles and retains a separate unsigned Play bundle
artifact with credential-free inputs and source/input/hash provenance.
Use `play-bundle-pr-<pr>-<run>-<attempt>` from that successful owner-built run when
preparing upload signing; it expires after three days. Keep it separate from the
two-file APK candidate consumed by main. Local unsigned bundles are preparation
evidence. Future Google Health re-enablement additionally requires the installed
package/certificate to be registered in its enabled Cloud project. Neither a local test
signature nor an Actions artifact is a Play-upload signature. Verify the registered
upload certificate before signing; this does not change automatic APK publication.

Google Play's new-app submission uses an Android App Bundle (`.aab`), not the GitHub
APK. An APK cannot be converted into its original bundle. Build the bundle from the
same verified source and explicit version inputs during preparation, before any
publication step. See [release formats](https://support.google.com/googleplay/android-developer/answer/9859348).

Use JDK 17, the configured Android SDK and a clean, verified checkout. Set
`PETU_VERSION_CODE` and `PETU_VERSION_NAME` explicitly; the code must exceed all
previous Play/installable releases. Do not ship the local development defaults.
All builds ship without provider API keys, as specified in
[ADR-003](adr/ADR-003-llm-provider-abstraction.md). Google authorization uses registered Android package/certificate identity; CI supplies
no OAuth credential. Old personal keys in already distributed APKs must be revoked at
the provider; deleting a GitHub secret cannot revoke those copies.

```bash
bash scripts/codespaces-verify.sh
./gradlew :app:bundleRelease
python3 .github/scripts/verify_native_alignment.py app/build/outputs/apk/release/app-release-unsigned.apk
python3 .github/scripts/verify_native_alignment.py app/build/outputs/bundle/release/app-release.aab
```

The signing configuration can change the APK filename; inspect the actual output.
Do not supply production signing credentials for an unsigned preparation build.
An upload-ready AAB requires the approved upload identity and JAR signing; APK
`apksigner` commands do not sign bundles. Keep unsigned preparation artifacts out of
published releases. Do not upload or roll out from these preparation commands.

## Prepare a Play draft from GitHub

Open **Actions → Prepare Play draft → Run workflow** on `main`. Leave the
release as `latest` to use GitHub's latest published stable release, or copy an
exact tag from [Petu releases](https://github.com/krishna15898/Petu/releases).
The workflow resolves the tag once and uses it for the draft and both downloads.
GitHub's native form supports fixed dropdown options. The Releases page lets
you browse older tags newest first.

| Destination | Who can receive the update after rollout |
| --- | --- |
| `internal` (default) | The internal testing group |
| `alpha` | Petu's existing invited closed testers, including the production-access test |
| `beta` | People who join the open test. For new personal accounts, Play unlocks open testing after granting production access. |

For a first upload, the workflow verifies the selected release's original CI
bundle and signs it with the upload key. This bundle is retained for three days
after the PR build. To move an existing Play version to another track, select the
same tag and the new destination. The workflow verifies the Play-signed APK's
package, version code, version name and certificate before reusing that bundle.
This works after the original CI bundle expires. Only the destination track
is edited. A destination with an unpublished release or the same active version
stops the run before the track update.

The workflow carries forward active releases, commits a draft and asks Play
to hold changes for review. If Play explicitly requires
omitting that optional parameter, it commits the same draft with the active-review
protection still enabled. Other commit errors stop the run and report Play's
reason when available. You control rollout in Play Console. A 404 during the release-history check stops
the workflow before upload. Check the named track under **Testing** in Play Console.
After merging a workflow fix, start a fresh run on `main` to use the updated code.

For a first upload, the workflow downloads and verifies the universal APK after
Play saves the draft. If APK generation takes longer, you can later download
**Signed, universal APK** from the bundle's Downloads tab. The
run artifact contains the verified APK for three days. Select **Also attach the
verified Play-signed APK** to make `petu-play-signed.apk` downloadable from the
selected GitHub Release as well. An identical existing attachment is accepted.
This checkbox only controls where the file is available. Play signs the APK
in either case.

### One-time setup

1. In GitHub **Settings → Environments**, create `play-draft-signing` and select
   only the `main` deployment branch. Add these environment secrets. The alias
   and certificate fingerprints are public and go in environment variables.

   | Secret | Value |
   | --- | --- |
   | `PLAY_UPLOAD_KEYSTORE_BASE64` | Base64 of the existing encrypted `petu-upload.jks` |
   | `PLAY_UPLOAD_STORE_PASSWORD` | Existing keystore password |
   | `PLAY_UPLOAD_KEY_PASSWORD` | Existing private-key password, if different |

   From the owner's computer, stream the keystore directly into the secret:

   ```bash
   base64 < "$HOME/Petu-signing/petu-upload.jks" | tr -d '\n' | \
     gh secret set PLAY_UPLOAD_KEYSTORE_BASE64 --repo krishna15898/Petu --env play-draft-signing
   ```

2. Enable the Google Play Android Developer API in a Google Cloud project and
   create a service account. Invite it through **Play Console → Users and
   permissions**. Give it Petu's read access and **Release apps to testing tracks**.
   Set up GitHub OIDC Workload Identity Federation for that service account so the
   workflow can get a short-lived access token. Map `attribute.repository_id` to
   `assertion.repository_id` and restrict the provider to the repository and
   workflow with this condition:

   ```text
   assertion.repository_id == '997015420' &&
   assertion.ref == 'refs/heads/main' &&
   assertion.workflow_ref == 'krishna15898/Petu/.github/workflows/play-draft.yml@refs/heads/main'
   ```

   Grant the pool principal for `attribute.repository_id/997015420` the
   **Workload Identity User** role on the service account. See the
   [Play API setup](https://developers.google.com/android-publisher/getting_started)
   and [GitHub-to-Google federation setup](https://github.com/google-github-actions/auth#setup)
   for the provider and IAM steps.

3. Add the following variables to the `play-draft-signing` environment.

   | Variable | Value |
   | --- | --- |
   | `PLAY_WIF_PROVIDER` | Full Google Cloud workload identity provider resource name |
   | `PLAY_SERVICE_ACCOUNT` | Play-authorized service account email |
   | `PLAY_UPLOAD_KEY_ALIAS` | Alias in the upload keystore, currently `petu-upload` |
   | `PLAY_UPLOAD_CERT_SHA256` | SHA-256 under **Upload key certificate** in Play Console |
   | `PLAY_APP_SIGNING_CERT_SHA256` | SHA-256 under **App signing key** for the intended Play-signed APK |

## Artifact checks

Use an official, verified local bundletool installation for these checks:

```bash
bundletool validate --bundle=app/build/outputs/bundle/release/app-release.aab
bundletool dump manifest --bundle=app/build/outputs/bundle/release/app-release.aab --module=base
bundletool dump config --bundle=app/build/outputs/bundle/release/app-release.aab
```

Check the actual base manifest's application ID, version code/name and target SDK
against the plan. APK output metadata does not establish the AAB's version. Verify
`PAGE_ALIGNMENT_16K` in the bundle config, then inspect Play/bundletool-generated
APKs too. Keep these separate:

- Native ELF `PT_LOAD` alignment: the local validator checks every packaged native
  library, including CameraX and local-model runtimes. A 4 KB-linked library cannot
  be repaired by ZIP alignment.
- APK ZIP alignment: run SDK `zipalign -c -P 16 4` on the final APK.
- Runtime acceptance: load/use the app and native camera/model paths on a 16 KB
  Android environment. A package check or a 4 KB emulator does not establish this.

See [Android page-size guidance](https://developer.android.com/guide/practices/page-sizes)
and [bundletool](https://developer.android.com/tools/bundletool).

Inspect the final merged permissions and required features. Camera/autofocus and
Wi-Fi hardware are optional because text/gallery/local tracking remain available.
Do not introduce raw SMS/call-log, broad media/storage or installed-app-list access
as a shortcut. Notification access is explicitly disclosed and consented to; gallery
selection and speech recognition use system entry points.

## Public information and declarations

Google Health/Fitbit sync is disabled for the first public release. Google OAuth
branding/domain/scope verification and Health API security review are future
re-enablement prerequisites, not current launch gates. Play Health apps and Data
safety declarations still apply to Nutrition/Period and the actual remaining
optional transfers. A public privacy/support website is still required; a paid
custom domain is not required just for hosting the Play privacy policy.

The source stays private. A public privacy-policy URL must be accessible without
repository access and must be reachable inside the app. Maintain accurate data-flow,
retention/deletion, backup, third-party AI, notification-access and nearby
sharing disclosures. Local-first does not mean every operation stays on-device.
Use the [threat model](../threat-model.md) and actual provider configuration as inputs,
not an assumption that optional transfers are exempt from disclosure.

Complete Console Data safety, Health apps, Financial features, foreground-service,
audience/content-rating, ads, app-access and support declarations against the final
artifact. Nutrition estimates and cycle/fertility predictions need appropriate
limitations and professional-advice wording. Third-party libraries and downloaded
models require their applicable license/notice inventory; the private repository
does not make Petu open source or remove third-party obligations.

Store listings, screenshots/demo videos, account verification, testing eligibility,
signing enrollment and rollout approval are tracked with evidence in Notion.
Console-specific requirements depend on the actual developer account; do not mark
them complete from source inspection. Build success is not Play acceptance.

## In-app documents

Settings → About Petu provides offline Privacy policy, Health information and
Third-party notices from `app/src/main/assets/legal`. The privacy text is also the
source for the publicly hosted policy; keep the public copy synchronized. Do not
use a private repository URL for Play's policy field. Period's calendar displays
its estimation/contraception limitation directly; Nutrition target setup retains
its professional-advice disclaimer.

The notices include resolved runtime module coordinates, complete embedded library
and native notices, font OFL texts and local-model terms. Preserve the full native
notice instead of replacing it with a generic Apache statement. The inventory is
conservative about R8 removal; missing original conversion checkpoint provenance
and custom model-license eligibility still require review before Play rollout.
Adding notices does not relicense Petu or make the repository public.
