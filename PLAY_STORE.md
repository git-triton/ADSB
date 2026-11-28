# Publishing on Google Play: what's left for you

## 1. Check the data terms first (important)
adsb.fi's terms say: "adsb.fi open data is for personal, non-commercial use only."
A free app with no ads may still count as more than personal use once it is public.
Before publishing, email adsb.fi (contact details on https://adsb.fi) and ask whether a
free, ad-free app on Google Play may use the open data API, or whether they need a
different arrangement. Keep their answer.

## 2. Google Play developer account
- Sign up at https://play.google.com/console (one-time fee of US$25, plus identity checks).
- New personal accounts must run a **closed test with at least 12 testers for 14 days**
  before the app can go to production.

## 3. Upload key (one time)
Create the key that signs your uploads. Keep the file and passwords safe; back them up.
With Java installed (Android Studio includes it):

    keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000

Then add four secrets in GitHub: repository **Settings → Secrets and variables → Actions → New repository secret**:
- `ANDROID_KEYSTORE_BASE64`: the file encoded as text (`base64 -w0 upload.jks` on Linux, `base64 -i upload.jks` on Mac, `[Convert]::ToBase64String([IO.File]::ReadAllBytes("upload.jks"))` in Windows PowerShell)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS` (`upload` if you used the command above)
- `ANDROID_KEY_PASSWORD`

Never put the key file in the repository: it is public.

## 4. Build the bundle
Actions tab → **Release bundle (Google Play)** → **Run workflow**. Download
`adsb-radar-release-aab` and upload the `.aab` in the Play Console. Google Play App
Signing then manages the final app signing key.

## 5. Store listing
- Text: `store/listing.md`
- App icon 512×512: `store/icon-512.png`
- Feature graphic 1024×500: `store/feature-graphic-1024x500.png`
- Screenshots: take 2 to 8 on your phone (demo mode is handy for this).
- Privacy policy: link to `PRIVACY.md` on GitHub, after putting your contact email in it (replace `CONTACT_EMAIL`).

## 6. Forms in the Play Console
- **Data safety:** precise location: yes. It is sent to adsb.fi to fetch traffic,
  not stored, not shared for ads. No other data.
- **Content rating:** questionnaire; no violence or user content, so it should rate for everyone.
- **Target audience:** adults (18+).
- **Ads:** no ads.
