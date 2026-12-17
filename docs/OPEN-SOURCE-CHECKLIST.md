# Open-source publication checklist

Use this checklist before changing repository visibility. Checks reflect the review of
`682e27af04e4dae712dc747843103524ebea83c5` and the repository-side changes in this
readiness PR. A completed check applies to the source revision or release artifact
inspected. Recheck any affected item at the exact revision selected for publication.

## Release blockers and owner review

- [ ] Confirm publication and redistribution rights, including prior contributions,
  copied assets, bundled libraries and separately downloaded model terms.
- [ ] Decide whether to retain existing Git history or publish a reviewed snapshot.
  Review historical author metadata, attachments, artifacts, logs and private links.
- [ ] Set and verify default-branch and release-tag protection, required CI checks,
  Actions and fork permissions, private security reporting, and access for third-party apps.
- [ ] Verify release environment and secret scope, owner-only Play rollout,
  Google workload identity trust, and the permissions of the draft service account.
- [ ] Verify the Guava and Gradle updates in the Android build and test gates, then
  rescan the resolved build and test graph for other advisories. The release
  runtime now resolves Guava 33.7.2-android, the fix listed for
  [GHSA-xxph-c9ww-hj94](https://osv.dev/vulnerability/GHSA-xxph-c9ww-hj94).
- [ ] Run the credential-free Android build and local test/lint gates with SDK
  Platform 37.2 and Build Tools 36.0.0 installed. Run the local-mode device checks.

## Local-model privacy verification

Use synthetic inputs on a supported physical Android device. The local inference
provider exits early on emulators. Install the model, disconnect from the network,
and exercise each local inference flow. Repeat with networking available while
observing outbound traffic. Verify that prompts, media and results stay on the device, including on
failure and explicit retry. Check that local mode does not fall back to a cloud
provider. Review model downloads, telemetry, nearby sharing, exports and optional
cloud features separately. Record the source commit and APK digest used for the check.

## Individual checks

### 1. Secrets and credentials

- [ ] 01.01 API keys and access tokens
- [ ] 01.02 OAuth client secrets
- [ ] 01.03 Firebase Admin SDK credentials
- [ ] 01.04 Google Cloud service account JSON files
- [ ] 01.05 AWS credentials
- [ ] 01.06 Database credentials and connection strings
- [ ] 01.07 JWT signing secrets
- [ ] 01.08 Encryption keys and private certificates
- [ ] 01.09 GitHub personal access tokens
- [ ] 01.10 Third-party service credentials
- [ ] 01.11 Webhook URLs containing secrets
- [ ] 01.12 Hardcoded usernames and passwords
- [ ] 01.13 Production test account credentials
- [ ] 01.14 Private Maven repository credentials
- [ ] 01.15 AI provider API keys (OpenAI, Gemini, etc.)

### 2. Git history

- [ ] 02.01 Scan the entire Git history for secrets.
- [ ] 02.02 Check all branches, including abandoned ones.
- [ ] 02.03 Check tags and previous releases.
- [ ] 02.04 Check deleted files and old configuration files.
- [ ] 02.05 Check commit messages for sensitive information.
- [x] 02.06 Check Git LFS files.
- [ ] 02.07 Check old pull requests and review comments.
- [ ] 02.08 Check previous GitHub Actions logs and artifacts.
- [ ] 02.09 Check GitHub issues, discussions and wiki pages.
- [ ] 02.10 Check commit author names and personal email addresses.

### 3. Android signing

- [ ] 03.01 No release keystores committed.
- [ ] 03.02 No upload keystores committed.
- [ ] 03.03 No keystore passwords committed.
- [ ] 03.04 No private signing keys in Git history.
- [ ] 03.05 Signing credentials stored securely outside the repository.
- [ ] 03.06 Secure, encrypted backups of signing material.
- [ ] 03.07 Google Play App Signing configured where applicable.
- [ ] 03.08 Release signing restricted to trusted maintainers.
- [ ] 03.09 CI/CD signing credentials protected from external contributors.
- [ ] 03.10 Debug builds work without release signing credentials.
- [x] 03.11 Official release verification information documented.

### 4. Backend and APIs

- [ ] 04.01 Every protected endpoint requires authentication.
- [ ] 04.02 Authorization is enforced server-side.
- [ ] 04.03 Users cannot access other users' data by changing IDs.
- [ ] 04.04 Admin operations require server-side authorization.
- [ ] 04.05 Input validation happens on the backend.
- [ ] 04.06 Rate limiting is configured.
- [ ] 04.07 Abuse prevention and usage quotas are configured.
- [ ] 04.08 Expensive API calls have spending limits or alerts.
- [ ] 04.09 Tokens expire and support revocation.
- [ ] 04.10 Premium features are validated server-side where applicable.
- [ ] 04.11 Google Play purchases are verified securely.
- [ ] 04.12 No development or staging backdoors exist.
- [ ] 04.13 No privileged operations rely solely on client-side flags.
- [ ] 04.14 Production and development environments are separated.

### 5. Firebase and Google Cloud

- [ ] 05.01 Firestore security rules reviewed and tested.
- [ ] 05.02 Realtime Database security rules reviewed and tested.
- [ ] 05.03 Cloud Storage security rules reviewed and tested.
- [ ] 05.04 No unintended public read or write access.
- [ ] 05.05 No Firebase Admin SDK credentials exposed.
- [ ] 05.06 Firebase App Check configured where appropriate.
- [ ] 05.07 Google Cloud API keys restricted to required APIs.
- [ ] 05.08 Android application restrictions configured where supported.
- [ ] 05.09 Package names and signing certificate fingerprints configured correctly.
- [ ] 05.10 Authentication providers reviewed.
- [ ] 05.11 Cloud Functions validate authentication and authorization.
- [ ] 05.12 Billing alerts and usage quotas configured.
- [ ] 05.13 Development and production Firebase projects separated.

### 6. Android app security

- [x] 06.01 Review the merged release AndroidManifest.xml.
- [ ] 06.02 Explicitly configure android:exported appropriately.
- [ ] 06.03 Protect exported activities, services and receivers.
- [ ] 06.04 Review content provider permissions.
- [ ] 06.05 Restrict FileProvider paths.
- [ ] 06.06 Validate deep links and incoming intents.
- [ ] 06.07 Use immutable PendingIntents where possible.
- [ ] 06.08 Remove unnecessary permissions.
- [x] 06.09 Ensure release builds are not debuggable.
- [ ] 06.10 Review Android backup and data extraction rules.
- [ ] 06.11 Disable unnecessary cleartext network traffic.
- [ ] 06.12 No sensitive data unnecessarily stored in plaintext.
- [ ] 06.13 No sensitive data stored in shared external storage.
- [x] 06.14 Use Android Keystore for cryptographic key protection.
- [ ] 06.15 Securely handle authentication and refresh tokens.
- [ ] 06.16 Clear sensitive cached data on logout.
- [ ] 06.17 Review Room databases and DataStore contents.
- [ ] 06.18 Exclude sensitive information from backups.
- [ ] 06.19 Avoid exposing sensitive information through notifications or the clipboard.
- [ ] 06.20 Use HTTPS for production traffic.
- [ ] 06.21 No trust-all SSL certificate managers.
- [ ] 06.22 No disabled hostname verification.
- [ ] 06.23 No debugging certificates trusted in release builds.
- [ ] 06.24 No sensitive request headers or bodies logged.
- [x] 06.25 Review network_security_config.xml.
- [ ] 06.26 Disable unnecessary JavaScript.
- [ ] 06.27 Restrict allowed URLs.
- [ ] 06.28 Review JavaScript interfaces.
- [ ] 06.29 Restrict local file access.
- [ ] 06.30 Disable WebView debugging in release builds.
- [ ] 06.31 Validate externally supplied URLs.

### 7. Privacy and personal information

- [ ] 07.01 Personal email addresses and phone numbers.
- [ ] 07.02 Home addresses.
- [ ] 07.03 Real user information.
- [ ] 07.04 Production database dumps.
- [ ] 07.05 Screenshots containing personal information.
- [ ] 07.06 Real GPS coordinates and location history.
- [ ] 07.07 Device identifiers.
- [ ] 07.08 Crash reports and stack traces containing private data.
- [ ] 07.09 Logcat exports.
- [ ] 07.10 HTTP request and response recordings.
- [ ] 07.11 Analytics exports.
- [ ] 07.12 Real customer support conversations.
- [ ] 07.13 Internal company names or confidential documents.
- [ ] 07.14 Local filesystem paths containing personal usernames.
- [ ] 07.15 Image metadata, including EXIF location data.
- [ ] 07.16 AI assistant conversation exports and private development notes.
- [ ] 07.S01 Verify the free local-model mode keeps inference data on the device

### 8. Git ignore rules and repository hygiene

- [ ] 08.S01 Harden ignore rules for local config, private keys and build outputs
- [x] 08.S02 Keep wrapper, version catalog, schema and safe examples tracked
- [ ] 08.S03 Verify local secrets and release keystores remain untracked

### 9. Dependencies and supply chain

- [ ] 09.01 Update vulnerable dependencies.
- [ ] 09.02 Remove unused dependencies.
- [x] 09.03 Check transitive dependencies.
- [ ] 09.04 Avoid dynamic dependency versions such as 1.+.
- [x] 09.05 Use trusted Maven repositories.
- [ ] 09.06 Review third-party Gradle plugins.
- [ ] 09.07 Enable Gradle dependency verification.
- [x] 09.08 Verify Gradle wrapper integrity.
- [ ] 09.09 Review bundled .jar, .aar and .so files.
- [ ] 09.10 Document proprietary SDK requirements.
- [ ] 09.11 Review dependency licenses.
- [x] 09.12 Enable Dependabot or Renovate.
- [ ] 09.13 Remove dependencies on inaccessible private repositories where possible.
- [x] 09.14 Consider generating a Software Bill of Materials (SBOM).

### 10. GitHub Actions and repository protection

- [ ] 10.01 Enable two-factor authentication for maintainers.
- [ ] 10.02 Protect the default branch.
- [ ] 10.03 Require pull request reviews where practical.
- [ ] 10.04 Require passing CI checks before merging.
- [ ] 10.05 Restrict force pushes and branch deletion.
- [ ] 10.06 Protect release tags.
- [ ] 10.07 Enable GitHub secret scanning and push protection where available.
- [ ] 10.08 Enable Dependabot alerts.
- [ ] 10.09 Enable private vulnerability reporting.
- [ ] 10.10 Review repository collaborators and permissions.
- [ ] 10.11 Review installed GitHub Apps and webhooks.
- [ ] 10.12 Use least-privilege GitHub Actions permissions.
- [x] 10.13 Pin third-party GitHub Actions to reviewed commit SHAs.
- [ ] 10.14 Protect production environments with approval requirements.
- [ ] 10.15 Prevent untrusted pull requests from accessing secrets.
- [x] 10.16 Avoid running untrusted contributions on privileged self-hosted runners.
- [x] 10.17 Review workflows using pull_request_target.
- [ ] 10.18 Ensure build logs and artifacts contain no credentials.
- [ ] 10.S01 Verify only the owner can initiate or rerun Play signing
- [ ] 10.S02 Verify only the owner can authorize Play publication
- [ ] 10.S03 Verify only authorized identities can publish GitHub Releases

### 11. Licensing and intellectual property

- [ ] 11.01 You own the rights to the code.
- [ ] 11.02 Your employment or client agreements permit publication.
- [ ] 11.03 Previous contributors' rights are accounted for.
- [ ] 11.04 Third-party library licenses are compatible.
- [ ] 11.05 Copied code snippets have appropriate licenses and attribution.
- [ ] 11.06 Fonts permit redistribution.
- [ ] 11.07 Icons and illustrations permit redistribution.
- [ ] 11.08 Images, audio and animations permit redistribution.
- [ ] 11.09 Bundled datasets and ML models permit redistribution.
- [ ] 11.10 Proprietary SDK agreements allow your intended distribution.
- [ ] 11.11 Required copyright and attribution notices are included.
- [ ] 11.12 App name, logo and trademark usage are clearly addressed.
- [ ] 11.S01 Select and add a top-level project license

### 12. Build and contributor setup

- [x] 12.01 Document the required JDK version.
- [x] 12.02 Document the Android SDK requirements.
- [ ] 12.03 Document the Android Studio version.
- [x] 12.04 Include the Gradle wrapper.
- [x] 12.05 Provide example configuration files.
- [ ] 12.06 Document environment variables.
- [ ] 12.07 Remove hardcoded absolute filesystem paths.
- [ ] 12.08 Remove dependencies on your local machine.
- [ ] 12.09 Provide mock data or a demo environment.
- [ ] 12.10 Allow debug builds without production credentials.
- [ ] 12.11 Document how external services can be configured.
- [ ] 12.12 Verify that a fresh clone builds successfully.
- [ ] 12.13 Verify that tests run successfully.
- [x] 12.14 Verify that release builds work in your trusted environment.

### 13. Maintainability

- [ ] 13.01 Remove dead code.
- [ ] 13.02 Remove obsolete commented-out implementations.
- [ ] 13.03 Review TODOs, FIXMEs and temporary workarounds.
- [ ] 13.04 Remove debugging backdoors.
- [ ] 13.05 Remove unnecessary logging.
- [ ] 13.06 Remove unused resources.
- [ ] 13.07 Use consistent naming conventions.
- [x] 13.08 Document architectural decisions.
- [ ] 13.09 Document complex business logic.
- [ ] 13.10 Organize modules and packages consistently.
- [x] 13.11 Add meaningful unit tests.
- [ ] 13.12 Add integration and UI tests for critical flows.
- [ ] 13.13 Test database migrations.
- [ ] 13.14 Set up automated formatting and static analysis.
- [ ] 13.15 Resolve significant Android Lint warnings.
- [ ] 13.16 Verify R8 rules and release build behavior.

### 14. Documentation and community

- [x] 14.R01 README — What the app does
- [ ] 14.R02 README — Why it exists
- [ ] 14.R03 README — Screenshots or a demo
- [ ] 14.R04 README — Key features
- [x] 14.R05 README — Supported Android versions
- [ ] 14.R06 README — Technology stack
- [ ] 14.R07 README — Installation instructions
- [ ] 14.R08 README — Build instructions
- [ ] 14.R09 README — Configuration requirements
- [x] 14.R10 README — Architecture overview
- [ ] 14.R11 README — Privacy and data collection
- [ ] 14.R12 README — Contribution guidelines
- [ ] 14.R13 README — Roadmap
- [ ] 14.R14 README — Known limitations
- [ ] 14.R15 README — License
- [ ] 14.R16 README — Official download locations
- [ ] 14.S01 Verify contributor documentation and repository community files
- [ ] 14.S02 Verify private vulnerability contact and supported versions
- [ ] 14.S03 Review private planning links in public-facing documentation
- [ ] 14.V01 SECURITY.md — How to privately report vulnerabilities
- [ ] 14.V02 SECURITY.md — Supported versions
- [ ] 14.V03 SECURITY.md — Expected response times
- [ ] 14.V04 SECURITY.md — Responsible disclosure process
- [ ] 14.V05 SECURITY.md — Which security issues are in scope

### 15. Impersonation and abuse

- [x] 15.01 Clearly identify the official application ID.
- [ ] 15.02 Clearly identify official distribution channels.
- [x] 15.03 Publish the official signing certificate SHA-256 fingerprint.
- [ ] 15.04 Document your branding and trademark policy.
- [ ] 15.05 Separate official production infrastructure from community builds.
- [ ] 15.06 Restrict third-party API keys appropriately.
- [ ] 15.07 Prevent unauthorized builds from consuming unrestricted paid resources.
- [ ] 15.08 Consider Play Integrity API where appropriate.
- [ ] 15.09 Implement spending controls on paid APIs.
- [ ] 15.10 Document whether unofficial builds are supported.
- [ ] 15.11 Ensure your business model can tolerate legal forks.

### 16. Final audit and release decision

- [ ] 16.A01 Final audit — Full Git history secret scan
- [ ] 16.A02 Final audit — Signing key and credential audit
- [ ] 16.A03 Final audit — Backend authentication and authorization review
- [ ] 16.A04 Final audit — Firebase and cloud security review
- [ ] 16.A05 Final audit — Personal information and privacy audit
- [ ] 16.A06 Final audit — License and intellectual property audit
- [ ] 16.A07 Final audit — GitHub Actions and permissions review
- [ ] 16.A08 Final audit — Android application security review
- [ ] 16.A09 Final audit — Dependency vulnerability scan
- [ ] 16.A10 Final audit — Fresh clone and build verification
- [ ] 16.A11 Final audit — Release APK security analysis
- [ ] 16.A12 Final audit — Code cleanup and automated tests
- [ ] 16.A13 Final audit — Documentation and community setup
- [ ] 16.A14 Final audit — Final review by another developer
- [ ] 16.Q01 Can someone read my entire Git history without discovering any usable secrets?
- [ ] 16.Q02 Can someone build my app without accessing my production credentials?
- [ ] 16.Q03 Can someone modify every line of my client code without gaining unauthorized backend privileges?
- [ ] 16.Q04 Can someone fork my app without generating uncontrolled costs for me?
- [ ] 16.Q05 Are my release signing keys completely protected?
- [ ] 16.Q06 Can an external contributor submit a malicious pull request without gaining access to my CI/CD secrets?
- [ ] 16.Q07 Have I removed all private and sensitive user information?
- [ ] 16.Q08 Do I have the legal right to distribute everything in the repository?
- [ ] 16.Q09 Can a stranger successfully build and run the app by following the README?
- [ ] 16.Q10 Can a security researcher privately report a vulnerability to me?
- [x] 16.S01 Confirm Android APK integrity, signature, merged manifest and native packaging
- [ ] 16.S02 Review publication status with a second reviewer
- [ ] 16.S03 Make the final decision to publish
