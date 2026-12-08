# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project aims to follow
[Semantic Versioning](https://semver.org/) once it reaches 1.0.

## [Unreleased]

## [0.1.3] - 2026-12-06

### Fixed

- TrueMoney messages require ASCII hex and well-formed UTF-16BE; malformed messages are ignored on parse,
  and the builder rejects unpaired surrogates. Valid Thai text, emoji and lowercase hex remain supported.
- Both slip readers require exactly one final root CRC tag `91`, even without field validation.
  Additional root CRC tags are rejected; shortened-final-CRC repair and permissive field extraction remain available.
- `PromptPay.billPayment` rejects an unpaired UTF-16 surrogate in `ref1`, `ref2` or `ref3` with
  `IllegalArgumentException`. Such text was written as-is but counted as U+FFFD (3 bytes) in the TLV length and CRC,
  which a consumer that encodes with `getBytes(UTF_8)` (`?`, 1 byte) would read differently. Valid text, including
  Thai and emoji, is unchanged. `Tag`, `EmvcoQr`, the slip builders and the parsers still accept an unpaired
  surrogate, as before (documented in `Tag` and `docs/SPEC_NOTES.md`).
- `BotBarcode.parse` ignores at most one trailing line ending (`\n` or `\r\n`), as documented. A payload ending
  in two line endings, such as `\n\r\n`, used to lose both and be accepted; it now returns `null`.

### Documentation

- `BotBarcodeInfo.toBillPayment` and `PromptPay.billPayment` document the reference length limits that come from the
  99-byte Bill Payment template (with a 15-digit biller: `ref1` at most 56 bytes, `ref1` + `ref2` at most 52).
- README: the Java parsing example null-checks its result; the CRC case rule and the `validateFields` scope of the
  slip and barcode readers are stated accurately.

### Tests

- The CRC "control characters are not case-folded into hex digits" checks now run on a fixture whose CRC contains a
  `0` (they were skipped before) and fail if the CRC comparison is made case-insensitive with `or 0x20`.
- A strict-parsing test now has a valid final CRC and an earlier CRC-like tag, so it fails if strict parsing decodes TLV
  leniently (the existing trailing-bytes and truncated-value fixtures were rejected earlier by the CRC check).
- The Android instrumented tests cover the TrueMoney message and duplicate slip CRC tag rules.

### Changed

- Build and CI only, no API change: the release workflow runs the JDK test matrix before publishing; Spotless 8.12.0,
  Dokka 2.3.0 and Gradle 9.9.2.

## [0.1.2] - 2026-10-13

### Changed

- **Maven coordinates moved** to `io.github.sunjirapath.promptparse:promptparse` (the groupId now matches the Java
  package). The API is unchanged. Versions 0.1.0 and 0.1.1 remain on Maven Central under
  `io.github.sunjirapath:promptparse`; Maven Central releases cannot be renamed or removed.

## [0.1.1] - 2026-10-13

### Fixed

- `SlipVerify.parse` / `parseTrueMoney` used `HashMap.putIfAbsent` (Android API 24); on Android 5-6 they would have
  thrown `NoSuchMethodError`. Replaced with plain Kotlin.
- `EmvcoQr.tags` and `Tag.subTags` are defensive, unmodifiable copies, including for Java consumers.
- Strict payment parsing requires exactly one final CRC tag `63` with length `04`; a checksum inside another
  tag's value or a duplicate CRC tag is rejected. Lenient parsing is unchanged.
- `Tag.template` derives children using the same one-level rule as parsing, preserving round-trip equality
  for nested templates and templates containing empty children. The encoded value is preserved.
- TrueMoney parsing removes only fixed padding, preserving all ten local-number digits including leading zeros.
- All generated JARs include `META-INF/LICENSE` and `META-INF/NOTICE`; `check` verifies binary, sources and documentation JARs.
- Installation examples use the published Maven Central version `0.1.0`.
- CRC edge-case regression tests use recorded vectors instead of repeatedly searching for suitable inputs.
- Generic parsing accepts a first tag value starting with a line terminator, preserving encoded QR round trips.

### Added

- Field validation rejects duplicate critical payment tags, duplicate known account/reference fields,
  multiple recipient types and mixed account templates. Default extraction still uses the first occurrence.
- Opt-in field validation for standard/TrueMoney slip readers and BOT barcodes. Original signatures,
  including Kotlin default-argument bridges for slip CRC repair, are preserved.
- `artifactSmokeTest` compiles and runs a standalone Java consumer of the actual generated JAR/POM.
  `check` includes this test and now gates both line and branch coverage at 90%.
- Documented caller-side input-size limits for untrusted scanner/API input.
- Android support, verified: the main code is checked against the Android API 21 signatures (Animal Sniffer), and
  instrumented tests (`android-tests`, a separate Gradle build) run on emulators for API 21, 24, 26, 30, 34 and 36.
- Optional `validateFields` on AnyID, Bill Payment and TrueMoney readers checks recipient/biller shape,
  initiation method, Thai baht currency, country, and positive amount limits. Existing one-argument methods
  remain available and keep permissive field extraction. This is format validation, not payment verification.

## [0.1.0] - 2026-10-11

### Added

- `PromptParse`: `parse` (lenient or strict, with sub-tags) and `validateCrc` for EMVCo-style QR payloads;
  `fixTruncatedCrc` for tag-63 payment QRs whose CRC lost leading zeros.
- `EmvcoQr` and `Tag`: immutable model with `tag`, `value`, `with` and `encode` (the CRC is always recomputed).
- `PromptPay`: `anyId` (mobile, national ID, e-wallet), `billPayment` (with optional `ref2`, `ref3`, amount) and
  the readers `parseAnyId` and `parseBillPayment`. Amounts are `BigDecimal` (`HALF_UP`, 2 decimals, > 0).
- `SlipVerify`: standard (Bank of Thailand) and TrueMoney slip-verify mini QR, `build` / `parse`.
  Parsers return `null` for non-slip payloads, wrong marker, bad CRC, trailing bytes or the other variant.
- Truncated-CRC auto-fix for slip parsing (on by default, `crcAutoFix = false` disables, never applied when
  building). The CRC is located from the end, so a CRC that itself contains `9104` still parses.
- `TrueMoney` QR (`build` / `parse`, personal message in tag 81) and `BotBarcode` (`build` / `parse` /
  `toBillPayment`).
- Parsers ignore the surrounding spaces, tabs and line breaks that scanners leave around a payload.
- Java example module that calls every public entry point and asserts its own output.
- Build: Spotless (ktlint, google-java-format), detekt, Kover (90% line coverage gate), binary-compatibility
  validator (`core/api/core.api`), `-Xjdk-release=11`, Dokka javadoc and sources jars.
- CI on JDK 11, 17, 21, 25 (Linux) and 21 (Windows), CodeQL, Dependabot, tag-triggered release workflow.
- Tests: reference vectors, a parser matrix of hostile inputs, generator edge cases, round-trip property tests and
  fuzzing (jqwik), one regression test per bug fixed.

### Changed

- The package and Maven groupId are lowercase: `io.github.sunjirapath` (nothing was published under the old name).

### Notes

- Behavior and test vectors are ported from [promptparse](https://github.com/maythiwat/promptparse) (MIT) and
  cross-checked against [thai-qr-payment](https://github.com/uunw/thai-qr-payment) (MIT); see `NOTICE`.
  Every deliberate difference is in `docs/SPEC_NOTES.md` and the README table. Tag order is unchanged from
  promptparse (tag 54 follows tag 58).

[Unreleased]: https://github.com/sunJirapath/promptparse-jvm/compare/v0.1.3...HEAD
[0.1.3]: https://github.com/sunJirapath/promptparse-jvm/compare/v0.1.2...v0.1.3
[0.1.2]: https://github.com/sunJirapath/promptparse-jvm/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/sunJirapath/promptparse-jvm/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/sunJirapath/promptparse-jvm/releases/tag/v0.1.0
