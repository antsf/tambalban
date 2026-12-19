# Contributing to TambalBan

Contributions are welcome, in Indonesian or English. Kontribusi boleh dalam bahasa Indonesia.

## Before you start

- For anything larger than a small fix, open an issue first so we can agree on the approach.
- Follow the setup steps in the [README](README.md#setup). Use your own tambalban-web instance, not production.

## Making a change

1. Fork the repo and branch from `version-2`, the default branch.
2. Follow the existing structure: Activity/Adapter → ViewModel → Repository → service.
3. Put user-visible text in string resources.
4. Use osmdroid for maps, not the Google Maps SDK.
5. Run the same checks as CI:

   ```bash
   ./gradlew compileDebugKotlin lint testDebugUnitTest assembleDebug
   ```

6. Add a line under `[Unreleased]` in [CHANGELOG.md](CHANGELOG.md), then open a pull request against `version-2`.

Never commit `local.properties`, `keystore.properties`, keystores or API keys.

## Reporting a security problem

Do not open a public issue with the details. Open an issue that only asks for a private contact.

## License

By contributing, you agree that your contribution is licensed under the [Apache License 2.0](LICENSE).
