# Releasing from the command line

## Once

1. Install the tool: `brew install fastlane`
2. In App Store Connect, open Users and Access > Integrations > App Store Connect API and create a Team Key with the App Manager role (use Admin if Apple refuses a step). Download the `.p8` file. Apple lets you download it only once.
3. Move it out of Downloads:
   `mkdir -p ~/.appstoreconnect/private_keys && mv ~/Downloads/AuthKey_*.p8 ~/.appstoreconnect/private_keys/`
4. `cp fastlane/.env.example fastlane/.env`, then fill it in. Never commit the key or `.env`.
5. In App Store Connect, answer App Privacy for the app and publish the answers. Apple doesn't let a key do this.

Signing uses the Apple account you're signed in to in Xcode, and the team chosen in the project.

## Every release

1. Raise `MARKETING_VERSION`, `versionName` and `AppInfo.version` together.
2. `fastlane ios upload` builds, uploads, and updates the store page from `fastlane/metadata` and `fastlane/screenshots`. The build number goes up by itself.
3. Try the build in TestFlight.
4. `fastlane ios submit` sends it to review. Once approved, release it by hand in App Store Connect.
