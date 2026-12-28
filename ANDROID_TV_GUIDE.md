# Guide Architecture & Test Android TV / Google TV

Ce projet applique une architecture **Jetpack Compose for TV** moderne (`androidx.tv:tv-material:1.0.0`, Kotlin, Android 14+ / `targetSdk = 36`, sans APIs système privées) reproduisant l'ergonomie et l'esthétique **Google TV** : surfaces charbon/anthracite, lisibilité à 3 mètres, cartes arrondies (`12–16 dp`), halo/bordure de focus net et léger zoom sans déborder.

> **Note importante Compose for TV 1.0** : `TvLazyColumn` / `TvLazyRow` de l'ancien `tv-foundation` ont été dépréciés et fusionnés dans les standards `LazyColumn` / `LazyRow` (`androidx.compose.foundation.lazy`). Ce projet utilise les composants stables officiels associés à `androidx.tv.material3` (`TvMaterialTheme`, `TabRow`, `Card`, `Button`, `OutlinedButton`, `Surface`, `Border`, `Glow`).

---

## 1. Structure du dépôt

```text
.
├── gradle/
│   └── libs.versions.toml                  # Catalogue de versions (composeBom, tv-material 1.0.0, media3, room, coil)
├── app/
│   ├── build.gradle.kts                    # Configuration Gradle Kotlin DSL + Jetpack Compose + tv-material
│   └── src/main/
│       ├── AndroidManifest.xml             # Leanback, LEANBACK_LAUNCHER, bannière 320x180dp, Android Auto média
│       ├── res/
│       │   ├── drawable/banner.png         # Bannière officielle Android TV
│       │   ├── layout/view_exo_texture_player.xml
│       │   └── values/strings.xml
│       └── java/com/example/
│           ├── MainActivity.kt             # Entrypoint, NavHost type-safe, dispatchKeyEvent télécommande
│           ├── ui/
│           │   ├── navigation/Routes.kt    # Routes @Serializable (inclut ChannelDetailRoute)
│           │   ├── theme/
│           │   │   ├── Color.kt            # Palette charbon/anthracite Google TV (DarkPalette / LightPalette)
│           │   │   ├── Type.kt             # Typographie lisible à 3 m (Outfit + Plus Jakarta Sans)
│           │   │   └── Theme.kt            # LiveIptvTheme encapsulant TvMaterialTheme + MaterialTheme
│           │   ├── components/
│           │   │   ├── TopNavBar.kt        # Rail latéral flottant en capsule dépolie (replié au repos)
│           │   │   ├── GoogleTvComponents.kt # TabRow pilule, GoogleTvLandscapeCard (16:9), GoogleTvPosterCard (2:3)
│           │   │   └── LauncherHomeHero.kt # Bandeau héroïque ambiant + actions D-pad (Lire, Détails, Catalogue)
│           │   └── screens/
│           │       ├── PlaylistsScreen.kt  # Accueil Google TV avec rangées horizontales
│           │       ├── ChannelDetailScreen.kt # Fiche détail épurée (tv-material, onglets TabRow, cartes 16:9 & affiches)
│           │       ├── ChannelsScreen.kt   # Catalogue unifié (rail catégories / TabRow compact)
│           │       ├── PlayerScreen.kt     # Lecteur plein écran Media3 / ExoPlayer
│           │       ├── RecordingsScreen.kt # Enregistrements locaux
│           │       └── SettingsScreen.kt   # Réglages TV & sources M3U
└── ANDROID_TV_GUIDE.md                     # Ce guide
```

---

## 2. Points clés `AndroidManifest.xml` (Leanback)

- `<uses-feature android:name="android.hardware.touchscreen" android:required="false" />`
- `<uses-feature android:name="android.software.leanback" android:required="false" />` *(mettre `true` uniquement si l'APK cible exclusivement les boîtiers TV)*
- `android:banner="@drawable/banner"` dans `<application>`
- `<category android:name="android.intent.category.LEANBACK_LAUNCHER" />` sur `MainActivity`

---

## 3. Navigation télécommande & gestion explicite de `KEYCODE_BACK`

- **Focus initial prévisible** :
  - `PlaylistsScreen` place le focus sur le bouton `Lire` du héros (le rail latéral reste replié au retour du lecteur).
  - `ChannelDetailScreen` place le focus sur le bouton principal `Regarder` en 1 clic D-pad.
- **Bordure / halo + léger zoom sans déborder** :
  - `GoogleTvLandscapeCard` (16:9) et `GoogleTvPosterCard` (2:3) utilisent `TvCardDefaults.scale(focusedScale = 1.045f / 1.05f)` avec un `contentPadding` généreux sur les `LazyRow` afin d'éviter toute découpe visuelle.
- **Bouton Retour (`KEYCODE_BACK`)** :
  - `ChannelDetailScreen` intercepte explicitement `BackHandler` et `KeyEvent.KEYCODE_BACK` (`ACTION_UP`) via `onPreviewKeyEvent` pour revenir proprement à l'écran précédent.
  - `MainActivity` délègue les touches télécommande via `dispatchKeyEvent` au lecteur actif (`PlayerScreen` / `VenoliePlayerScreen`).

---

## 4. Guide de test sur émulateur Android TV & ADB

### Lancer l'application
```bash
# Compiler et installer le build debug
./gradlew :app:installDebug

# Ouvrir l'écran d'accueil TV
adb shell am start -n com.mediatek.iptv.tvcenter/com.example.MainActivity
```

### Tester la navigation D-pad (`input keyevent`)
```bash
# Flèches directionnelles
adb shell input keyevent KEYCODE_DPAD_UP
adb shell input keyevent KEYCODE_DPAD_DOWN
adb shell input keyevent KEYCODE_DPAD_LEFT
adb shell input keyevent KEYCODE_DPAD_RIGHT

# Validation / OK
adb shell input keyevent KEYCODE_DPAD_CENTER

# Bouton Retour (tester sortie fiche détail & lecteur)
adb shell input keyevent KEYCODE_BACK

# Ouvrir les options / infos si supporté
adb shell input keyevent KEYCODE_INFO
```

### Vérifier la séquence complète de QA TV
1. **Démarrage** : vérifier que le focus arrive sur **Lire** et que le rail latéral gauche reste replié.
2. **Fiche Détails** : `DPAD_RIGHT` → `DPAD_CENTER` sur **Détails** → vérifier l'ouverture de `ChannelDetailScreen` avec focus sur **Regarder**.
3. **Onglets Google TV (`TabRow`)** : `DPAD_DOWN` vers les onglets → `DPAD_RIGHT` pour passer entre *Aperçu* (affiches verticales 2:3), *Similaires* (cartes 16:9) et *Flux & TV*.
4. **Validation zoom / bordure** : vérifier qu'aucune carte en focus ne déborde ni n'est rognée sur les bords de l'écran.
5. **Retour arrière** : `KEYCODE_BACK` depuis la fiche détail revient instantanément sur l'accueil sans ouvrir le menu latéral.
6. **Capture d'écran et inspection focus** :
```bash
adb exec-out screencap -p > tv_check.png
adb shell dumpsys window | grep -iE 'mCurrentFocus|mFocusedApp'
```
