# D'Hair Studio – Salon Manager (Native Android Kotlin + Jetpack Compose)

Kompletan nativni Android projekat za frizerski salon **D'Hair Studio** (Banja Luka, BiH), povezan na isti Firebase projekat i istu imenovanu Firestore bazu kao PWA aplikacija (isključivo besplatni **Firebase Spark plan**).

## Konfiguracija u Android Studiju

1. Otvorite folder `android-app/` u Android Studiju (Ladybug ili noviji).
2. U **Firebase Console** otvorite postojeći projekat (`acquired-direction-nv85f` – isti kao u `firebase-applet-config.json`):
   - Dodajte Android aplikaciju sa package name: `ba.dhairstudio.salonmanager`
   - Unesite SHA-1 (i SHA-256) otisak ključa za potpisivanje (`./gradlew signingReport` ili iz Android Studio Gradle panela -> `Tasks/android/signingReport`)
   - Preuzmite **`google-services.json`** i stavite ga tačno u:
     `android-app/app/google-services.json`
3. Provjerite da je uključen **Google Sign-In** u Firebase Authentication (isti kao na PWA aplikaciji) i da projekat koristi imenovanu bazu:
   `ai-studio-dhairstudiosalon-f247dbcc-6e89-42ce-98f8-cea1203d683c`
4. Pokrenite **Gradle Sync** (Android Studio će preuzeti Gradle 8.9 i zavisnosti) i pokrenite aplikaciju na Android uređaju (`minSdk 26`, `targetSdk 35`).
