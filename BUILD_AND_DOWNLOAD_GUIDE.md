# বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি — Dual Platform Build & Download Guide

এই প্রজেক্টে এখন **দুটি আলাদা প্ল্যাটফর্ম অ্যাপ** একই লাইভ Firebase ব্যাকএন্ডের সাথে যুক্ত:

- **Shared Firebase Project ID**: `gen-lang-client-0960187539`
- **Shared Firestore Database**: `ai-studio-android-a60f0000-0df8-45aa-bb5f-eca3e7809b72`
- **Shared Storage Bucket**: `gen-lang-client-0960187539.firebasestorage.app`

---

## OPTION 1: Download Mobile App (`.apk`) — প্রস্তুত
- ফাইল অবস্থান: `APK_DOWNLOAD/BMAS-Mobile.apk` (সাইনকৃত V3.0 APK, ~10.2 MiB)
- সরাসরি Google AI Studio-এর Code File Explorer থেকে `APK_DOWNLOAD/BMAS-Mobile.apk` ডাউনলোড করে Android ফোনে ইনস্টল করা যাবে।
- লোকাল/CI রিবিল্ড কমান্ড:
  ```bash
  ./scripts/build-mobile-apk.sh
  ```

---

## OPTION 2: Download PC App (`.exe`) — Windows Build Required
- ডেস্কটপ সোর্স কোড: `/desktop/` (Electron + React + TypeScript + Firebase Web SDK — কোনো Android Emulator লাগে না)
- বর্তমান স্ট্যাটাস: এই Linux ক্লাউড কনটেইনারে Windows NSIS / Wine টুলস না থাকায় বাস্তব `.exe` ফাইল এখানে জেনারেট করা যায় না (তাই কোনো ভুয়া `PC_DOWNLOAD/BMAS-PC-Setup.exe` রাখা হয়নি)।
- ডেস্কটপ অ্যাপের বিল্ড ব্লকারগুলো (`desktop/src/lib/calculations.d.mts` এবং `desktop/build/icon.png`) ঠিক করা হয়েছে এবং ইউনিট টেস্ট (১৪/১৪) পাস করেছে।
- **GitHub Actions থেকে আসল `.exe` ডাউনলোড (সুপারিশকৃত)**:
  1. এই প্রজেক্টটি GitHub-এ Push/Sync করুন।
  2. GitHub রিপোজিটরির **Actions → Build Mobile APK and Windows PC Installer** ওয়ার্কফ্লো রান করুন।
  3. রান শেষ হলে **Artifacts** সেকশন থেকে **`BMAS-PC-Setup.exe`** ডাউনলোড করে Windows 10 বা Windows 11 পিসিতে সরাসরি ইনস্টল করুন।
- **Windows 10/11 পিসিতে লোকাল বিল্ড (PowerShell)**:
  ```powershell
  ./scripts/build-pc-windows.ps1
  ```
  আউটপুট তৈরি হবে: `PC_DOWNLOAD/BMAS-PC-Setup.exe`

---

## Windows PC Google Sign-In (System Browser + PKCE) সেটআপ
PC অ্যাপে এমবেডেড WebView ছাড়া সিস্টেম ব্রাউজার এবং নিরাপদ loopback OAuth (`127.0.0.1` + PKCE `S256`) ব্যবহার করা হয়েছে। বর্তমানে `app/google-services.json`-এ শুধু Android ও Web OAuth client আছে; কোনো **Desktop app** OAuth client নেই।

1. Google Cloud Console (`gen-lang-client-0960187539`) → **APIs & Services → Credentials → Create Credentials → OAuth client ID**।
2. **Application type**: `Desktop app` সিলেক্ট করুন (Web application নয়)।
3. **OAuth consent screen**-এ `openid`, `email`, `profile` স্কোপ যুক্ত রাখুন (Testing মোডে থাকলে ব্যবহারকারীদের টেস্ট ইউজার হিসেবে যোগ করুন)।
4. তৈরি হওয়া **Client ID** (এবং Google দিলে **Client Secret**) PC অ্যাপের লগইন স্ক্রিনের **Auth / OAuth সেটিং** অংশে দিন (অথবা এনভায়রনমেন্ট ভ্যারিয়েবল `BMAS_GOOGLE_CLIENT_ID` ও `BMAS_GOOGLE_CLIENT_SECRET` সেট করুন)।
5. Firebase Console → **Authentication → Sign-in method → Google** সক্রিয় আছে কি না নিশ্চিত করুন। `127.0.0.1` loopback redirect URI Google **Desktop app** client-এ স্বয়ংক্রিয়ভাবে অনুমোদিত থাকে।
